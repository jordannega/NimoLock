package com.example.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.IronlockApplication
import com.example.data.model.SocialMediaCatalog
import com.example.util.PermissionArmorHelper

class LockdownAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        val eventType = event.eventType

        // Always allow System UI overlays / notifications / keyboards without killing our shield
        if (pkg == "com.android.systemui" ||
            pkg.contains("inputmethod", ignoreCase = true) ||
            pkg.contains("gboard", ignoreCase = true) ||
            pkg.contains("honeyboard", ignoreCase = true)
        ) {
            return
        }

        // Ignore our own overlay window events; ONLY dismiss if user explicitly opened MainActivity
        if (pkg == packageName) {
            val cls = event.className?.toString().orEmpty()
            if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
                cls.contains("MainActivity", ignoreCase = true)
            ) {
                OverlayShieldHelper.dismissIfUserLeftBlockedApp(pkg, force = true)
            }
            return
        }

        val app = applicationContext as? IronlockApplication ?: return
        val cache = app.container.stateCache

        // 1. Direct blocked app check — keep persistent timer overlay solidly over it
        if (cache.isPackageBlocked(pkg)) {
            LockdownEnforcer.enforceBlock(
                context = this,
                blockedPackage = pkg,
                reason = "APP_LAUNCH",
                isTamper = false,
            )
            return
        }

        // 2. Anti-Bypass Guard while strict lockdown is active
        val isSettingsLike = SocialMediaCatalog.protectedSettingsPackages.contains(pkg) ||
            pkg.contains("settings", ignoreCase = true) ||
            pkg.contains("packageinstaller", ignoreCase = true) ||
            pkg.contains("permissioncontroller", ignoreCase = true) ||
            pkg.contains("securitycenter", ignoreCase = true)

        if (cache.isAntiBypassActive() && isSettingsLike) {
            val tamperReason = detectTamperScreen(pkg, event)
            if (tamperReason != null) {
                val usedOverlay = LockdownEnforcer.enforceBlock(
                    context = this,
                    blockedPackage = pkg,
                    reason = tamperReason,
                    isTamper = true,
                )
                // Only back out if overlay permission isn't available to cover the Settings page
                if (!usedOverlay) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }
                return
            }
        }

        // 3. If user genuinely navigated to a different non-blocked app or Home, close the overlay
        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && OverlayShieldHelper.isShowing) {
            OverlayShieldHelper.dismissIfUserLeftBlockedApp(pkg)
        }
    }

    private fun detectTamperScreen(pkg: String, event: AccessibilityEvent): String? {
        val eventCls = event.className?.toString().orEmpty().lowercase()

        // NEVER block the Device Admin ACTIVATION dialog while Device Admin is NOT enabled yet!
        val deviceAdminAlreadyOn = PermissionArmorHelper.isDeviceAdminActive(this)
        if (eventCls.contains("deviceadminadd") && !deviceAdminAlreadyOn) {
            return null
        }

        val textBuffer = StringBuilder()
        event.text?.forEach { if (!it.isNullOrBlank()) textBuffer.append(' ').append(it) }
        if (!event.contentDescription.isNullOrBlank()) {
            textBuffer.append(' ').append(event.contentDescription)
        }

        val rootText = collectVisibleTextBfs(rootInActiveWindow, limit = 240).lowercase()
        val sourceText = if (event.source != null && event.source != rootInActiveWindow) {
            collectVisibleTextBfs(event.source, limit = 40).lowercase()
        } else {
            ""
        }
        val combined = "$textBuffer $sourceText $rootText".lowercase()

        // Package installer trying to uninstall NimoLock
        if (pkg.contains("packageinstaller")) {
            return if (combined.contains("nimolock") || combined.contains("ironlock")) "TAMPER_UNINSTALL" else null
        }

        // Direct Date & Time settings class or screen content check
        if (eventCls.contains("datetime") || eventCls.contains("dateandtime")) {
            return "TAMPER_CLOCK"
        }
        if (combined.contains("date & time") ||
            combined.contains("date and time") ||
            combined.contains("set time automatically") ||
            combined.contains("use network-provided time") ||
            combined.contains("select time zone")
        ) {
            return "TAMPER_CLOCK"
        }

        // PermissionController / Settings screens targeting NimoLock
        val mentionsApp = combined.contains("nimolock") ||
            combined.contains("nimolock strict blocker") ||
            combined.contains("nimolock uninstall shield") ||
            combined.contains("ironlock")
        if (!mentionsApp) return null

        // Allow granting Device Admin for the first time even if a lock is already running
        val isActivatingDeviceAdmin = !deviceAdminAlreadyOn && (
            combined.contains("activate this device admin") ||
                combined.contains("activate this device administrator") ||
                combined.contains("activate device admin")
            )
        if (isActivatingDeviceAdmin) return null

        val uninstallTerms = listOf(
            "uninstall this app",
            "do you want to uninstall",
            "uninstall nimolock",
        )
        if (uninstallTerms.any { combined.contains(it) }) {
            return "TAMPER_UNINSTALL"
        }

        val dangerTerms = mutableListOf(
            "force stop",
            "stop app",
            "uninstall",
            "clear storage",
            "clear data",
            "storage & cache",
            "disable",
            "turn off",
            "accessibility",
            "usage access",
            "display over",
            "draw over",
            "appear on top",
            "alarms & reminders",
            "battery usage",
            "app info",
        )
        // Only guard Device Admin deactivation once it is actually active
        if (deviceAdminAlreadyOn) {
            dangerTerms.add("deactivate")
            dangerTerms.add("device admin")
        }

        return if (dangerTerms.any { combined.contains(it) }) {
            "TAMPER_SETTINGS"
        } else {
            null
        }
    }

    /**
     * Breadth-first scan so top toolbar titles (e.g., "NimoLock", "App info", "Date & time")
     * and primary dialog actions are captured before deep list footers.
     */
    private fun collectVisibleTextBfs(node: AccessibilityNodeInfo?, limit: Int): String {
        if (node == null) return ""
        val sb = StringBuilder()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addLast(node)
        var visited = 0

        while (queue.isNotEmpty() && visited < limit) {
            val current = queue.removeFirst()
            visited++
            val text = current.text
            if (!text.isNullOrBlank()) {
                sb.append(' ').append(text)
            }
            val desc = current.contentDescription
            if (!desc.isNullOrBlank()) {
                sb.append(' ').append(desc)
            }
            val count = current.childCount
            for (i in 0 until count) {
                current.getChild(i)?.let { queue.addLast(it) }
            }
        }
        return sb.toString()
    }

    override fun onInterrupt() {
        OverlayShieldHelper.dismissNow()
    }

    override fun onDestroy() {
        OverlayShieldHelper.dismissNow()
        super.onDestroy()
    }
}
