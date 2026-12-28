package com.example.util

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import com.example.data.model.PermissionStatusItem
import com.example.data.model.PermissionType
import com.example.service.IronlockDeviceAdminReceiver
import com.example.service.LockdownAccessibilityService

object PermissionArmorHelper {

    fun checkAllPermissions(context: Context): List<PermissionStatusItem> {
        return listOf(
            PermissionStatusItem(PermissionType.ACCESSIBILITY, isAccessibilityEnabled(context)),
            PermissionStatusItem(PermissionType.USAGE_ACCESS, isUsageAccessGranted(context)),
            PermissionStatusItem(PermissionType.OVERLAY, isOverlayGranted(context)),
            PermissionStatusItem(PermissionType.DEVICE_ADMIN, isDeviceAdminActive(context)),
            PermissionStatusItem(PermissionType.BATTERY_UNRESTRICTED, isIgnoringBatteryOptimizations(context)),
            PermissionStatusItem(PermissionType.NOTIFICATIONS, isNotificationsGranted(context)),
            PermissionStatusItem(PermissionType.EXACT_ALARM, isExactAlarmGranted(context)),
        )
    }

    fun computeArmorScore(statuses: List<PermissionStatusItem>): Int {
        if (statuses.isEmpty()) return 0
        val total = statuses.sumOf { it.type.criticalWeight }
        val earned = statuses.filter { it.isGranted }.sumOf { it.type.criticalWeight }
        return if (total == 0) 0 else ((earned * 100) / total).coerceIn(0, 100)
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val expectedComponent = ComponentName(context, LockdownAccessibilityService::class.java)
        val enabledServices = am.getEnabledAccessibilityServiceList(
            AccessibilityServiceInfo.FEEDBACK_ALL_MASK
        )
        if (enabledServices.any {
                val info = it.resolveInfo?.serviceInfo ?: return@any false
                info.packageName == expectedComponent.packageName &&
                    info.name == expectedComponent.className
            }
        ) {
            return true
        }
        val flatSetting = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        return flatSetting.split(':').any {
            it.equals(expectedComponent.flattenToString(), ignoreCase = true) ||
                it.equals(expectedComponent.flattenToShortString(), ignoreCase = true)
        }
    }

    fun isUsageAccessGranted(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun isOverlayGranted(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        val component = ComponentName(context, IronlockDeviceAdminReceiver::class.java)
        return dpm.isAdminActive(component)
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isNotificationsGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isExactAlarmGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun findActivity(context: Context): android.app.Activity? {
        var current = context
        while (current is android.content.ContextWrapper) {
            if (current is android.app.Activity) return current
            current = current.baseContext
        }
        return null
    }

    fun buildDeviceAdminIntent(context: Context): Intent {
        val component = ComponentName(context.applicationContext, IronlockDeviceAdminReceiver::class.java)
        return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component)
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Prevents uninstalling NimoLock while your strict lockdown timer is active. NimoLock never locks your phone screen.",
            )
        }
    }

    fun buildDeviceAdminSettingsFallbackIntent(context: Context): Intent {
        val pm = context.packageManager
        val direct = Intent().apply {
            component = ComponentName(
                "com.android.settings",
                "com.android.settings.DeviceAdminSettings",
            )
        }
        if (direct.resolveActivity(pm) != null) return direct

        val security = Intent(Settings.ACTION_SECURITY_SETTINGS)
        if (security.resolveActivity(pm) != null) return security

        return Intent(Settings.ACTION_SETTINGS)
    }

    fun buildPermissionIntent(context: Context, type: PermissionType): Intent {
        val packageUri = Uri.parse("package:${context.packageName}")
        return when (type) {
            PermissionType.ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            PermissionType.USAGE_ACCESS -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            PermissionType.OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri)
            PermissionType.DEVICE_ADMIN -> buildDeviceAdminIntent(context)
            PermissionType.BATTERY_UNRESTRICTED -> {
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri)
            }
            PermissionType.NOTIFICATIONS -> {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            }
            PermissionType.EXACT_ALARM -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri)
                } else {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
                }
            }
        }
    }

    fun launchPermissionSettingsSafely(context: Context, type: PermissionType) {
        val activity = findActivity(context)
        val launcherContext = activity ?: context
        val intent = buildPermissionIntent(context, type).apply {
            if (activity == null) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching { launcherContext.startActivity(intent) }
            .onFailure {
                val fallback = if (type == PermissionType.DEVICE_ADMIN) {
                    buildDeviceAdminSettingsFallbackIntent(context)
                } else {
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:${context.packageName}"),
                    )
                }.apply {
                    if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { launcherContext.startActivity(fallback) }
                    .onFailure {
                        val settings = Intent(Settings.ACTION_SETTINGS).apply {
                            if (activity == null) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { launcherContext.startActivity(settings) }
                    }
            }
    }
}
