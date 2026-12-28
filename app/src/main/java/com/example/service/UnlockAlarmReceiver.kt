package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.IronlockApplication
import com.example.util.AlarmScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class UnlockAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext as? IronlockApplication ?: return
        val snapshot = app.container.stateCache.getSnapshot() ?: return

        // Double-check monotonic clock in case the user jumped wall clock forward
        if (snapshot.remainingMs > 1_500L) {
            AlarmScheduler.scheduleUnlockAlarm(
                context,
                System.currentTimeMillis() + snapshot.remainingMs,
            )
            LockdownForegroundService.start(context)
            return
        }

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.container.repository.completeActiveSessionIfExpired()
            } finally {
                pending.finish()
            }
        }
    }
}
