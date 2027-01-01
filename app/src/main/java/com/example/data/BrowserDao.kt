package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BrowserDao {
    @Query("SELECT * FROM bookmarks ORDER BY timestamp DESC")
    fun getAllBookmarks(): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmark(id: Long)

    @Query("SELECT * FROM bookmarks WHERE url = :url LIMIT 1")
    suspend fun getBookmarkByUrl(url: String): BookmarkEntity?

    @Query("SELECT * FROM history ORDER BY timestamp DESC LIMIT 150")
    fun getAllHistory(): Flow<List<HistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(history: HistoryEntity)

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteHistoryItem(id: Long)

    @Query("DELETE FROM history")
    suspend fun clearHistory()

    @Query("SELECT * FROM sandboxed_apps ORDER BY lastUsedTimestamp DESC, timestamp DESC")
    fun getAllSandboxedApps(): Flow<List<SandboxedAppEntity>>

    @Query("SELECT * FROM sandboxed_apps WHERE id = :id LIMIT 1")
    suspend fun getSandboxedAppById(id: Long): SandboxedAppEntity?

    @Query("SELECT * FROM sandboxed_apps WHERE url = :url LIMIT 1")
    suspend fun getSandboxedAppByUrl(url: String): SandboxedAppEntity?

    @Query("SELECT processSlot FROM sandboxed_apps WHERE processSlot >= 0")
    suspend fun getUsedDedicatedSlots(): List<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSandboxedApp(app: SandboxedAppEntity): Long

    @Update
    suspend fun updateSandboxedApp(app: SandboxedAppEntity)

    @Query("UPDATE sandboxed_apps SET lastUsedTimestamp = :timestamp WHERE id = :id")
    suspend fun updateAppLastUsed(id: Long, timestamp: Long)

    @Query("UPDATE sandboxed_apps SET needsWipe = :needsWipe WHERE id = :id")
    suspend fun setAppNeedsWipe(id: Long, needsWipe: Boolean)

    @Query("DELETE FROM sandboxed_apps WHERE id = :id")
    suspend fun deleteSandboxedApp(id: Long)

    @Query("SELECT * FROM settings")
    fun getAllSettings(): Flow<List<SettingsEntity>>

    @Query("SELECT value FROM settings WHERE `key` = :key LIMIT 1")
    suspend fun getSettingValue(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setSetting(setting: SettingsEntity)
}
