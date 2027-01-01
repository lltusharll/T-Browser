package com.example.data

import com.example.core.ProcessSlotAllocator
import com.example.core.UrlFormatter
import kotlinx.coroutines.flow.Flow

class BrowserRepository(private val dao: BrowserDao) {
    val bookmarks: Flow<List<BookmarkEntity>> = dao.getAllBookmarks()
    val history: Flow<List<HistoryEntity>> = dao.getAllHistory()
    val sandboxedApps: Flow<List<SandboxedAppEntity>> = dao.getAllSandboxedApps()
    val settings: Flow<List<SettingsEntity>> = dao.getAllSettings()

    suspend fun addBookmark(title: String, url: String) {
        dao.insertBookmark(BookmarkEntity(title = title.ifBlank { url }, url = url))
    }

    suspend fun removeBookmark(id: Long) {
        dao.deleteBookmark(id)
    }

    suspend fun isBookmarked(url: String): Boolean {
        return dao.getBookmarkByUrl(url) != null
    }

    suspend fun addHistory(title: String, url: String) {
        dao.insertHistory(HistoryEntity(title = title.ifBlank { url }, url = url))
    }

    suspend fun removeHistory(id: Long) {
        dao.deleteHistoryItem(id)
    }

    suspend fun clearHistory() {
        dao.clearHistory()
    }

    suspend fun getSandboxedAppById(id: Long): SandboxedAppEntity? = dao.getSandboxedAppById(id)

    suspend fun getSandboxedAppByUrl(url: String): SandboxedAppEntity? {
        return dao.getSandboxedAppByUrl(UrlFormatter.normalizeAppUrl(url))
    }

    suspend fun saveSandboxedApp(
        name: String,
        url: String,
        iconEmoji: String,
        iconColorHex: String = "#0F766E",
        iconPath: String? = null,
        adBlock: Boolean = true,
        desktopModeDefault: Boolean = false,
        originLockEnabled: Boolean = true,
        allowCamera: Boolean = false,
        allowMicrophone: Boolean = false,
        allowLocation: Boolean = false
    ): SandboxedAppEntity {
        val normalizedUrl = UrlFormatter.normalizeAppUrl(url)
        val existing = dao.getSandboxedAppByUrl(normalizedUrl)
        val host = UrlFormatter.extractHost(normalizedUrl)
        val now = System.currentTimeMillis()

        if (existing != null) {
            val updated = existing.copy(
                name = name.ifBlank { existing.name },
                originHost = host,
                iconEmoji = iconEmoji.ifBlank { existing.iconEmoji },
                iconColorHex = iconColorHex.ifBlank { existing.iconColorHex },
                iconPath = iconPath ?: existing.iconPath,
                adBlock = adBlock,
                desktopModeDefault = desktopModeDefault,
                originLockEnabled = originLockEnabled,
                allowCamera = allowCamera,
                allowMicrophone = allowMicrophone,
                allowLocation = allowLocation,
                lastUsedTimestamp = now
            )
            dao.updateSandboxedApp(updated)
            return updated
        }

        val usedSlots = dao.getUsedDedicatedSlots()
        val allocatedSlot = ProcessSlotAllocator.allocateSlot(usedSlots)
        val safeHost = host.replace(Regex("[^a-zA-Z0-9_]"), "_").take(24).ifBlank { "app" }
        val profileKey = "profile_${safeHost}_${now % 100000}"

        val entity = SandboxedAppEntity(
            name = name.ifBlank { host.ifBlank { "Web App" } },
            url = normalizedUrl,
            originHost = host,
            iconEmoji = iconEmoji.ifBlank { "🌐" },
            iconColorHex = iconColorHex.ifBlank { "#0F766E" },
            iconPath = iconPath,
            processSlot = allocatedSlot,
            profileKey = profileKey,
            adBlock = adBlock,
            isolatedStorage = true,
            desktopModeDefault = desktopModeDefault,
            originLockEnabled = originLockEnabled,
            allowCamera = allowCamera,
            allowMicrophone = allowMicrophone,
            allowLocation = allowLocation,
            needsWipe = allocatedSlot >= 0, // Guarantee fresh clean slot directory on first boot
            lastUsedTimestamp = now,
            timestamp = now
        )
        val newId = dao.insertSandboxedApp(entity)
        return entity.copy(id = newId)
    }

    suspend fun updateSandboxedApp(app: SandboxedAppEntity) {
        dao.updateSandboxedApp(app)
    }

    suspend fun promoteToDedicatedSlot(app: SandboxedAppEntity): SandboxedAppEntity? {
        if (app.isDedicatedProcess) return app
        val freeSlot = ProcessSlotAllocator.allocateSlot(dao.getUsedDedicatedSlots())
        if (freeSlot == SandboxedAppEntity.OVERFLOW_SLOT) return null
        val updated = app.copy(processSlot = freeSlot, needsWipe = true)
        dao.updateSandboxedApp(updated)
        return updated
    }

    suspend fun touchSandboxedApp(id: Long) {
        dao.updateAppLastUsed(id, System.currentTimeMillis())
    }

    suspend fun markAppNeedsWipe(id: Long, needsWipe: Boolean) {
        dao.setAppNeedsWipe(id, needsWipe)
    }

    suspend fun removeSandboxedApp(id: Long) {
        dao.deleteSandboxedApp(id)
    }

    suspend fun getSetting(key: String, defaultValue: String): String {
        return dao.getSettingValue(key) ?: defaultValue
    }

    suspend fun setSetting(key: String, value: String) {
        dao.setSetting(SettingsEntity(key = key, value = value))
    }
}
