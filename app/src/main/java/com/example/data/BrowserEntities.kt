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
    val iconColorHex: String = "#0F766E",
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
    val needsWipe: Boolean = false,
    val lastUsedTimestamp: Long = System.currentTimeMillis(),
    val timestamp: Long = System.currentTimeMillis()
) {
    companion object {
        const val DEDICATED_SLOT_COUNT = 10
        const val OVERFLOW_SLOT = -1
    }

    val isDedicatedProcess: Boolean
        get() = processSlot in 0 until DEDICATED_SLOT_COUNT
}

@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val key: String,
    val value: String
)
