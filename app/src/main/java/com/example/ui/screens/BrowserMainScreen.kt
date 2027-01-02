package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.ReaderArticle
import com.example.core.ReaderModeExtractor
import com.example.core.SecurityGuard
import com.example.core.ShareUtils
import com.example.core.UrlFormatter
import com.example.ui.AppScreen
import com.example.ui.BrowserViewModel
import com.example.ui.components.BottomAddressBar
import com.example.ui.components.BrowserWebViewHost
import com.example.ui.components.DocumentViewerDialog
import com.example.ui.components.FindInPageBar
import com.example.ui.components.InstallSandboxDialog
import com.example.ui.components.MenuBottomSheet
import com.example.ui.components.ReaderModeDialog
import com.example.ui.components.ThemeStudioSheet
import com.example.ui.components.WebViewPool

@Composable
fun BrowserMainScreen(viewModel: BrowserViewModel) {
    val currentScreen by viewModel.currentScreen.collectAsState()
    val tabs by viewModel.tabs.collectAsState()
    val activeTabId by viewModel.activeTabId.collectAsState()

    val adBlockEnabled by viewModel.adBlockEnabled.collectAsState()
    val httpsOnlyMode by viewModel.httpsOnlyMode.collectAsState()
    val defaultSecurityLevel by viewModel.defaultSecurityLevel.collectAsState()
    val blockedCount by viewModel.blockedCount.collectAsState()
    val isVpnActive by viewModel.isVpnActive.collectAsState()
    val vpnEnabled by viewModel.vpnEnabled.collectAsState()
    val knownVpnApps by viewModel.knownVpnApps.collectAsState()
    val dnsEnabled by viewModel.dnsEnabled.collectAsState()
    val selectedDohResolverId by viewModel.selectedDohResolverId.collectAsState()
    val dohProbeResult by viewModel.dohProbeResult.collectAsState()
    val isProbingDoh by viewModel.isProbingDoh.collectAsState()
    val themeConfig by viewModel.themeConfig.collectAsState()
    val forceDarkWeb by viewModel.forceDarkWeb.collectAsState()
    val desktopModeEnabled by viewModel.desktopModeEnabled.collectAsState()
    val softwareRendering by viewModel.softwareRendering.collectAsState()
    val defaultSearchEngine by viewModel.defaultSearchEngine.collectAsState()
    val autoRouteIsolatedLinks by viewModel.autoRouteIsolatedLinks.collectAsState()

    val bookmarks by viewModel.bookmarks.collectAsState(initial = emptyList())
    val history by viewModel.history.collectAsState(initial = emptyList())
    val sandboxedApps by viewModel.sandboxedApps.collectAsState(initial = emptyList())

    val activeTab = tabs.find { it.id == activeTabId } ?: tabs.firstOrNull() ?: return
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val webViewPool = remember { WebViewPool() }
    DisposableEffect(Unit) {
        onDispose { webViewPool.destroyAll() }
    }

    var showMenu by remember { mutableStateOf(false) }
    var showThemeStudio by remember { mutableStateOf(false) }
    var showInstallDialog by remember { mutableStateOf(false) }
    var showDocViewer by remember { mutableStateOf(false) }
    var readerArticle by remember { mutableStateOf<ReaderArticle?>(null) }
    var showFindBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var findActiveIndex by remember { mutableIntStateOf(0) }
    var findTotalMatches by remember { mutableIntStateOf(0) }
    var isDockAutoHidden by remember { mutableStateOf(false) }
    var isDockManuallyHidden by remember { mutableStateOf(false) }
    val pageTintColors = remember { mutableStateMapOf<String, Color?>() }
    var installDraftUrl by remember { mutableStateOf<String?>(null) }
    var installDraftTitle by remember { mutableStateOf<String?>(null) }
    var pendingSchemeUrl by remember { mutableStateOf<String?>(null) }
    var pendingSslWarningUrl by remember { mutableStateOf<String?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    LaunchedEffect(activeTab.id) {
        isDockAutoHidden = false
        isDockManuallyHidden = false
    }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cb = pendingFileCallback
        pendingFileCallback = null
        cb?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = viewModel.exportSandboxedAppsBackup(sandboxedApps)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                Toast.makeText(context, "Backup exported", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Could not export backup", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: ""
            }.onSuccess { text ->
                if (text.isNotBlank()) {
                    viewModel.importSandboxedAppsBackup(text)
                }
            }.onFailure {
                Toast.makeText(context, "Could not read backup file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.trimMemoryEvents.collect { level ->
            webViewPool.trimMemory(activeTabId = activeTabId, level = level)
        }
    }

    val matchingBookmark = remember(activeTab.url, bookmarks) {
        bookmarks.firstOrNull { it.url == activeTab.url }
    }

    BackHandler(enabled = currentScreen != AppScreen.BROWSER || (!activeTab.isStartPage && webViewPool.get(activeTab.id)?.canGoBack() == true)) {
        if (currentScreen != AppScreen.BROWSER) {
            viewModel.setScreen(AppScreen.BROWSER)
        } else {
            webViewPool.get(activeTab.id)?.goBack()
        }
    }

    when (currentScreen) {
        AppScreen.TABS -> {
            TabManagerScreen(
                tabs = tabs,
                activeTabId = activeTabId,
                onSelectTab = { viewModel.setActiveTab(it) },
                onCloseTab = { viewModel.closeTab(it) },
                onNewTab = { viewModel.openNewTab() },
                onNewIncognitoTab = { viewModel.openNewTab(isIncognito = true) },
                onLaunchSecret = { viewModel.launchSecretSession("https://duckduckgo.com", "Secret Session", context) },
                onBackToBrowser = { viewModel.setScreen(AppScreen.BROWSER) }
            )
        }

        AppScreen.SANDBOXED_APPS -> {
            SandboxedAppsScreen(
                sandboxedApps = sandboxedApps,
                defaultSecurityLevel = defaultSecurityLevel,
                onFetchMetadata = { url, title -> viewModel.fetchPwaMetadata(url, title) },
                onLaunchApp = { app -> viewModel.launchSandboxedApp(app, context) },
                onLaunchSecret = { app -> viewModel.launchSecretSession(app.url, "${app.name} (Secret)", context) },
                onInstallOrUpdate = { req ->
                    viewModel.installOrUpdateSandboxedApp(req, sandboxedApps, context)
                },
                onPinApp = { app -> viewModel.pinSandboxedApp(app) },
                onPromoteSlot = { app -> viewModel.promoteToDedicatedSlot(app) },
                onWipeApp = { app -> viewModel.requestWipeSandboxedApp(app) },
                onWipeAllOverflow = { viewModel.wipeAllOverflowApps(sandboxedApps) },
                onDeleteApp = { app -> viewModel.removeSandboxedApp(app) },
                onExportBackup = { exportBackupLauncher.launch("weblite-apps-backup.json") },
                onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                onBack = { viewModel.setScreen(AppScreen.BROWSER) }
            )
        }

        AppScreen.BOOKMARKS_HISTORY -> {
            BookmarksHistoryScreen(
                bookmarks = bookmarks,
                history = history,
                onOpenUrl = { url ->
                    viewModel.navigateActiveTab(url)
                    viewModel.setScreen(AppScreen.BROWSER)
                },
                onDeleteBookmark = { viewModel.removeBookmark(it) },
                onDeleteHistoryItem = { viewModel.removeHistory(it) },
                onClearHistory = { viewModel.clearHistory() },
                onBack = { viewModel.setScreen(AppScreen.BROWSER) }
            )
        }

        AppScreen.SETTINGS -> {
            SettingsScreen(
                adBlockEnabled = adBlockEnabled,
                httpsOnlyMode = httpsOnlyMode,
                defaultSecurityLevel = defaultSecurityLevel,
                blockedCount = blockedCount,
                vpnEnabled = vpnEnabled,
                isVpnActive = isVpnActive && vpnEnabled,
                knownVpnApps = knownVpnApps,
                dnsEnabled = dnsEnabled,
                selectedDohResolverId = selectedDohResolverId,
                dohProbeResult = dohProbeResult,
                isProbingDoh = isProbingDoh,
                forceDarkWeb = forceDarkWeb,
                desktopModeEnabled = desktopModeEnabled,
                softwareRendering = softwareRendering,
                defaultSearchEngine = defaultSearchEngine,
                autoRouteIsolatedLinks = autoRouteIsolatedLinks,
                onToggleAdBlock = { viewModel.setAdBlock(it) },
                onToggleHttpsOnly = { viewModel.setHttpsOnlyMode(it) },
                onSelectDefaultSecurityLevel = { viewModel.setDefaultSecurityLevel(it) },
                onToggleVpnEnabled = { viewModel.setVpnEnabled(it) },
                onToggleDnsEnabled = { viewModel.setDnsEnabled(it) },
                onSelectDohResolver = { viewModel.setDohResolver(it) },
                onRunDohProbe = { viewModel.runDohProbe() },
                onLaunchVpnApp = { pkg -> viewModel.networkPrivacyManager.launchVpnApp(pkg) },
                onOpenVpnSettings = { viewModel.networkPrivacyManager.openSystemVpnSettings() },
                onOpenPrivateDnsSettings = { viewModel.networkPrivacyManager.openPrivateDnsSettings() },
                onToggleForceDarkWeb = { viewModel.setForceDarkWeb(it) },
                onToggleDesktopMode = { viewModel.setDesktopMode(it) },
                onToggleSoftwareRendering = { viewModel.setSoftwareRendering(it) },
                onSelectSearchEngine = { viewModel.setSearchEngine(it) },
                onToggleAutoRouteIsolatedLinks = { viewModel.setAutoRouteIsolatedLinks(it) },
                onExportAppsBackup = { exportBackupLauncher.launch("weblite-apps-backup.json") },
                onImportAppsBackup = { importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                onClearAllData = { viewModel.clearAllBrowsingData() },
                onBack = { viewModel.setScreen(AppScreen.BROWSER) }
            )
        }

        AppScreen.BROWSER -> {
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) }
            ) { _ ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    if (activeTab.isStartPage) {
                        StartPageScreen(
                            isIncognito = activeTab.isIncognito,
                            tabCount = tabs.size,
                            defaultSearchEngine = defaultSearchEngine,
                            adBlockEnabled = adBlockEnabled,
                            blockedCount = blockedCount,
                            httpsOnlyMode = httpsOnlyMode,
                            isVpnActive = isVpnActive && vpnEnabled,
                            sandboxedApps = sandboxedApps,
                            bookmarks = bookmarks,
                            onSubmitQuery = { query ->
                                isDockAutoHidden = false
                                isDockManuallyHidden = false
                                viewModel.navigateActiveTab(query)
                            },
                            onIsolateQuery = { raw ->
                                val normalized = UrlFormatter.normalizeAppUrl(raw)
                                installDraftUrl = normalized
                                installDraftTitle = UrlFormatter.displayHost(normalized)
                                showInstallDialog = true
                            },
                            onLaunchApp = { app -> viewModel.launchSandboxedApp(app, context) },
                            onNewIncognitoTab = { query ->
                                isDockAutoHidden = false
                                isDockManuallyHidden = false
                                viewModel.openNewTab(url = query, isIncognito = true)
                            },
                            onLaunchSecret = { urlOrQuery, title -> viewModel.launchSecretSession(urlOrQuery, title, context) },
                            onOpenTabs = { viewModel.setScreen(AppScreen.TABS) },
                            onOpenAppsManager = { viewModel.setScreen(AppScreen.SANDBOXED_APPS) },
                            onOpenInstallApp = { showInstallDialog = true },
                            onOpenBookmarks = { viewModel.setScreen(AppScreen.BOOKMARKS_HISTORY) },
                            onOpenDocumentViewer = { showDocViewer = true },
                            onOpenThemeStudio = { showThemeStudio = true },
                            onOpenSettings = { viewModel.setScreen(AppScreen.SETTINGS) }
                        )
                    } else {
                        val dockVisible = showFindBar || (!isDockAutoHidden && !isDockManuallyHidden)

                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) {
                                BrowserWebViewHost(
                                    tabs = tabs.filterNot { it.isStartPage },
                                    activeTab = activeTab,
                                    pool = webViewPool,
                                    adBlockEnabled = adBlockEnabled,
                                    httpsOnlyMode = httpsOnlyMode,
                                    desktopModeEnabled = desktopModeEnabled,
                                    forceDarkWeb = forceDarkWeb,
                                    softwareRendering = softwareRendering,
                                    onPageStarted = { tabId, url, title, canBack, canForward ->
                                        isDockAutoHidden = false
                                        viewModel.updateTabPageStarted(tabId, url, title, canBack, canForward)
                                    },
                                    onPageFinished = { tabId, url, title, canBack, canForward ->
                                        viewModel.updateTabPageFinished(tabId, url, title, canBack, canForward)
                                    },
                                    onProgressChanged = { tabId, progress, canBack, canForward ->
                                        viewModel.updateTabProgress(tabId, progress, canBack, canForward)
                                    },
                                    onBlockedCountChanged = { viewModel.refreshBlockedCount() },
                                    onExternalSchemeRequest = { schemeUrl -> pendingSchemeUrl = schemeUrl },
                                    onSslErrorDetected = { failingUrl -> pendingSslWarningUrl = failingUrl },
                                    onFileChooserRequest = { callback, params ->
                                        pendingFileCallback?.onReceiveValue(null)
                                        pendingFileCallback = callback
                                        try {
                                            val chooser = params?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                                addCategory(Intent.CATEGORY_OPENABLE)
                                                type = "*/*"
                                            }
                                            fileChooserLauncher.launch(chooser)
                                            true
                                        } catch (_: Exception) {
                                            pendingFileCallback = null
                                            false
                                        }
                                    },
                                    onScrollHideChange = { hide ->
                                        isDockAutoHidden = hide
                                    },
                                    onPageColorExtracted = { tabId, tintColor ->
                                        pageTintColors[tabId] = tintColor
                                    },
                                    onOpenInSecretSession = { url ->
                                        viewModel.launchSecretSession(url, "Secret Session", context)
                                    },
                                    onCloseTab = { tabId ->
                                        viewModel.closeTab(tabId)
                                    }
                                )

                                // Subtle translucent restore pill when dock is auto-hidden or manually dismissed
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = !dockVisible,
                                    enter = fadeIn() + slideInVertically { it / 2 },
                                    exit = fadeOut() + slideOutVertically { it / 2 },
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .navigationBarsPadding()
                                        .padding(end = 16.dp, bottom = 14.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            isDockAutoHidden = false
                                            isDockManuallyHidden = false
                                        },
                                        shape = CircleShape,
                                        color = (pageTintColors[activeTab.id] ?: MaterialTheme.colorScheme.surfaceContainerHigh).copy(alpha = 0.80f),
                                        shadowElevation = 3.dp,
                                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                        modifier = Modifier.testTag("dock_restore_pill")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowUp,
                                                contentDescription = "Show dock",
                                                tint = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Dock",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            this@Column.AnimatedVisibility(
                                visible = dockVisible,
                                enter = fadeIn() + slideInVertically { it },
                                exit = fadeOut() + slideOutVertically { it },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    if (showFindBar) {
                                        FindInPageBar(
                                            query = findQuery,
                                            activeMatchIndex = findActiveIndex,
                                            totalMatches = findTotalMatches,
                                            onQueryChange = { q ->
                                                findQuery = q
                                                val wv = webViewPool.get(activeTab.id)
                                                if (wv != null) {
                                                    if (q.isEmpty()) {
                                                        wv.clearMatches()
                                                        findActiveIndex = 0
                                                        findTotalMatches = 0
                                                    } else {
                                                        wv.setFindListener { active, count, _ ->
                                                            findActiveIndex = active
                                                            findTotalMatches = count
                                                        }
                                                        wv.findAllAsync(q)
                                                    }
                                                }
                                            },
                                            onPrev = { webViewPool.get(activeTab.id)?.findNext(false) },
                                            onNext = { webViewPool.get(activeTab.id)?.findNext(true) },
                                            onClose = {
                                                showFindBar = false
                                                findQuery = ""
                                                findActiveIndex = 0
                                                findTotalMatches = 0
                                                webViewPool.get(activeTab.id)?.clearMatches()
                                            }
                                        )
                                    }
                                    BottomAddressBar(
                                        tabId = activeTab.id,
                                        url = activeTab.url,
                                        canGoBack = activeTab.canGoBack,
                                        isIncognito = activeTab.isIncognito,
                                        vpnActive = isVpnActive,
                                        tabCount = tabs.size,
                                        sandboxAppCount = sandboxedApps.size,
                                        progress = activeTab.progress,
                                        searchPlaceholder = "Search ${defaultSearchEngine.displayName} or enter URL",
                                        pageTintColor = pageTintColors[activeTab.id],
                                        onUrlSubmit = { query ->
                                            isDockAutoHidden = false
                                            isDockManuallyHidden = false
                                            viewModel.navigateActiveTab(query)
                                        },
                                        onOpenSecretQuery = { query ->
                                            viewModel.launchSecretSession(query, if (query.isBlank()) "Secret Session" else query, context)
                                        },
                                        onIsolateQuery = { raw ->
                                            val normalized = UrlFormatter.normalizeAppUrl(raw)
                                            installDraftUrl = normalized
                                            installDraftTitle = UrlFormatter.displayHost(normalized)
                                            showInstallDialog = true
                                        },
                                        onSwipeTab = { delta -> viewModel.switchTabRelative(delta) },
                                        onBack = { webViewPool.get(activeTab.id)?.goBack() },
                                        onHome = { viewModel.openStartPageInActiveTab() },
                                        onOpenAppsManager = { viewModel.setScreen(AppScreen.SANDBOXED_APPS) },
                                        onOpenTabs = { viewModel.setScreen(AppScreen.TABS) },
                                        onOpenMenu = { showMenu = true },
                                        onHideDock = { isDockManuallyHidden = true }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMenu) {
        MenuBottomSheet(
            currentTitle = activeTab.title,
            isStartPage = activeTab.isStartPage,
            canGoForward = activeTab.canGoForward,
            isBookmarked = matchingBookmark != null,
            isDesktopMode = desktopModeEnabled,
            httpsOnlyMode = httpsOnlyMode,
            vpnActive = isVpnActive,
            adBlockActive = adBlockEnabled,
            blockedCount = blockedCount,
            sandboxAppCount = sandboxedApps.size,
            onDismiss = { showMenu = false },
            onForward = { webViewPool.get(activeTab.id)?.goForward() },
            onHome = { viewModel.openStartPageInActiveTab() },
            onReload = { webViewPool.get(activeTab.id)?.reload() },
            onToggleBookmark = {
                viewModel.toggleBookmark(activeTab.title, activeTab.url, matchingBookmark?.id)
            },
            onNewTab = { viewModel.openNewTab() },
            onNewIncognitoTab = { viewModel.openNewTab(isIncognito = true) },
            onLaunchSecret = {
                val targetUrl = if (activeTab.isStartPage) "https://duckduckgo.com" else activeTab.url
                val targetTitle = if (activeTab.isStartPage) "Secret Session" else "${activeTab.title} (Secret)"
                viewModel.launchSecretSession(targetUrl, targetTitle, context)
            },
            onOpenSandboxedApps = { viewModel.setScreen(AppScreen.SANDBOXED_APPS) },
            onOpenBookmarksHistory = { viewModel.setScreen(AppScreen.BOOKMARKS_HISTORY) },
            onOpenThemeStudio = { showThemeStudio = true },
            onOpenSettings = { viewModel.setScreen(AppScreen.SETTINGS) },
            onInstallSandboxApp = { showInstallDialog = true },
            onFindInPage = { showFindBar = true },
            onOpenReaderMode = {
                val wv = webViewPool.get(activeTab.id)
                if (wv != null) {
                    wv.evaluateJavascript(ReaderModeExtractor.extractionJs) { raw ->
                        val parsed = ReaderModeExtractor.parseEvaluateResult(raw, activeTab.url)
                        if (parsed != null) readerArticle = parsed
                        else Toast.makeText(context, "Reader view unavailable for this page", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onSaveAsPdf = {
                ShareUtils.printWebViewAsPdf(context, webViewPool.get(activeTab.id), activeTab.title)
            },
            onSharePage = {
                ShareUtils.shareLink(context, activeTab.title, activeTab.url)
            },
            onOpenDocumentViewer = { showDocViewer = true },
            onToggleDesktopMode = { viewModel.setDesktopMode(!desktopModeEnabled) },
            onToggleHttpsOnly = { viewModel.setHttpsOnlyMode(!httpsOnlyMode) },
            onToggleAdBlock = { viewModel.setAdBlock(!adBlockEnabled) }
        )
    }

    if (showInstallDialog) {
        val defaultUrl = installDraftUrl ?: if (activeTab.isStartPage) "https://" else activeTab.url
        val defaultTitle = installDraftTitle ?: if (activeTab.isStartPage) "" else activeTab.title
        InstallSandboxDialog(
            initialUrl = defaultUrl,
            initialTitle = defaultTitle,
            defaultSecurityLevel = defaultSecurityLevel,
            onFetchMetadata = { url, title -> viewModel.fetchPwaMetadata(url, title) },
            onDismiss = {
                showInstallDialog = false
                installDraftUrl = null
                installDraftTitle = null
            },
            onConfirm = { req ->
                showInstallDialog = false
                installDraftUrl = null
                installDraftTitle = null
                viewModel.installOrUpdateSandboxedApp(req, sandboxedApps, context)
            }
        )
    }

    if (showDocViewer) {
        DocumentViewerDialog(onDismiss = { showDocViewer = false })
    }

    readerArticle?.let { article ->
        ReaderModeDialog(
            article = article,
            onSaveAsPdf = {
                ShareUtils.printWebViewAsPdf(context, webViewPool.get(activeTab.id), article.title)
            },
            onShare = {
                ShareUtils.shareLink(context, article.title, article.sourceUrl)
            },
            onDismiss = { readerArticle = null }
        )
    }

    if (showThemeStudio) {
        ThemeStudioSheet(
            themeConfig = themeConfig,
            onSelectMode = { viewModel.setThemeMode(it) },
            onSelectSurfaceStyle = { viewModel.setSurfaceStyle(it) },
            onSelectPalette = { viewModel.setCuratedPalette(it) },
            onSelectPrimaryHex = { viewModel.setPrimaryHex(it) },
            onSelectSecondaryHex = { viewModel.setSecondaryHex(it) },
            onToggleTintBackground = { viewModel.setTintBackground(it) },
            onToggleAmoledBlack = { viewModel.setAmoledBlack(it) },
            onReset = { viewModel.resetThemeStudio() },
            onDismiss = { showThemeStudio = false }
        )
    }

    pendingSslWarningUrl?.let { failingUrl ->
        AlertDialog(
            onDismissRequest = { pendingSslWarningUrl = null },
            icon = { Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Untrusted Certificate Blocked") },
            text = {
                Text(
                    "WebLite blocked an insecure TLS connection to ${UrlFormatter.displayHost(failingUrl)}. Continuing is disabled to keep your session safe."
                )
            },
            confirmButton = {
                Button(onClick = { pendingSslWarningUrl = null }) { Text("Close") }
            }
        )
    }

    pendingSchemeUrl?.let { schemeUrl ->
        AlertDialog(
            onDismissRequest = { pendingSchemeUrl = null },
            title = { Text("Open External App?") },
            text = { Text("This site wants to open:\n\n$schemeUrl") },
            confirmButton = {
                Button(onClick = {
                    pendingSchemeUrl = null
                    val safeIntent = SecurityGuard.sanitizeExternalIntent(schemeUrl, context.packageName)
                    if (safeIntent == null) {
                        Toast.makeText(context, "Blocked unsafe external link", Toast.LENGTH_SHORT).show()
                    } else {
                        try {
                            context.startActivity(safeIntent)
                        } catch (_: Exception) {
                            Toast.makeText(context, "No app available to open this link", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) {
                    Text("Open")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingSchemeUrl = null }) { Text("Cancel") }
            }
        )
    }
}
