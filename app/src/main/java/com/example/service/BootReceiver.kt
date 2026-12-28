package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.IronlockApplication
import com.example.util.AlarmScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val app = context.applicationContext as? IronlockApplication ?: return
        val cache = app.container.stateCache
        val snapshot = cache.getSnapshot() ?: return

        if (snapshot.remainingMs <= 0L) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    app.container.repository.completeActiveSessionIfExpired()
                } finally {
                    pending.finish()
                }
            }
            return
        }

        if (action == Intent.ACTION_TIME_CHANGED || action == Intent.ACTION_TIMEZONE_CHANGED) {
            if (cache.isAntiBypassActive()) {
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        app.container.repository.recordBlockEvent(
                            packageName = "android.system.clock",
                            appName = "System Clock Change Ignored",
                            reason = "TAMPER_CLOCK",
                        )
                    } finally {
                        pending.finish()
                    }
                }
            }
        }

        // Re-arm alarm and foreground watchdog so rebooting never breaks a strict lock
        AlarmScheduler.scheduleUnlockAlarm(context, snapshot.endEpochMs)
        LockdownForegroundService.start(context)
    }
}
