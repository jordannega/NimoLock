package com.example.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.IronlockApplication
import com.example.data.model.SocialMediaCatalog

class LockdownAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg == "com.android.systemui") return

        val app = applicationContext as? IronlockApplication ?: return
        val cache = app.container.stateCache

        // 1. Direct blocked app check — instant interception
        if (cache.isPackageBlocked(pkg)) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            LockdownEnforcer.enforceBlock(
                context = this,
                blockedPackage = pkg,
                reason = "APP_LAUNCH",
                isTamper = false,
            )
            return
        }

        // 2. Anti-Bypass Guard while strict lockdown is active
        if (!cache.isAntiBypassActive()) return

        val isSettingsLike = SocialMediaCatalog.protectedSettingsPackages.contains(pkg) ||
            pkg.contains("settings", ignoreCase = true) ||
            pkg.contains("packageinstaller", ignoreCase = true) ||
            pkg.contains("permissioncontroller", ignoreCase = true) ||
            pkg.contains("securitycenter", ignoreCase = true)

        if (isSettingsLike) {
            val tamperReason = detectTamperScreen(pkg, event)
            if (tamperReason != null) {
                performGlobalAction(GLOBAL_ACTION_BACK)
                performGlobalAction(GLOBAL_ACTION_HOME)
                LockdownEnforcer.enforceBlock(
                    context = this,
                    blockedPackage = pkg,
                    reason = tamperReason,
                    isTamper = true,
                )
            }
        }
    }

    private fun detectTamperScreen(pkg: String, event: AccessibilityEvent): String? {
        val textBuffer = StringBuilder()
        event.text?.forEach { if (!it.isNullOrBlank()) textBuffer.append(' ').append(it) }
        if (!event.contentDescription.isNullOrBlank()) {
            textBuffer.append(' ').append(event.contentDescription)
        }
        val eventCls = event.className?.toString().orEmpty().lowercase()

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

        val uninstallTerms = listOf(
            "uninstall this app",
            "do you want to uninstall",
            "uninstall nimolock",
        )
        if (uninstallTerms.any { combined.contains(it) }) {
            return "TAMPER_UNINSTALL"
        }

        val dangerTerms = listOf(
            "force stop",
            "stop app",
            "uninstall",
            "clear storage",
            "clear data",
            "storage & cache",
            "deactivate",
            "disable",
            "turn off",
            "accessibility",
            "usage access",
            "display over",
            "draw over",
            "appear on top",
            "device admin",
            "alarms & reminders",
            "battery usage",
            "unrestricted",
            "optimized",
            "restricted",
            "app info",
        )
        return if (dangerTerms.any { combined.contains(it) }) {
            "TAMPER_SETTINGS"
        } else {
            null
        }
    }

    /**
     * Breadth-first scan so top toolbar titles (e.g., "Ironlock", "App info", "Date & time")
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
        // Nothing to release; service stays armed while enabled in Settings.
    }
}
