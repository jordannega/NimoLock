package com.example.service

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import com.example.IronlockApplication
import com.example.LockScreenActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object LockdownEnforcer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var lastEventLogMs: Long = 0L

    @Volatile
    private var lastEventLogPkg: String = ""

    fun enforceBlock(
        context: Context,
        blockedPackage: String,
        reason: String,
        isTamper: Boolean = false,
    ): Boolean {
        val app = context.applicationContext as? IronlockApplication ?: return false
        val snapshot = app.container.stateCache.getSnapshot() ?: return false
        if (snapshot.remainingMs <= 0L) {
            OverlayShieldHelper.dismissNow()
            scope.launch { app.container.repository.completeActiveSessionIfExpired() }
            return false
        }

        val alreadyShowingSame = OverlayShieldHelper.isShowing &&
            OverlayShieldHelper.currentBlockedPackage == blockedPackage

        val quickLabel = when (reason) {
            "TAMPER_SETTINGS" -> "Settings Tamper Guard"
            "TAMPER_CLOCK" -> "System Clock Guard"
            "TAMPER_UNINSTALL" -> "Uninstall Shield"
            else -> runCatching {
                val pm = context.packageManager
                val info = pm.getApplicationInfo(blockedPackage, 0)
                pm.getApplicationLabel(info).toString()
            }.getOrDefault(blockedPackage)
        }

        val launchFallbackActivity: () -> Unit = {
            val lockIntent = Intent(context, LockScreenActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
                putExtra(LockScreenActivity.EXTRA_BLOCKED_PACKAGE, blockedPackage)
                putExtra(LockScreenActivity.EXTRA_REASON, reason)
                putExtra(LockScreenActivity.EXTRA_IS_TAMPER, isTamper)
            }
            runCatching { context.startActivity(lockIntent) }
        }

        val canUseOverlay = snapshot.overlayEnabled && Settings.canDrawOverlays(context)
        if (canUseOverlay) {
            // Show persistent live-timer overlay; automatically fall back to Activity on any error
            OverlayShieldHelper.showPersistentShield(
                context = context,
                blockedPackage = blockedPackage,
                appLabel = quickLabel,
                isTamper = isTamper,
                onFailedFallback = launchFallbackActivity,
            )
        } else if (!alreadyShowingSame) {
            launchFallbackActivity()
        }

        // Throttle duplicate vibration + Room log entries while user stays on blocked app
        val now = SystemClock.elapsedRealtime()
        if (blockedPackage != lastEventLogPkg || (now - lastEventLogMs) >= 2_500L) {
            lastEventLogPkg = blockedPackage
            lastEventLogMs = now
            if (!alreadyShowingSame) {
                vibrateFeedback(context)
            }
            scope.launch {
                app.container.repository.recordBlockEvent(
                    packageName = blockedPackage,
                    appName = quickLabel,
                    reason = reason,
                )
            }
        }

        return canUseOverlay
    }

    private fun vibrateFeedback(context: Context) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(60L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(60L)
            }
        }
    }
}
