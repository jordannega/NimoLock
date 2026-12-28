package com.example.data.local

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.example.data.model.ActiveLockSnapshot

/**
 * Synchronous, low-latency device-protected mirror of the active strict lockdown state.
 *
 * Used by AccessibilityService, ForegroundService, and BootReceiver so app launches are
 * intercepted in under a millisecond and survive device restarts or wall-clock tampering.
 */
class LockStateCache(context: Context) {
    private val appContext = context.applicationContext
    private val storageContext = appContext.createDeviceProtectedStorageContext()
    private val prefs = storageContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveActiveLock(
        sessionId: Long,
        label: String,
        packages: Set<String>,
        startEpochMs: Long,
        endEpochMs: Long,
        durationMs: Long,
        startElapsedMs: Long,
        endElapsedMs: Long,
        bootCount: Int,
        antiBypassEnabled: Boolean,
        overlayEnabled: Boolean,
        blockedAttempts: Int = 0,
    ) {
        prefs.edit()
            .putBoolean(KEY_ACTIVE, true)
            .putLong(KEY_SESSION_ID, sessionId)
            .putString(KEY_LABEL, label)
            .putStringSet(KEY_PACKAGES, packages)
            .putLong(KEY_START_EPOCH, startEpochMs)
            .putLong(KEY_END_EPOCH, endEpochMs)
            .putLong(KEY_DURATION_MS, durationMs)
            .putLong(KEY_START_ELAPSED, startElapsedMs)
            .putLong(KEY_END_ELAPSED, endElapsedMs)
            .putInt(KEY_BOOT_COUNT, bootCount)
            .putBoolean(KEY_ANTI_BYPASS, antiBypassEnabled)
            .putBoolean(KEY_OVERLAY, overlayEnabled)
            .putInt(KEY_ATTEMPTS, blockedAttempts)
            .apply()
    }

    fun clearActiveLock() {
        prefs.edit()
            .putBoolean(KEY_ACTIVE, false)
            .putLong(KEY_SESSION_ID, -1L)
            .putStringSet(KEY_PACKAGES, emptySet())
            .apply()
    }

    fun incrementBlockedAttempts() {
        val next = prefs.getInt(KEY_ATTEMPTS, 0) + 1
        prefs.edit().putInt(KEY_ATTEMPTS, next).apply()
    }

    fun addPackages(newPackages: Set<String>) {
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return
        val existing = prefs.getStringSet(KEY_PACKAGES, emptySet()).orEmpty()
        prefs.edit().putStringSet(KEY_PACKAGES, existing + newPackages).apply()
    }

    fun extendLock(extraMs: Long) {
        if (!prefs.getBoolean(KEY_ACTIVE, false) || extraMs <= 0L) return
        val newEndEpoch = prefs.getLong(KEY_END_EPOCH, 0L) + extraMs
        val newEndElapsed = prefs.getLong(KEY_END_ELAPSED, 0L) + extraMs
        val newDuration = prefs.getLong(KEY_DURATION_MS, 0L) + extraMs
        prefs.edit()
            .putLong(KEY_END_EPOCH, newEndEpoch)
            .putLong(KEY_END_ELAPSED, newEndElapsed)
            .putLong(KEY_DURATION_MS, newDuration)
            .apply()
    }

    fun isDarkThemePreferred(): Boolean = prefs.getBoolean(KEY_DARK_THEME, true)

