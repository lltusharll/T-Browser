package com.example.ui

import android.app.Application
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AdBlocker
import com.example.core.DohProbeResult
import com.example.core.DohResolver
import com.example.core.KnownVpnApp
import com.example.core.ManifestMetadataFetcher
import com.example.core.NetworkPrivacyManager
import com.example.core.PwaMetadata
import com.example.core.SandboxLauncher
import com.example.core.SearchEngine
import com.example.core.SecurityGuard
import com.example.core.UrlFormatter
import com.example.data.BookmarkEntity
import com.example.data.BrowserDatabase
import com.example.data.BrowserRepository
import com.example.data.HistoryEntity
import com.example.data.SandboxedAppEntity
import com.example.ui.theme.AccentPalette
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

data class TabItem(
    val id: String = UUID.randomUUID().toString(),
    val url: String = SecurityGuard.START_PAGE_URL,
    val title: String = "Start Page",
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isIncognito: Boolean = false,
    val loadCommandVersion: Int = 0
) {
    val isStartPage: Boolean get() = SecurityGuard.isStartPage(url)
}

enum class AppScreen {
    BROWSER,
    TABS,
    SANDBOXED_APPS,
    BOOKMARKS_HISTORY,
    SETTINGS
}

class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    private val _currentScreen = MutableStateFlow(AppScreen.BROWSER)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _tabs = MutableStateFlow(listOf(TabItem()))
    val tabs: StateFlow<List<TabItem>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow(_tabs.value.first().id)
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    private val _adBlockEnabled = MutableStateFlow(true)
    val adBlockEnabled: StateFlow<Boolean> = _adBlockEnabled.asStateFlow()

    private val _httpsOnlyMode = MutableStateFlow(true)
    val httpsOnlyMode: StateFlow<Boolean> = _httpsOnlyMode.asStateFlow()

    private val _blockedCount = MutableStateFlow(0)
    val blockedCount: StateFlow<Int> = _blockedCount.asStateFlow()

    private val _themeMode = MutableStateFlow(ThemeMode.AMOLED_DARK)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _accentPalette = MutableStateFlow(AccentPalette.SAGE)
    val accentPalette: StateFlow<AccentPalette> = _accentPalette.asStateFlow()

    private val _forceDarkWeb = MutableStateFlow(true)
    val forceDarkWeb: StateFlow<Boolean> = _forceDarkWeb.asStateFlow()

    private val _desktopModeEnabled = MutableStateFlow(false)
    val desktopModeEnabled: StateFlow<Boolean> = _desktopModeEnabled.asStateFlow()

    private val _softwareRendering = MutableStateFlow(false)
    val softwareRendering: StateFlow<Boolean> = _softwareRendering.asStateFlow()

    private val _defaultSearchEngine = MutableStateFlow(SearchEngine.GOOGLE)
    val defaultSearchEngine: StateFlow<SearchEngine> = _defaultSearchEngine.asStateFlow()

    private val _selectedDohResolverId = MutableStateFlow(NetworkPrivacyManager.resolvers.first().id)
    val selectedDohResolverId: StateFlow<String> = _selectedDohResolverId.asStateFlow()

    private val _dohProbeResult = MutableStateFlow<DohProbeResult?>(null)
    val dohProbeResult: StateFlow<DohProbeResult?> = _dohProbeResult.asStateFlow()

    private val _isProbingDoh = MutableStateFlow(false)
    val isProbingDoh: StateFlow<Boolean> = _isProbingDoh.asStateFlow()

    private val _knownVpnApps = MutableStateFlow<List<KnownVpnApp>>(emptyList())
    val knownVpnApps: StateFlow<List<KnownVpnApp>> = _knownVpnApps.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    private val repository: BrowserRepository
    val networkPrivacyManager: NetworkPrivacyManager = NetworkPrivacyManager(application)
    val isVpnActive: StateFlow<Boolean> = networkPrivacyManager.isVpnActive

    val bookmarks: Flow<List<BookmarkEntity>>
    val history: Flow<List<HistoryEntity>>
    val sandboxedApps: Flow<List<SandboxedAppEntity>>

    init {
        val db = BrowserDatabase.getDatabase(application)
        repository = BrowserRepository(db.browserDao())
        bookmarks = repository.bookmarks
        history = repository.history
        sandboxedApps = repository.sandboxedApps
        networkPrivacyManager.startMonitoring()
        refreshVpnApps()
        loadInitialSettings()
    }

    override fun onCleared() {
        networkPrivacyManager.stopMonitoring()
        super.onCleared()
    }

    private fun loadInitialSettings() {
        viewModelScope.launch {
            _adBlockEnabled.value = repository.getSetting("ad_block", "true").toBoolean()
            _httpsOnlyMode.value = repository.getSetting("https_only", "true").toBoolean()
            _themeMode.value = ThemeMode.fromValue(repository.getSetting("theme_mode", ThemeMode.AMOLED_DARK.name))
            _accentPalette.value = AccentPalette.fromValue(repository.getSetting("accent_palette", AccentPalette.SAGE.name))
            _forceDarkWeb.value = repository.getSetting("dark_mode", "true").toBoolean()
            _desktopModeEnabled.value = repository.getSetting("desktop_mode", "false").toBoolean()
            _softwareRendering.value = repository.getSetting("software_rendering", "false").toBoolean()
            _defaultSearchEngine.value = SearchEngine.fromName(repository.getSetting("search_engine", "Google"))
            _selectedDohResolverId.value = repository.getSetting("doh_resolver_id", NetworkPrivacyManager.resolvers.first().id)
        }
    }

    fun setScreen(screen: AppScreen) {
        if (screen == AppScreen.SETTINGS) {
            networkPrivacyManager.refreshVpnStatus()
            refreshVpnApps()
        }
        _currentScreen.value = screen
    }

    fun refreshVpnApps() {
        _knownVpnApps.value = networkPrivacyManager.getKnownVpnApps()
    }

    fun openStartPageInActiveTab() {
        val activeId = _activeTabId.value
        _tabs.value = _tabs.value.map { tab ->
            if (tab.id == activeId) {
                tab.copy(
                    url = SecurityGuard.START_PAGE_URL,
                    title = "Start Page",
                    progress = 0,
                    canGoBack = false,
                    canGoForward = false
                )
            } else tab
        }
        _currentScreen.value = AppScreen.BROWSER
    }

    fun openNewTab(url: String? = null, isIncognito: Boolean = false) {
        val isStart = url.isNullOrBlank() || SecurityGuard.isStartPage(url)
        val targetUrl = if (isStart) {
            SecurityGuard.START_PAGE_URL
        } else {
            val formatted = UrlFormatter.formatUrlOrSearch(url, _defaultSearchEngine.value)
            if (_httpsOnlyMode.value) SecurityGuard.upgradeToHttps(formatted) else formatted
        }
        val initialTitle = if (isStart) "Start Page" else UrlFormatter.displayHost(targetUrl)
        val newTab = TabItem(
            url = targetUrl,
            title = initialTitle,
            isIncognito = isIncognito,
            loadCommandVersion = if (isStart) 0 else 1
        )
        _tabs.value = _tabs.value + newTab
        _activeTabId.value = newTab.id
        _currentScreen.value = AppScreen.BROWSER
    }

    fun closeTab(tabId: String) {
        val currentTabs = _tabs.value
        if (currentTabs.size <= 1) {
            val fresh = TabItem(url = SecurityGuard.START_PAGE_URL, title = "Start Page")
            _tabs.value = listOf(fresh)
            _activeTabId.value = fresh.id
            return
        }
        val index = currentTabs.indexOfFirst { it.id == tabId }
        val updatedTabs = currentTabs.filter { it.id != tabId }
        _tabs.value = updatedTabs
        if (_activeTabId.value == tabId && updatedTabs.isNotEmpty()) {
            val newIndex = (index - 1).coerceAtLeast(0).coerceAtMost(updatedTabs.lastIndex)
            _activeTabId.value = updatedTabs[newIndex].id
        }
    }

    fun setActiveTab(tabId: String) {
        _activeTabId.value = tabId
        _currentScreen.value = AppScreen.BROWSER
    }

    fun navigateActiveTab(input: String) {
        if (SecurityGuard.isStartPage(input)) {
            openStartPageInActiveTab()
            return
        }
        val activeId = _activeTabId.value
        val formattedRaw = UrlFormatter.formatUrlOrSearch(input, _defaultSearchEngine.value)
        val formattedUrl = if (_httpsOnlyMode.value) SecurityGuard.upgradeToHttps(formattedRaw) else formattedRaw
        _tabs.value = _tabs.value.map { tab ->
            if (tab.id == activeId) {
                tab.copy(
                    url = formattedUrl,
                    title = UrlFormatter.displayHost(formattedUrl),
                    progress = 5,
                    loadCommandVersion = tab.loadCommandVersion + 1
                )
            } else tab
        }
    }

    fun updateTabPageStarted(tabId: String, url: String, title: String, canGoBack: Boolean, canGoForward: Boolean) {
        _tabs.value = _tabs.value.map { tab ->
            if (tab.id == tabId && !tab.isStartPage) {
                tab.copy(
                    url = url,
                    title = title.ifBlank { UrlFormatter.displayHost(url) },
                    progress = if (tab.progress < 10) 10 else tab.progress,
                    canGoBack = canGoBack,
                    canGoForward = canGoForward
                )
            } else tab
        }
    }

    fun updateTabPageFinished(tabId: String, url: String, title: String, canGoBack: Boolean, canGoForward: Boolean) {
        var shouldRecordHistory = false
        _tabs.value = _tabs.value.map { tab ->
            if (tab.id == tabId && !tab.isStartPage) {
                shouldRecordHistory = !tab.isIncognito
                tab.copy(
                    url = url,
                    title = title.ifBlank { UrlFormatter.displayHost(url) },
                    progress = 100,
                    canGoBack = canGoBack,
                    canGoForward = canGoForward
                )
            } else tab
        }
        if (shouldRecordHistory && url.startsWith("http")) {
            viewModelScope.launch {
                repository.addHistory(title.ifBlank { UrlFormatter.displayHost(url) }, url)
            }
        }
    }

    fun updateTabProgress(tabId: String, progress: Int, canGoBack: Boolean, canGoForward: Boolean) {
        _tabs.value = _tabs.value.map { tab ->
            if (tab.id == tabId && !tab.isStartPage) {
                tab.copy(progress = progress, canGoBack = canGoBack, canGoForward = canGoForward)
            } else tab
        }
    }

    fun refreshBlockedCount() {
        _blockedCount.value = AdBlocker.getBlockedCount()
    }

    // Bookmarks & History
    fun toggleBookmark(title: String, url: String, existingId: Long?) {
        if (SecurityGuard.isStartPage(url)) return
        viewModelScope.launch {
            if (existingId != null) {
                repository.removeBookmark(existingId)
                _toastMessages.tryEmit("Bookmark removed")
            } else {
                repository.addBookmark(title, url)
                _toastMessages.tryEmit("Saved to bookmarks")
            }
        }
    }

    fun removeBookmark(id: Long) {
        viewModelScope.launch { repository.removeBookmark(id) }
    }

    fun removeHistory(id: Long) {
        viewModelScope.launch { repository.removeHistory(id) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _toastMessages.tryEmit("History cleared")
        }
    }

    fun clearAllBrowsingData() {
        viewModelScope.launch {
            repository.clearHistory()
            try {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
            } catch (_: Exception) {
            }
            _toastMessages.tryEmit("Cleared history, cookies, and web storage")
        }
    }

    // Sandboxed Apps
    suspend fun fetchPwaMetadata(url: String, fallbackTitle: String): PwaMetadata {
        return ManifestMetadataFetcher.fetchMetadata(getApplication(), url, fallbackTitle)
    }

    fun installOrUpdateSandboxedApp(
        name: String,
        url: String,
        iconEmoji: String,
        iconColorHex: String,
        iconPath: String?,
        adBlock: Boolean,
        desktopModeDefault: Boolean,
        originLockEnabled: Boolean,
        allowCamera: Boolean,
        allowMicrophone: Boolean,
        allowLocation: Boolean,
        pinToHomeScreen: Boolean,
        allCurrentApps: List<SandboxedAppEntity>
    ) {
        viewModelScope.launch {
            val normalizedUrl = if (_httpsOnlyMode.value) SecurityGuard.upgradeToHttps(url) else url
            val saved = repository.saveSandboxedApp(
                name = name,
                url = normalizedUrl,
                iconEmoji = iconEmoji,
                iconColorHex = iconColorHex,
                iconPath = iconPath,
                adBlock = adBlock,
                desktopModeDefault = desktopModeDefault,
                originLockEnabled = originLockEnabled,
                allowCamera = allowCamera,
                allowMicrophone = allowMicrophone,
                allowLocation = allowLocation
            )
            val updatedList = (allCurrentApps.filterNot { it.id == saved.id } + saved)
            SandboxLauncher.syncDynamicShortcuts(getApplication(), updatedList, _softwareRendering.value)

            if (pinToHomeScreen) {
                val requested = SandboxLauncher.requestPinShortcut(getApplication(), saved, _softwareRendering.value)
                _toastMessages.tryEmit(
                    if (requested) "Installed '${saved.name}' — pinned & added to Apps Manager"
                    else "Installed '${saved.name}' in Apps Manager"
                )
            } else {
                _toastMessages.tryEmit("Saved '${saved.name}' rules")
            }
        }
    }

    fun launchSandboxedApp(app: SandboxedAppEntity) {
        viewModelScope.launch {
            repository.touchSandboxedApp(app.id)
        }
        SandboxLauncher.launch(getApplication(), app, _softwareRendering.value)
    }

    fun pinSandboxedApp(app: SandboxedAppEntity) {
        val requested = SandboxLauncher.requestPinShortcut(getApplication(), app, _softwareRendering.value)
        _toastMessages.tryEmit(
            if (requested) "Pin prompt sent for '${app.name}'"
            else "Launcher doesn't support pinning — launch from Apps Manager"
        )
    }

    fun promoteToDedicatedSlot(app: SandboxedAppEntity) {
        viewModelScope.launch {
            val promoted = repository.promoteToDedicatedSlot(app)
            if (promoted != null) {
                _toastMessages.tryEmit("Moved '${app.name}' to Isolated PID #${promoted.processSlot}")
            } else {
                _toastMessages.tryEmit("All 10 dedicated PID slots are in use. Remove an app to free a slot.")
            }
        }
    }

    fun requestWipeSandboxedApp(app: SandboxedAppEntity) {
        viewModelScope.launch {
            repository.markAppNeedsWipe(app.id, true)
            _toastMessages.tryEmit("'${app.name}' data will wipe cleanly on next launch")
        }
    }

    fun wipeAllOverflowApps(apps: List<SandboxedAppEntity>) {
        viewModelScope.launch {
            val overflow = apps.filter { !it.isDedicatedProcess }
            overflow.forEach { repository.markAppNeedsWipe(it.id, true) }
            _toastMessages.tryEmit("Scheduled wipe for ${overflow.size} overflow app(s)")
        }
    }

    fun removeSandboxedApp(app: SandboxedAppEntity) {
        viewModelScope.launch {
            SandboxLauncher.removeDynamicShortcut(getApplication(), app)
            repository.removeSandboxedApp(app.id)
            _toastMessages.tryEmit("Removed '${app.name}' and freed its sandbox slot")
        }
    }

    // Settings
    fun setAdBlock(enabled: Boolean) {
        _adBlockEnabled.value = enabled
        viewModelScope.launch { repository.setSetting("ad_block", enabled.toString()) }
    }

    fun setHttpsOnlyMode(enabled: Boolean) {
        _httpsOnlyMode.value = enabled
        viewModelScope.launch { repository.setSetting("https_only", enabled.toString()) }
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        viewModelScope.launch { repository.setSetting("theme_mode", mode.name) }
    }

    fun setAccentPalette(palette: AccentPalette) {
        _accentPalette.value = palette
        viewModelScope.launch { repository.setSetting("accent_palette", palette.name) }
    }

    fun setForceDarkWeb(enabled: Boolean) {
        _forceDarkWeb.value = enabled
        viewModelScope.launch { repository.setSetting("dark_mode", enabled.toString()) }
    }

    fun setDesktopMode(enabled: Boolean) {
        _desktopModeEnabled.value = enabled
        viewModelScope.launch { repository.setSetting("desktop_mode", enabled.toString()) }
    }

    fun setSoftwareRendering(enabled: Boolean) {
        _softwareRendering.value = enabled
        viewModelScope.launch { repository.setSetting("software_rendering", enabled.toString()) }
    }

    fun setSearchEngine(engine: SearchEngine) {
        _defaultSearchEngine.value = engine
        viewModelScope.launch { repository.setSetting("search_engine", engine.displayName) }
    }

    fun setDohResolver(resolver: DohResolver) {
        _selectedDohResolverId.value = resolver.id
        _dohProbeResult.value = null
        viewModelScope.launch { repository.setSetting("doh_resolver_id", resolver.id) }
    }

    fun runDohProbe() {
        val resolver = NetworkPrivacyManager.getResolverById(_selectedDohResolverId.value)
        viewModelScope.launch {
            _isProbingDoh.value = true
            _dohProbeResult.value = networkPrivacyManager.testDohResolver(resolver)
            _isProbingDoh.value = false
        }
    }
}
