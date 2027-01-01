package com.example.core

/**
 * Named per-app security presets applied inside SandboxedWebActivity and configured
 * as the app-wide default inside SettingsScreen.
 */
enum class SecurityLevel(
    val id: String,
    val label: String,
    val summary: String
) {
    MINIMAL("MINIMAL", "Minimal", "Max compatibility · ad-block & origin lock off"),
    BALANCED("BALANCED", "Balanced", "Ad-block & origin lock on · trackers & pop-ups off"),
    STRICT("STRICT", "Strict", "Tight privacy · files & screenshots blocked"),
    LOCKDOWN("LOCKDOWN", "Lockdown", "No JS, images, files, or hardware access");

    companion object {
        fun fromId(raw: String?): SecurityLevel {
            return entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: BALANCED
        }
    }
}

data class SiteSecurityConfig(
    val adBlock: Boolean,
    val originLock: Boolean,
    val allowJs: Boolean,
    val allowPopups: Boolean,
    val allowThirdPartyCookies: Boolean,
    val loadImages: Boolean,
    val autoPlayMedia: Boolean,
    val allowFileUploads: Boolean,
    val allowCamera: Boolean,
    val allowMicrophone: Boolean,
    val allowLocation: Boolean,
    val blockScreenshots: Boolean
) {
    companion object {
        fun forLevel(level: SecurityLevel): SiteSecurityConfig = when (level) {
            SecurityLevel.MINIMAL -> SiteSecurityConfig(
                adBlock = false,
                originLock = false,
                allowJs = true,
                allowPopups = true,
                allowThirdPartyCookies = true,
                loadImages = true,
                autoPlayMedia = true,
                allowFileUploads = true,
                allowCamera = false,
                allowMicrophone = false,
                allowLocation = false,
                blockScreenshots = false
            )
            SecurityLevel.BALANCED -> SiteSecurityConfig(
                adBlock = true,
                originLock = true,
                allowJs = true,
                allowPopups = false,
                allowThirdPartyCookies = false,
                loadImages = true,
                autoPlayMedia = false,
                allowFileUploads = true,
                allowCamera = false,
                allowMicrophone = false,
                allowLocation = false,
                blockScreenshots = false
            )
            SecurityLevel.STRICT -> SiteSecurityConfig(
                adBlock = true,
                originLock = true,
                allowJs = true,
                allowPopups = false,
                allowThirdPartyCookies = false,
                loadImages = true,
                autoPlayMedia = false,
                allowFileUploads = false,
                allowCamera = false,
                allowMicrophone = false,
                allowLocation = false,
                blockScreenshots = true
            )
            SecurityLevel.LOCKDOWN -> SiteSecurityConfig(
                adBlock = true,
                originLock = true,
                allowJs = false,
                allowPopups = false,
                allowThirdPartyCookies = false,
                loadImages = false,
                autoPlayMedia = false,
                allowFileUploads = false,
                allowCamera = false,
                allowMicrophone = false,
                allowLocation = false,
                blockScreenshots = true
            )
        }

        fun detectMatchingLevel(config: SiteSecurityConfig): SecurityLevel? {
            return SecurityLevel.entries.firstOrNull { forLevel(it) == config }
        }
    }
}
