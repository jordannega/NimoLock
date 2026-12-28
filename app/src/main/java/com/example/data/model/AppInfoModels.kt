package com.example.data.model

import androidx.compose.runtime.Immutable

@Immutable
data class InstalledAppItem(
    val packageName: String,
    val appName: String,
    val isSocialMedia: Boolean,
    val isSelected: Boolean,
    val isLockedInActiveSession: Boolean,
    val totalBlockedAttempts: Int,
)

@Immutable
data class ActiveLockSnapshot(
    val sessionId: Long,
    val label: String,
    val lockedPackages: Set<String>,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val durationMs: Long,
    val remainingMs: Long,
    val antiBypassEnabled: Boolean,
    val overlayEnabled: Boolean,
    val blockedAttempts: Int,
) {
    val progress: Float
        get() = if (durationMs <= 0L) 1f else {
            ((durationMs - remainingMs).toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        }
}

enum class PermissionType(
    val title: String,
    val subtitle: String,
    val criticalWeight: Int,
) {
    ACCESSIBILITY(
        title = "Accessibility Service",
        subtitle = "Instant app blocking and Settings anti-bypass shield",
        criticalWeight = 30,
    ),
    USAGE_ACCESS(
        title = "Usage Access",
        subtitle = "Fallback watchdog to detect foreground app launches",
        criticalWeight = 20,
    ),
    OVERLAY(
        title = "Display Over Other Apps",
        subtitle = "Draws an instant zero-flash lock screen over blocked apps",
        criticalWeight = 15,
    ),
    DEVICE_ADMIN(
        title = "Device Administrator",
        subtitle = "Blocks uninstalling NimoLock while a lockdown is armed",
        criticalWeight = 15,
    ),
    BATTERY_UNRESTRICTED(
        title = "Unrestricted Battery",
        subtitle = "Stops Android from killing the watchdog during long locks",
        criticalWeight = 10,
    ),
    NOTIFICATIONS(
        title = "Notifications",
        subtitle = "Shows persistent countdown and unlock completion alert",
        criticalWeight = 5,
    ),
    EXACT_ALARM(
        title = "Exact Alarms",
        subtitle = "Guarantees accurate vault unlock at the exact second",
        criticalWeight = 5,
    ),
}

@Immutable
data class PermissionStatusItem(
    val type: PermissionType,
    val isGranted: Boolean,
)

object SocialMediaCatalog {
    val knownSocialPackages = setOf(
        "com.instagram.android",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.twitter.android",
        "com.facebook.katana",
        "com.facebook.lite",
        "com.facebook.orca",
        "com.google.android.youtube",
        "com.reddit.frontpage",
        "com.snapchat.android",
        "com.instagram.barcelona",
        "com.linkedin.android",
        "com.pinterest",
        "com.tumblr",
        "tv.twitch.android.app",
        "com.discord",
        "org.telegram.messenger",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.netflix.mediaclient",
        "com.google.android.apps.youtube.music",
        "com.vimeo.android.videoapp",
        "com.bereal.ft",
        "com.quora.android",
        "com.vkontakte.android",
        "com.tencent.mm",
        "jp.naver.line.android",
        "com.badoo.mobile",
        "com.tinder",
    )

    private val socialKeywords = listOf(
        "instagram", "tiktok", "twitter", "facebook", "reddit", "snapchat",
        "threads", "youtube", "twitch", "discord", "telegram", "whatsapp",
        "pinterest", "linkedin", "netflix", "bereal", "tumblr", "social",
        "reels", "shorts", "x.com",
    )

    fun isSocialApp(packageName: String, appName: String): Boolean {
        if (knownSocialPackages.contains(packageName.lowercase())) return true
        val lowerPkg = packageName.lowercase()
        val lowerName = appName.lowercase()
        return socialKeywords.any { lowerName.contains(it) || lowerPkg.contains(it) }
    }

    val protectedSettingsPackages = setOf(
        "com.android.settings",
        "com.samsung.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller",
        "com.miui.securitycenter",
        "com.coloros.safecenter",
        "com.oplus.safecenter",
        "com.huawei.systemmanager",
        "com.vivo.permissionmanager",
        "com.oneplus.security",
    )
}
