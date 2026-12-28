package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import com.example.data.local.BlockEventEntity
import com.example.data.local.IronlockDao
import com.example.data.local.LockSessionEntity
import com.example.data.local.LockStateCache
import com.example.data.local.LockedAppRuleEntity
import com.example.data.model.ActiveLockSnapshot
import com.example.data.model.InstalledAppItem
import com.example.data.model.SocialMediaCatalog
import com.example.service.LockdownForegroundService
import com.example.util.AlarmScheduler
import com.example.util.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class IronlockRepository(
    private val context: Context,
    private val dao: IronlockDao,
    val stateCache: LockStateCache,
) {
    val allRules: Flow<List<LockedAppRuleEntity>> = dao.observeAllRules()
    val activeSession: Flow<LockSessionEntity?> = dao.observeActiveSession()
    val allSessions: Flow<List<LockSessionEntity>> = dao.observeAllSessions()
    val recentEvents: Flow<List<BlockEventEntity>> = dao.observeRecentEvents()

    suspend fun syncInstalledApps() = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val myPkg = context.packageName
        val discovered = resolveInfos
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == myPkg) return@mapNotNull null
                if (SocialMediaCatalog.protectedSettingsPackages.contains(pkg)) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrEmpty() }
                    ?: pkg
                val isSocial = SocialMediaCatalog.isSocialApp(pkg, label)
                LockedAppRuleEntity(
                    packageName = pkg,
                    appName = label,
                    isSocialMedia = isSocial,
                    // Pre-select known social apps by default only when first inserted
                    isSelected = isSocial,
                )
            }
            .distinctBy { it.packageName }

        if (discovered.isNotEmpty()) {
            dao.insertRulesIgnore(discovered)
        }
    }

    suspend fun toggleAppSelection(packageName: String, selected: Boolean): Boolean {
        val active = getActiveLockSnapshot()
        // Zero-escape policy: cannot remove a package while it is locked in an active session
        if (!selected && active != null && active.lockedPackages.contains(packageName)) {
            return false
        }
        dao.updateRuleSelected(packageName, selected)
        // If user adds an app while a lockdown is active, immediately seal it too
        if (selected && active != null && !active.lockedPackages.contains(packageName)) {
            val session = dao.getActiveSession() ?: return true
            val updatedSet = active.lockedPackages + packageName
            dao.updateSession(
                session.copy(lockedPackagesCsv = updatedSet.joinToString(","))
            )
            stateCache.addPackages(setOf(packageName))
        }
        return true
    }

    suspend fun selectAllSocialMedia() {
        dao.selectAllSocialMedia()
        val active = getActiveLockSnapshot()
        if (active != null) {
            val selected = dao.getSelectedRules().map { it.packageName }.toSet()
            val added = selected - active.lockedPackages
            if (added.isNotEmpty()) {
                val session = dao.getActiveSession() ?: return
                val merged = active.lockedPackages + added
                dao.updateSession(session.copy(lockedPackagesCsv = merged.joinToString(",")))
                stateCache.addPackages(added)
            }
        }
    }

    suspend fun clearSelections() {
        val active = getActiveLockSnapshot()
        if (active != null) return // Cannot clear while locked
        dao.clearAllSelections()
    }

    suspend fun armStrictLockdown(
        label: String,
        packages: Set<String>,
        durationMs: Long,
        antiBypassEnabled: Boolean,
        overlayEnabled: Boolean,
    ): Long = withContext(Dispatchers.IO) {
        val safePackages = packages.filter { it != context.packageName }.toSet()
        require(safePackages.isNotEmpty()) { "Select at least one app to lock." }
        require(durationMs >= 60_000L) { "Duration must be at least 1 minute." }

        val nowEpoch = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        val endEpoch = nowEpoch + durationMs
        val endElapsed = nowElapsed + durationMs
        val bootCount = LockStateCache.readBootCount(context)
        val cleanLabel = label.trim().ifBlank { "Strict Lockdown" }

        val entity = LockSessionEntity(
            label = cleanLabel,
            lockedPackagesCsv = safePackages.joinToString(","),
            startEpochMs = nowEpoch,
            endEpochMs = endEpoch,
            durationMs = durationMs,
            startElapsedRealtimeMs = nowElapsed,
            endElapsedRealtimeMs = endElapsed,
            bootCountAtStart = bootCount,
            isAntiBypassEnabled = antiBypassEnabled,
            isOverlayEnabled = overlayEnabled,
        )
        val sessionId = dao.insertSession(entity)

        stateCache.saveActiveLock(
            sessionId = sessionId,
            label = cleanLabel,
            packages = safePackages,
            startEpochMs = nowEpoch,
            endEpochMs = endEpoch,
            durationMs = durationMs,
            startElapsedMs = nowElapsed,
            endElapsedMs = endElapsed,
            bootCount = bootCount,
            antiBypassEnabled = antiBypassEnabled,
            overlayEnabled = overlayEnabled,
        )

        AlarmScheduler.scheduleUnlockAlarm(context, endEpoch)
        LockdownForegroundService.start(context)
        sessionId
    }

    suspend fun extendActiveLock(extraMs: Long) = withContext(Dispatchers.IO) {
        if (extraMs <= 0L) return@withContext
        val session = dao.getActiveSession() ?: return@withContext
        val newEndEpoch = session.endEpochMs + extraMs
        val newEndElapsed = session.endElapsedRealtimeMs + extraMs
        val newDuration = session.durationMs + extraMs

        dao.updateSession(
            session.copy(
                endEpochMs = newEndEpoch,
                endElapsedRealtimeMs = newEndElapsed,
                durationMs = newDuration,
            )
        )
        stateCache.extendLock(extraMs)
        AlarmScheduler.scheduleUnlockAlarm(context, newEndEpoch)
        LockdownForegroundService.start(context)
    }

    suspend fun completeActiveSessionIfExpired(): Boolean = withContext(Dispatchers.IO) {
        val snapshot = stateCache.getSnapshot() ?: return@withContext false
        if (snapshot.remainingMs > 0L) return@withContext false

        finalizeSession(snapshot.sessionId, snapshot.label, snapshot.durationMs)
        true
    }

    suspend fun finalizeSession(sessionId: Long, label: String, durationMs: Long) =
        withContext(Dispatchers.IO) {
            dao.markSessionCompleted(sessionId, System.currentTimeMillis())
            stateCache.clearActiveLock()
            AlarmScheduler.cancelUnlockAlarm(context)
            LockdownForegroundService.stop(context)
            NotificationHelper.showUnlockedNotification(context, label, durationMs)
        }

    suspend fun recordBlockEvent(
        packageName: String,
        appName: String,
        reason: String,
    ) = withContext(Dispatchers.IO) {
        val snapshot = stateCache.getSnapshot() ?: return@withContext
        val now = System.currentTimeMillis()
        dao.insertEvent(
            BlockEventEntity(
                sessionId = snapshot.sessionId,
                packageName = packageName,
                appName = appName,
                timestampEpochMs = now,
                reason = reason,
            )
        )
        dao.incrementSessionBlockedCount(snapshot.sessionId)
        if (reason == "APP_LAUNCH") {
            dao.incrementAppBlockedAttempts(packageName, now)
        }
        stateCache.incrementBlockedAttempts()
    }

    suspend fun resolveAppLabel(packageName: String): String = withContext(Dispatchers.IO) {
        dao.getRule(packageName)?.appName ?: runCatching {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }

    fun getActiveLockSnapshot(): ActiveLockSnapshot? = stateCache.getSnapshot()

    fun mergeRulesWithActive(
        rules: List<LockedAppRuleEntity>,
        snapshot: ActiveLockSnapshot?,
    ): List<InstalledAppItem> {
        val lockedSet = snapshot?.lockedPackages.orEmpty()
        return rules.map { rule ->
            InstalledAppItem(
                packageName = rule.packageName,
                appName = rule.appName,
                isSocialMedia = rule.isSocialMedia,
                isSelected = rule.isSelected || lockedSet.contains(rule.packageName),
                isLockedInActiveSession = lockedSet.contains(rule.packageName),
                totalBlockedAttempts = rule.totalBlockedAttempts,
            )
        }
    }
}
