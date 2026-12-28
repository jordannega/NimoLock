package com.example.service

import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.example.IronlockApplication
import com.example.util.NotificationHelper
import com.example.util.PermissionArmorHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class LockdownForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watchJob: Job? = null
    private var lastNotificationUpdateMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = applicationContext as? IronlockApplication
        val snapshot = app?.container?.stateCache?.getSnapshot()

        if (snapshot == null || snapshot.remainingMs <= 0L) {
            if (snapshot != null) {
                serviceScope.launch {
                    app.container.repository.completeActiveSessionIfExpired()
                }
            }
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = NotificationHelper.buildLockdownNotification(
            context = this,
            remainingMs = snapshot.remainingMs,
            appCount = snapshot.lockedPackages.size,
            label = snapshot.label,
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.NOTIF_ID_LOCKDOWN,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NotificationHelper.NOTIF_ID_LOCKDOWN, notification)
        }

        startWatchdogLoop()
        return START_STICKY
    }

    private fun startWatchdogLoop() {
        watchJob?.cancel()
        watchJob = serviceScope.launch {
            val app = applicationContext as IronlockApplication
            val cache = app.container.stateCache
            val notifManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

            while (isActive) {
                val snapshot = cache.getSnapshot()
                if (snapshot == null) {
                    stopSelf()
                    break
                }

                if (snapshot.remainingMs <= 0L) {
                    OverlayShieldHelper.dismissNow()
                    app.container.repository.completeActiveSessionIfExpired()
                    stopSelf()
                    break
                }

                // Fallback UsageStats polling in case AccessibilityService was missed or disabled
                if (PermissionArmorHelper.isUsageAccessGranted(this@LockdownForegroundService)) {
                    val fgPkg = queryLatestForegroundPackage()
                    if (fgPkg != null && fgPkg != "com.android.systemui") {
                        if (fgPkg != packageName && cache.isPackageBlocked(fgPkg)) {
                            LockdownEnforcer.enforceBlock(
                                context = this@LockdownForegroundService,
                                blockedPackage = fgPkg,
                                reason = "APP_LAUNCH",
                                isTamper = false,
                            )
                        } else if (OverlayShieldHelper.isShowing &&
                            fgPkg != OverlayShieldHelper.currentBlockedPackage &&
                            (fgPkg != packageName || com.example.MainActivity.isInForeground)
                        ) {
                            OverlayShieldHelper.dismissIfUserLeftBlockedApp(
                                foregroundPkg = fgPkg,
                                force = (fgPkg == packageName && com.example.MainActivity.isInForeground),
                            )
                        }
                    }
                }

                // Refresh persistent countdown notification roughly every 1s
                val now = System.currentTimeMillis()
                if (now - lastNotificationUpdateMs >= 1_000L) {
                    lastNotificationUpdateMs = now
                    val updated = NotificationHelper.buildLockdownNotification(
                        context = this@LockdownForegroundService,
                        remainingMs = snapshot.remainingMs,
                        appCount = snapshot.lockedPackages.size,
                        label = snapshot.label,
                    )
                    runCatching {
                        notifManager?.notify(NotificationHelper.NOTIF_ID_LOCKDOWN, updated)
                    }
                }

                delay(450L)
            }
        }
    }

    private fun queryLatestForegroundPackage(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val end = System.currentTimeMillis()
        val start = end - 5_000L
        return runCatching {
            val events = usm.queryEvents(start, end)
            val event = UsageEvents.Event()
            var latestPkg: String? = null
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                    @Suppress("DEPRECATION")
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                ) {
                    latestPkg = event.packageName
                }
            }
            latestPkg
        }.getOrNull()
    }

    override fun onDestroy() {
        watchJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, LockdownForegroundService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, LockdownForegroundService::class.java)
            runCatching { context.stopService(intent) }
        }
    }
}
