package com.example.ui

import android.app.Application
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AdBlocker
import com.example.core.AppBackupManager
import com.example.core.AppLinkRouter
import com.example.core.DohProbeResult
import com.example.core.DohResolver
import com.example.core.KnownVpnApp
import com.example.core.ManifestMetadataFetcher
import com.example.core.NetworkPrivacyManager
import com.example.core.PwaMetadata
import com.example.core.SandboxLauncher
import com.example.core.SearchEngine
import com.example.core.SecurityGuard
import com.example.core.SecurityLevel
import com.example.core.SiteSecurityConfig
import com.example.core.UrlFormatter
import com.example.data.BookmarkEntity
import com.example.data.BrowserDatabase
import com.example.data.BrowserRepository
import com.example.data.HistoryEntity
import com.example.data.SandboxedAppEntity
import com.example.ui.components.InstallSandboxRequest
import com.example.ui.theme.AccentPalette
import com.example.ui.theme.CuratedPalette
import com.example.ui.theme.SagaSagePrimaryHex
import com.example.ui.theme.SagaSageSecondaryHex
import com.example.ui.theme.ThemeConfig
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemeSurfaceStyle
import com.example.ui.theme.normalizeHex
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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

    private val _defaultSecurityLevel = MutableStateFlow(SecurityLevel.BALANCED)
    val defaultSecurityLevel: StateFlow<SecurityLevel> = _defaultSecurityLevel.asStateFlow()

    private val _blockedCount = MutableStateFlow(0)
    val blockedCount: StateFlow<Int> = _blockedCount.asStateFlow()

    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _accentPalette = MutableStateFlow(AccentPalette.SAGE)
    val accentPalette: StateFlow<AccentPalette> = _accentPalette.asStateFlow()

    private val _themeConfig = MutableStateFlow(ThemeConfig())
    val themeConfig: StateFlow<ThemeConfig> = _themeConfig.asStateFlow()

    private val _forceDarkWeb = MutableStateFlow(false)
    val forceDarkWeb: StateFlow<Boolean> = _forceDarkWeb.asStateFlow()

    private val _desktopModeEnabled = MutableStateFlow(false)
    val desktopModeEnabled: StateFlow<Boolean> = _desktopModeEnabled.asStateFlow()

    private val _softwareRendering = MutableStateFlow(false)
    val softwareRendering: StateFlow<Boolean> = _softwareRendering.asStateFlow()

    private val _defaultSearchEngine = MutableStateFlow(SearchEngine.GOOGLE)
    val defaultSearchEngine: StateFlow<SearchEngine> = _defaultSearchEngine.asStateFlow()

    private val _autoRouteIsolatedLinks = MutableStateFlow(true)
    val autoRouteIsolatedLinks: StateFlow<Boolean> = _autoRouteIsolatedLinks.asStateFlow()

    private val _selectedDohResolverId = MutableStateFlow(NetworkPrivacyManager.resolvers.first().id)
    val selectedDohResolverId: StateFlow<String> = _selectedDohResolverId.asStateFlow()

    private val _dnsEnabled = MutableStateFlow(true)
    val dnsEnabled: StateFlow<Boolean> = _dnsEnabled.asStateFlow()

    private val _vpnEnabled = MutableStateFlow(true)
    val vpnEnabled: StateFlow<Boolean> = _vpnEnabled.asStateFlow()

    private val _dohProbeResult = MutableStateFlow<DohProbeResult?>(null)
    val dohProbeResult: StateFlow<DohProbeResult?> = _dohProbeResult.asStateFlow()

    private val _isProbingDoh = MutableStateFlow(false)
    val isProbingDoh: StateFlow<Boolean> = _isProbingDoh.asStateFlow()

    private val _knownVpnApps = MutableStateFlow<List<KnownVpnApp>>(emptyList())
    val knownVpnApps: StateFlow<List<KnownVpnApp>> = _knownVpnApps.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    private val _trimMemoryEvents = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val trimMemoryEvents: SharedFlow<Int> = _trimMemoryEvents.asSharedFlow()

    private val repository: BrowserRepository
    val networkPrivacyManager: NetworkPrivacyManager = NetworkPrivacyManager(application)
    val isVpnActive: StateFlow<Boolean> = networkPrivacyManager.isVpnActive

    fun onTrimMemory(level: Int) {
        _trimMemoryEvents.tryEmit(level)
    }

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
            _defaultSecurityLevel.value = SecurityLevel.fromId(repository.getSetting("default_security_level", SecurityLevel.BALANCED.id))
            val loadedMode = ThemeMode.fromValue(repository.getSetting("theme_mode", ThemeMode.SYSTEM.name))
            val loadedPaletteLegacy = AccentPalette.fromValue(repository.getSetting("accent_palette", AccentPalette.SAGE.name))
            val defaultCurated = loadedPaletteLegacy.toCurated()
            val loadedPrimary = normalizeHex(repository.getSetting("theme_primary_hex", defaultCurated.primaryHex), SagaSagePrimaryHex)
            val loadedSecondary = normalizeHex(repository.getSetting("theme_secondary_hex", defaultCurated.secondaryHex), SagaSageSecondaryHex)
            val loadedSurface = ThemeSurfaceStyle.fromValue(repository.getSetting("theme_surface_style", ThemeSurfaceStyle.SOLID.name))
            val loadedTint = repository.getSetting("theme_tint_bg", "true").toBoolean()
            val loadedAmoled = repository.getSetting("theme_amoled_black", (loadedMode == ThemeMode.AMOLED_DARK).toString()).toBoolean()

            _themeMode.value = loadedMode
            _accentPalette.value = loadedPaletteLegacy
            _themeConfig.value = ThemeConfig(
                themeMode = if (loadedMode == ThemeMode.AMOLED_DARK) ThemeMode.DARK else loadedMode,
                surfaceStyle = loadedSurface,
                primaryHex = loadedPrimary,
                secondaryHex = loadedSecondary,
                tintBackground = loadedTint,
                amoledBlack = loadedAmoled
            )
            _forceDarkWeb.value = repository.getSetting("dark_mode", "false").toBoolean()
            _desktopModeEnabled.value = repository.getSetting("desktop_mode", "false").toBoolean()
            _softwareRendering.value = repository.getSetting("software_rendering", "false").toBoolean()
            _defaultSearchEngine.value = SearchEngine.fromName(repository.getSetting("search_engine", "Google"))
            _autoRouteIsolatedLinks.value = repository.getSetting("auto_route_isolated_links", "true").toBoolean()
            _selectedDohResolverId.value = repository.getSetting("doh_resolver_id", NetworkPrivacyManager.resolvers.first().id)
            val dnsOn = repository.getSetting("dns_enabled", "true").toBoolean()
            val vpnOn = repository.getSetting("vpn_enabled", "true").toBoolean()
            _dnsEnabled.value = dnsOn
            _vpnEnabled.value = vpnOn
            if (!vpnOn) {
                networkPrivacyManager.stopMonitoring()
            }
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

    fun resetToFreshTab() {
        val fresh = TabItem(url = SecurityGuard.START_PAGE_URL, title = "Start Page")
        _tabs.value = listOf(fresh)
        _activeTabId.value = fresh.id
        _currentScreen.value = AppScreen.BROWSER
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

    /**
     * Routes incoming external HTTP(S) links into a matching isolated container when enabled,
     * falling back cleanly to a normal browser tab if no isolated app owns the domain.
     */
    fun handleIncomingExternalUrl(url: String, context: Context) {
        viewModelScope.launch {
            val enabled = repository.getSetting("auto_route_isolated_links", "true").toBoolean()
            _autoRouteIsolatedLinks.value = enabled
            val httpsOnly = repository.getSetting("https_only", "true").toBoolean()
            val safeTarget = if (httpsOnly) SecurityGuard.upgradeToHttps(url) else url
            if (enabled) {
                val apps = sandboxedApps.first()
                val match = AppLinkRouter.findMatchingApp(safeTarget, apps)
                if (match != null) {
                    repository.touchSandboxedApp(match.id)
                    val launched = SandboxLauncher.launch(
                        context = context,
                        app = match,
                        forceSoftwareRendering = _softwareRendering.value,
                        overrideUrl = safeTarget,
                        mainDnsEnabled = _dnsEnabled.value,
                        mainVpnEnabled = _vpnEnabled.value
                    )
                    if (launched) {
                        _toastMessages.tryEmit("Opening in ${match.name}")
                        return@launch
                    }
                }
            }
            openNewTab(safeTarget)
        }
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

    fun switchTabRelative(delta: Int) {
        val currentTabs = _tabs.value
        if (currentTabs.size <= 1) return
        val currentIndex = currentTabs.indexOfFirst { it.id == _activeTabId.value }.coerceAtLeast(0)
        val nextIndex = (currentIndex + delta).mod(currentTabs.size)
        _activeTabId.value = currentTabs[nextIndex].id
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
        req: InstallSandboxRequest,
        allCurrentApps: List<SandboxedAppEntity>,
        activityContext: Context? = null
    ) {
        viewModelScope.launch {
            val normalizedUrl = if (_httpsOnlyMode.value) SecurityGuard.upgradeToHttps(req.url) else req.url
            val existing = allCurrentApps.firstOrNull { it.url == UrlFormatter.normalizeAppUrl(normalizedUrl) }
            val preset = SiteSecurityConfig.forLevel(SecurityLevel.fromId(req.securityLevel))
            val saved = repository.saveSandboxedApp(
                name = req.name,
                url = normalizedUrl,
                iconEmoji = req.emoji,
                iconColorHex = req.colorHex,
                iconPath = req.iconPath,
                adBlock = req.adBlock,
                desktopModeDefault = req.desktopDefault,
                originLockEnabled = req.originLock,
                allowCamera = req.allowCam,
                allowMicrophone = req.allowMic,
                allowLocation = req.allowLoc,
                allowFileUploads = req.allowFiles,
                allowJs = existing?.allowJs ?: preset.allowJs,
                allowPopups = existing?.allowPopups ?: preset.allowPopups,
                allowThirdPartyCookies = existing?.allowThirdPartyCookies ?: preset.allowThirdPartyCookies,
                loadImages = existing?.loadImages ?: preset.loadImages,
                autoPlayMedia = existing?.autoPlayMedia ?: preset.autoPlayMedia,
                textZoomPercent = existing?.textZoomPercent ?: 100,
                securityLevel = req.securityLevel,
                themeModeOverride = req.themeModeOverride,
                blockScreenshots = req.blockScreenshots,
                immersiveFullscreen = req.immersiveFullscreen,
                biometricLockEnabled = req.biometricLockEnabled,
                autoWipeOnClose = req.autoWipeOnClose,
                customUserAgent = existing?.customUserAgent ?: "",
                userScript = existing?.userScript ?: "",
                userCss = existing?.userCss ?: "",
                userScriptEnabled = existing?.userScriptEnabled ?: true,
                dnsOverride = req.dnsOverride,
                vpnPolicy = req.vpnPolicy
            )
            val updatedList = (allCurrentApps.filterNot { it.id == saved.id } + saved)
            SandboxLauncher.syncDynamicShortcuts(getApplication(), updatedList, _softwareRendering.value)

            if (req.pinToHome) {
                SandboxLauncher.requestPinShortcut(getApplication(), saved, _softwareRendering.value)
            }

            if (req.copyCurrentCookiesOnce && existing == null) {
                val hostCookies = runCatching { CookieManager.getInstance().getCookie(normalizedUrl) }.getOrNull()
                if (!hostCookies.isNullOrBlank()) {
                    SandboxLauncher.launch(
                        context = activityContext ?: getApplication(),
                        app = saved,
                        forceSoftwareRendering = _softwareRendering.value,
                        seedCookies = hostCookies,
                        mainDnsEnabled = _dnsEnabled.value,
                        mainVpnEnabled = _vpnEnabled.value
                    )
                    _toastMessages.tryEmit("Isolated '${saved.name}' with one-time login handoff")
                } else {
                    _toastMessages.tryEmit("Installed '${saved.name}' (no active login cookies found for this domain)")
                }
            } else if (req.pinToHome) {
                _toastMessages.tryEmit("Installed '${saved.name}' & pinned to home")
            } else {
                _toastMessages.tryEmit("Saved '${saved.name}' settings")
            }
        }
    }

    fun launchSandboxedApp(app: SandboxedAppEntity, activityContext: Context? = null) {
        viewModelScope.launch {
            repository.touchSandboxedApp(app.id)
        }
        val launched = SandboxLauncher.launch(
            context = activityContext ?: getApplication(),
            app = app,
            forceSoftwareRendering = _softwareRendering.value,
            mainDnsEnabled = _dnsEnabled.value,
            mainVpnEnabled = _vpnEnabled.value
        )
        if (!launched) {
            _toastMessages.tryEmit("Couldn't launch '${app.name}'")
        }
    }

    fun launchSecretSession(
        urlOrQuery: String,
        title: String = "Secret Session",
        activityContext: Context? = null
    ) {
        val raw = if (urlOrQuery.isBlank() || SecurityGuard.isStartPage(urlOrQuery)) {
            "https://duckduckgo.com"
        } else {
            UrlFormatter.formatUrlOrSearch(urlOrQuery, SearchEngine.DUCKDUCKGO)
        }
        val targetUrl = if (_httpsOnlyMode.value) SecurityGuard.upgradeToHttps(raw) else raw
        val resolvedTitle = title.ifBlank { UrlFormatter.displayHost(targetUrl) }
        val launched = SandboxLauncher.launchSecret(
            context = activityContext ?: getApplication(),
            url = targetUrl,
            title = resolvedTitle,
            forceSoftwareRendering = _softwareRendering.value
        )
        if (!launched) {
            _toastMessages.tryEmit("Couldn't open Secret Window")
        }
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

    fun exportSandboxedAppsBackup(apps: List<SandboxedAppEntity>): String {
        return AppBackupManager.exportToJson(apps)
    }

    fun importSandboxedAppsBackup(jsonText: String) {
        viewModelScope.launch {
            val parsed = AppBackupManager.importFromJson(jsonText)
            parsed.onFailure {
                _toastMessages.tryEmit("Invalid backup file")
                return@launch
            }
            val items = parsed.getOrDefault(emptyList())
            if (items.isEmpty()) {
                _toastMessages.tryEmit("No isolated apps found in backup")
                return@launch
            }
            items.forEach { item ->
                repository.saveSandboxedApp(
                    name = item.name,
                    url = item.url,
                    iconEmoji = item.emoji,
                    iconColorHex = item.colorHex,
                    adBlock = item.adBlock,
                    desktopModeDefault = item.desktopModeDefault,
                    originLockEnabled = item.originLockEnabled,
                    allowCamera = item.allowCamera,
                    allowMicrophone = item.allowMicrophone,
                    allowLocation = item.allowLocation,
                    allowFileUploads = item.allowFileUploads,
                    allowJs = item.allowJs,
                    allowPopups = item.allowPopups,
                    allowThirdPartyCookies = item.allowThirdPartyCookies,
                    loadImages = item.loadImages,
                    autoPlayMedia = item.autoPlayMedia,
                    textZoomPercent = item.textZoomPercent,
                    securityLevel = item.securityLevel,
                    themeModeOverride = item.themeModeOverride,
                    blockScreenshots = item.blockScreenshots,
                    immersiveFullscreen = item.immersiveFullscreen,
                    biometricLockEnabled = item.biometricLockEnabled,
                    autoWipeOnClose = item.autoWipeOnClose,
                    customUserAgent = item.customUserAgent,
                    userScript = item.userScript,
                    userCss = item.userCss,
                    userScriptEnabled = item.userScriptEnabled,
                    dnsOverride = item.dnsOverride,
                    vpnPolicy = item.vpnPolicy
                )
            }
            val updated = sandboxedApps.first()
            SandboxLauncher.syncDynamicShortcuts(getApplication(), updated, _softwareRendering.value)
            _toastMessages.tryEmit("Restored ${items.size} isolated app(s)")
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

    fun setDefaultSecurityLevel(level: SecurityLevel) {
        _defaultSecurityLevel.value = level
        viewModelScope.launch { repository.setSetting("default_security_level", level.id) }
    }

    fun setThemeMode(mode: ThemeMode) {
        val normalized = if (mode == ThemeMode.AMOLED_DARK) ThemeMode.DARK else mode
        val amoled = if (mode == ThemeMode.AMOLED_DARK) true else _themeConfig.value.amoledBlack
        _themeMode.value = normalized
        _themeConfig.value = _themeConfig.value.copy(themeMode = normalized, amoledBlack = amoled)
        viewModelScope.launch {
            repository.setSetting("theme_mode", normalized.name)
            repository.setSetting("theme_amoled_black", amoled.toString())
        }
    }

    fun setAccentPalette(palette: AccentPalette) {
        val curated = palette.toCurated()
        _accentPalette.value = palette
        _themeConfig.value = _themeConfig.value.copy(
            primaryHex = curated.primaryHex,
            secondaryHex = curated.secondaryHex
        )
        viewModelScope.launch {
            repository.setSetting("accent_palette", palette.name)
            repository.setSetting("theme_primary_hex", curated.primaryHex)
            repository.setSetting("theme_secondary_hex", curated.secondaryHex)
        }
    }

    fun setCuratedPalette(palette: CuratedPalette) {
        _themeConfig.value = _themeConfig.value.copy(
            primaryHex = palette.primaryHex,
            secondaryHex = palette.secondaryHex
        )
        viewModelScope.launch {
            repository.setSetting("theme_primary_hex", palette.primaryHex)
            repository.setSetting("theme_secondary_hex", palette.secondaryHex)
        }
    }

    fun setSurfaceStyle(style: ThemeSurfaceStyle) {
        _themeConfig.value = _themeConfig.value.copy(surfaceStyle = style)
        viewModelScope.launch { repository.setSetting("theme_surface_style", style.name) }
    }

    fun setPrimaryHex(hex: String) {
        val normalized = normalizeHex(hex, SagaSagePrimaryHex)
        _themeConfig.value = _themeConfig.value.copy(primaryHex = normalized)
        viewModelScope.launch { repository.setSetting("theme_primary_hex", normalized) }
    }

    fun setSecondaryHex(hex: String) {
        val normalized = normalizeHex(hex, SagaSageSecondaryHex)
        _themeConfig.value = _themeConfig.value.copy(secondaryHex = normalized)
        viewModelScope.launch { repository.setSetting("theme_secondary_hex", normalized) }
    }

    fun setTintBackground(enabled: Boolean) {
        _themeConfig.value = _themeConfig.value.copy(tintBackground = enabled)
        viewModelScope.launch { repository.setSetting("theme_tint_bg", enabled.toString()) }
    }

    fun setAmoledBlack(enabled: Boolean) {
        _themeConfig.value = _themeConfig.value.copy(amoledBlack = enabled)
        viewModelScope.launch { repository.setSetting("theme_amoled_black", enabled.toString()) }
    }

    fun resetThemeStudio() {
        val defaults = ThemeConfig()
        _themeMode.value = defaults.themeMode
        _accentPalette.value = AccentPalette.SAGE
        _themeConfig.value = defaults
        viewModelScope.launch {
            repository.setSetting("theme_mode", defaults.themeMode.name)
            repository.setSetting("theme_surface_style", defaults.surfaceStyle.name)
            repository.setSetting("theme_primary_hex", defaults.primaryHex)
            repository.setSetting("theme_secondary_hex", defaults.secondaryHex)
            repository.setSetting("theme_tint_bg", defaults.tintBackground.toString())
            repository.setSetting("theme_amoled_black", defaults.amoledBlack.toString())
            repository.setSetting("accent_palette", AccentPalette.SAGE.name)
        }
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

    fun setAutoRouteIsolatedLinks(enabled: Boolean) {
        _autoRouteIsolatedLinks.value = enabled
        viewModelScope.launch { repository.setSetting("auto_route_isolated_links", enabled.toString()) }
    }

    fun setDnsEnabled(enabled: Boolean) {
        _dnsEnabled.value = enabled
        if (!enabled) _dohProbeResult.value = null
        viewModelScope.launch { repository.setSetting("dns_enabled", enabled.toString()) }
    }

    fun setVpnEnabled(enabled: Boolean) {
        _vpnEnabled.value = enabled
        if (enabled) {
            networkPrivacyManager.startMonitoring()
            networkPrivacyManager.refreshVpnStatus()
        } else {
            networkPrivacyManager.stopMonitoring()
        }
        viewModelScope.launch { repository.setSetting("vpn_enabled", enabled.toString()) }
    }

    fun setDohResolver(resolver: DohResolver) {
        _selectedDohResolverId.value = resolver.id
        _dohProbeResult.value = null
        viewModelScope.launch { repository.setSetting("doh_resolver_id", resolver.id) }
    }

    fun runDohProbe() {
        if (!_dnsEnabled.value) {
            _toastMessages.tryEmit("Encrypted DNS (DoH) is disabled in Settings")
            return
        }
        val resolver = NetworkPrivacyManager.getResolverById(_selectedDohResolverId.value)
        viewModelScope.launch {
            _isProbingDoh.value = true
            _dohProbeResult.value = networkPrivacyManager.testDohResolver(resolver)
            _isProbingDoh.value = false
        }
    }
}
