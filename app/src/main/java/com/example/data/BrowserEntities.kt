package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sandboxed_apps",
    indices = [Index(value = ["url"], unique = true)]
)
data class SandboxedAppEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val url: String,
    val originHost: String = "",
    val iconEmoji: String = "🌐",
    val iconColorHex: String = "#6B8260",
    val iconPath: String? = null,
    val processSlot: Int = OVERFLOW_SLOT,
    val profileKey: String = "",
    val adBlock: Boolean = true,
    val isolatedStorage: Boolean = true,
    val desktopModeDefault: Boolean = false,
    val originLockEnabled: Boolean = true,
    val allowCamera: Boolean = false,
    val allowMicrophone: Boolean = false,
    val allowLocation: Boolean = false,
    // Chrome-style per-app Site Settings (v3)
    val allowFileUploads: Boolean = true,
    val allowJs: Boolean = true,
    val allowPopups: Boolean = false,
    val allowThirdPartyCookies: Boolean = false,
    val loadImages: Boolean = true,
    val autoPlayMedia: Boolean = false,
    val textZoomPercent: Int = 100,
    // Security preset, per-app theme & display mode (v4)
    val securityLevel: String = "INHERIT",
    val themeModeOverride: String = "INHERIT",
    val blockScreenshots: Boolean = false,
    val immersiveFullscreen: Boolean = false,
    // Biometric lock, auto-wipe privacy, custom UA & userscripts (v5)
    val biometricLockEnabled: Boolean = false,
    val autoWipeOnClose: Boolean = false,
    val customUserAgent: String = "",
    val userScript: String = "",
    val userCss: String = "",
    val userScriptEnabled: Boolean = true,
    // Per-app DNS & VPN overrides (v6)
    val dnsOverride: String = "INHERIT",
    val vpnPolicy: String = "INHERIT",
    val needsWipe: Boolean = false,
    val lastUsedTimestamp: Long = System.currentTimeMillis(),
    val timestamp: Long = System.currentTimeMillis()
) {
    companion object {
        const val DEDICATED_SLOT_COUNT = 10
        const val OVERFLOW_SLOT = -1
        const val SECRET_SLOT = -2
    }

    val isDedicatedProcess: Boolean
        get() = processSlot in 0 until DEDICATED_SLOT_COUNT
}

@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val key: String,
    val value: String
)
