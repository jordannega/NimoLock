package com.example.service

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.IronlockApplication
import com.example.LockScreenActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object LockdownEnforcer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var lastTriggerMs: Long = 0L

    @Volatile
    private var lastTriggerPkg: String = ""

    fun enforceBlock(
        context: Context,
        blockedPackage: String,
        reason: String,
        isTamper: Boolean = false,
    ) {
        val now = SystemClock.elapsedRealtime()
        if (blockedPackage == lastTriggerPkg && (now - lastTriggerMs) < 900L) {
            return
        }
        lastTriggerPkg = blockedPackage
        lastTriggerMs = now

        val app = context.applicationContext as? IronlockApplication ?: return
        val snapshot = app.container.stateCache.getSnapshot() ?: return
        if (snapshot.remainingMs <= 0L) {
            scope.launch { app.container.repository.completeActiveSessionIfExpired() }
            return
        }

        // Instant zero-flash overlay shield if SYSTEM_ALERT_WINDOW is granted
        if (snapshot.overlayEnabled) {
            OverlayShieldHelper.flashShield(
                context = context,
                remainingMs = snapshot.remainingMs,
                isTamper = isTamper,
            )
        }

        // Launch the unyielding fullscreen lock shield immediately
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

        vibrateFeedback(context)

        scope.launch {
            val appLabel = when (reason) {
                "TAMPER_SETTINGS" -> "Settings Tamper Guard"
                "TAMPER_CLOCK" -> "System Clock Guard"
                "TAMPER_UNINSTALL" -> "Uninstall Shield"
                else -> app.container.repository.resolveAppLabel(blockedPackage)
            }
            app.container.repository.recordBlockEvent(
                packageName = blockedPackage,
                appName = appLabel,
                reason = reason,
            )
        }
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
                vibrator.vibrate(VibrationEffect.createOneShot(70L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(70L)
            }
        }
    }
}