    fun setDarkThemePreferred(dark: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, dark).apply()
    }

    /**
     * Returns a non-repeating index from a shuffled permutation of [total] quotes.
     * Ensures the user never sees the same quote twice until the full deck cycles.
     */
    fun nextShuffledQuoteIndex(total: Int): Int {
        if (total <= 1) return 0
        val orderCsv = prefs.getString(KEY_QUOTE_ORDER, null)
        var order = orderCsv?.split(',')?.mapNotNull { it.toIntOrNull() }
            ?.filter { it in 0 until total }
            .orEmpty()
        var cursor = prefs.getInt(KEY_QUOTE_CURSOR, 0)

        if (order.size != total || cursor >= order.size) {
            val lastShown = order.lastOrNull()
            val fresh = (0 until total).shuffled().toMutableList()
            if (lastShown != null && fresh.firstOrNull() == lastShown && fresh.size > 1) {
                val swap = fresh[0]
                fresh[0] = fresh[1]
                fresh[1] = swap
            }
            order = fresh
            cursor = 0
            prefs.edit().putString(KEY_QUOTE_ORDER, order.joinToString(",")).apply()
        }

        val picked = order[cursor]
        prefs.edit().putInt(KEY_QUOTE_CURSOR, cursor + 1).apply()
        return picked
    }

    /**
     * Returns a consistent quote index for the current calendar day (changes every midnight),
     * or advances when the user manually taps refresh.
     */
    fun getDailyQuoteIndex(total: Int): Int {
        if (total <= 1) return 0
        val dayKey = (System.currentTimeMillis() / 86_400_000L).toInt()
        val savedDay = prefs.getInt(KEY_DAILY_QUOTE_DAY, -1)
        val savedIdx = prefs.getInt(KEY_DAILY_QUOTE_IDX, -1)
        return if (savedDay == dayKey && savedIdx in 0 until total) {
            savedIdx
        } else {
            val freshIdx = nextShuffledQuoteIndex(total)
            prefs.edit()
                .putInt(KEY_DAILY_QUOTE_DAY, dayKey)
                .putInt(KEY_DAILY_QUOTE_IDX, freshIdx)
                .apply()
            freshIdx
        }
    }

    fun advanceDailyQuoteIndex(total: Int): Int {
        val dayKey = (System.currentTimeMillis() / 86_400_000L).toInt()
        val freshIdx = nextShuffledQuoteIndex(total)
        prefs.edit()
            .putInt(KEY_DAILY_QUOTE_DAY, dayKey)
            .putInt(KEY_DAILY_QUOTE_IDX, freshIdx)
            .apply()
        return freshIdx
    }

    fun getSnapshot(): ActiveLockSnapshot? {
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return null
        val sessionId = prefs.getLong(KEY_SESSION_ID, -1L)
        if (sessionId <= 0L) return null

        val remainingMs = computeRemainingMsInternal()
        val endEpoch = prefs.getLong(KEY_END_EPOCH, 0L)
        val duration = prefs.getLong(KEY_DURATION_MS, 0L).coerceAtLeast(1L)
        val packages = prefs.getStringSet(KEY_PACKAGES, emptySet()).orEmpty().toSet()

        return ActiveLockSnapshot(
            sessionId = sessionId,
            label = prefs.getString(KEY_LABEL, "Strict Lockdown").orEmpty(),
            lockedPackages = packages,
            startEpochMs = prefs.getLong(KEY_START_EPOCH, 0L),
            endEpochMs = endEpoch,
            durationMs = duration,
            remainingMs = remainingMs,
            antiBypassEnabled = prefs.getBoolean(KEY_ANTI_BYPASS, true),
            overlayEnabled = prefs.getBoolean(KEY_OVERLAY, true),
            blockedAttempts = prefs.getInt(KEY_ATTEMPTS, 0),
        )
    }

    fun getRemainingMs(): Long {
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return 0L
        return computeRemainingMsInternal()
    }

    fun isPackageBlocked(packageName: String): Boolean {
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return false
        if (computeRemainingMsInternal() <= 0L) return false
        val packages = prefs.getStringSet(KEY_PACKAGES, emptySet()).orEmpty()
        return packages.contains(packageName)
    }

    fun isAntiBypassActive(): Boolean {
        if (!prefs.getBoolean(KEY_ACTIVE, false)) return false
        if (computeRemainingMsInternal() <= 0L) return false
        return prefs.getBoolean(KEY_ANTI_BYPASS, true)
    }

    fun isOverlayEnabled(): Boolean = prefs.getBoolean(KEY_OVERLAY, true)

    /**
     * Computes remaining lock duration resistant to system clock jumps.
     * - Same boot session: uses hardware monotonic elapsedRealtime().
     * - After reboot: re-anchors monotonic clock from persisted endEpochMs.
     */
    private fun computeRemainingMsInternal(): Long {
        val savedBootCount = prefs.getInt(KEY_BOOT_COUNT, -1)
        val currentBootCount = readBootCount(appContext)
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowEpoch = System.currentTimeMillis()
        val savedEndElapsed = prefs.getLong(KEY_END_ELAPSED, 0L)
        val savedEndEpoch = prefs.getLong(KEY_END_EPOCH, 0L)

        return if (savedBootCount != -1 && currentBootCount != -1 && savedBootCount == currentBootCount) {
            (savedEndElapsed - nowElapsed).coerceAtLeast(0L)
        } else {
            val remainingByWall = (savedEndEpoch - nowEpoch).coerceAtLeast(0L)
            // Re-anchor monotonic clock to this new boot session so future clock tampering fails
            prefs.edit()
                .putInt(KEY_BOOT_COUNT, currentBootCount)
                .putLong(KEY_END_ELAPSED, nowElapsed + remainingByWall)
                .apply()
            remainingByWall
        }
    }

    companion object {
        private const val PREFS_NAME = "ironlock_state_cache"
        private const val KEY_ACTIVE = "active"
        private const val KEY_SESSION_ID = "session_id"
        private const val KEY_LABEL = "label"
        private const val KEY_PACKAGES = "packages"
        private const val KEY_START_EPOCH = "start_epoch"
        private const val KEY_END_EPOCH = "end_epoch"
        private const val KEY_DURATION_MS = "duration_ms"
        private const val KEY_START_ELAPSED = "start_elapsed"
        private const val KEY_END_ELAPSED = "end_elapsed"
        private const val KEY_BOOT_COUNT = "boot_count"
        private const val KEY_ANTI_BYPASS = "anti_bypass"
        private const val KEY_OVERLAY = "overlay"
        private const val KEY_ATTEMPTS = "attempts"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_QUOTE_ORDER = "quote_order"
        private const val KEY_QUOTE_CURSOR = "quote_cursor"
        private const val KEY_DAILY_QUOTE_DAY = "daily_quote_day"
        private const val KEY_DAILY_QUOTE_IDX = "daily_quote_idx"

        fun readBootCount(context: Context): Int {
            return runCatching {
                Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
            }.getOrDefault(-1)
        }
    }
}
