package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.core.SecurityGuard
import com.example.core.UrlFormatter
import com.example.ui.AppScreen
import com.example.ui.BrowserViewModel
import com.example.ui.components.BottomAddressBar
import com.example.ui.components.BrowserWebViewHost
import com.example.ui.components.InstallSandboxDialog
import com.example.ui.components.MenuBottomSheet
import com.example.ui.components.WebViewPool

@Composable
fun BrowserMainScreen(viewModel: BrowserViewModel) {
    val currentScreen by viewModel.currentScreen.collectAsState()
    val tabs by viewModel.tabs.collectAsState()
    val activeTabId by viewModel.activeTabId.collectAsState()

    val adBlockEnabled by viewModel.adBlockEnabled.collectAsState()
    val httpsOnlyMode by viewModel.httpsOnlyMode.collectAsState()
    val blockedCount by viewModel.blockedCount.collectAsState()
    val isVpnActive by viewModel.isVpnActive.collectAsState()
    val knownVpnApps by viewModel.knownVpnApps.collectAsState()
    val selectedDohResolverId by viewModel.selectedDohResolverId.collectAsState()
    val dohProbeResult by viewModel.dohProbeResult.collectAsState()
    val isProbingDoh by viewModel.isProbingDoh.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val accentPalette by viewModel.accentPalette.collectAsState()
    val forceDarkWeb by viewModel.forceDarkWeb.collectAsState()
    val desktopModeEnabled by viewModel.desktopModeEnabled.collectAsState()
    val softwareRendering by viewModel.softwareRendering.collectAsState()
    val defaultSearchEngine by viewModel.defaultSearchEngine.collectAsState()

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
    var showInstallDialog by remember { mutableStateOf(false) }
    var pendingSchemeUrl by remember { mutableStateOf<String?>(null) }
    var pendingSslWarningUrl by remember { mutableStateOf<String?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cb = pendingFileCallback
        pendingFileCallback = null
        cb?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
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
                onBackToBrowser = { viewModel.setScreen(AppScreen.BROWSER) }
            )
        }

        AppScreen.SANDBOXED_APPS -> {
            SandboxedAppsScreen(
                sandboxedApps = sandboxedApps,
                onFetchMetadata = { url, title -> viewModel.fetchPwaMetadata(url, title) },
                onLaunchApp = { app -> viewModel.launchSandboxedApp(app) },
                onInstallOrUpdate = { name, url, emoji, colorHex, iconPath, adBlock, desktop, originLock, cam, mic, loc, pin ->
                    viewModel.installOrUpdateSandboxedApp(
                        name, url, emoji, colorHex, iconPath, adBlock, desktop, originLock,
                        cam, mic, loc, pin, sandboxedApps
                    )
                },
                onPinApp = { app -> viewModel.pinSandboxedApp(app) },
                onPromoteSlot = { app -> viewModel.promoteToDedicatedSlot(app) },
                onWipeApp = { app -> viewModel.requestWipeSandboxedApp(app) },
                onWipeAllOverflow = { viewModel.wipeAllOverflowApps(sandboxedApps) },
                onDeleteApp = { app -> viewModel.removeSandboxedApp(app) },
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
                blockedCount = blockedCount,
                isVpnActive = isVpnActive,
                knownVpnApps = knownVpnApps,
                selectedDohResolverId = selectedDohResolverId,
                dohProbeResult = dohProbeResult,
                isProbingDoh = isProbingDoh,
                themeMode = themeMode,
                accentPalette = accentPalette,
                forceDarkWeb = forceDarkWeb,
                desktopModeEnabled = desktopModeEnabled,
                softwareRendering = softwareRendering,
                defaultSearchEngine = defaultSearchEngine,
                onToggleAdBlock = { viewModel.setAdBlock(it) },
                onToggleHttpsOnly = { viewModel.setHttpsOnlyMode(it) },
                onSelectDohResolver = { viewModel.setDohResolver(it) },
                onRunDohProbe = { viewModel.runDohProbe() },
                onLaunchVpnApp = { pkg -> viewModel.networkPrivacyManager.launchVpnApp(pkg) },
                onOpenVpnSettings = { viewModel.networkPrivacyManager.openSystemVpnSettings() },
                onOpenPrivateDnsSettings = { viewModel.networkPrivacyManager.openPrivateDnsSettings() },
                onSelectThemeMode = { viewModel.setThemeMode(it) },
                onSelectAccentPalette = { viewModel.setAccentPalette(it) },
                onToggleForceDarkWeb = { viewModel.setForceDarkWeb(it) },
                onToggleDesktopMode = { viewModel.setDesktopMode(it) },
                onToggleSoftwareRendering = { viewModel.setSoftwareRendering(it) },
                onSelectSearchEngine = { viewModel.setSearchEngine(it) },
                onClearAllData = { viewModel.clearAllBrowsingData() },
                onBack = { viewModel.setScreen(AppScreen.BROWSER) }
            )
        }

        AppScreen.BROWSER -> {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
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
                        onUrlSubmit = { query -> viewModel.navigateActiveTab(query) },
                        onBack = { webViewPool.get(activeTab.id)?.goBack() },
                        onHome = { viewModel.openStartPageInActiveTab() },
                        onOpenAppsManager = { viewModel.setScreen(AppScreen.SANDBOXED_APPS) },
                        onOpenTabs = { viewModel.setScreen(AppScreen.TABS) },
                        onOpenMenu = { showMenu = true }
                    )
                }
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(bottom = padding.calculateBottomPadding())
                ) {
                    if (activeTab.isStartPage) {
                        StartPageScreen(
                            isIncognito = activeTab.isIncognito,
                            defaultSearchEngine = defaultSearchEngine,
                            adBlockEnabled = adBlockEnabled,
                            blockedCount = blockedCount,
                            httpsOnlyMode = httpsOnlyMode,
                            isVpnActive = isVpnActive,
                            sandboxedApps = sandboxedApps,
                            bookmarks = bookmarks,
                            onSubmitQuery = { query -> viewModel.navigateActiveTab(query) },
                            onLaunchApp = { app -> viewModel.launchSandboxedApp(app) },
                            onOpenAppsManager = { viewModel.setScreen(AppScreen.SANDBOXED_APPS) },
                            onOpenInstallApp = { showInstallDialog = true },
                            onOpenBookmarks = { viewModel.setScreen(AppScreen.BOOKMARKS_HISTORY) },
                            onOpenSettings = { viewModel.setScreen(AppScreen.SETTINGS) }
                        )
                    } else {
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
                            }
                        )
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
            onOpenSandboxedApps = { viewModel.setScreen(AppScreen.SANDBOXED_APPS) },
            onOpenBookmarksHistory = { viewModel.setScreen(AppScreen.BOOKMARKS_HISTORY) },
            onOpenSettings = { viewModel.setScreen(AppScreen.SETTINGS) },
            onInstallSandboxApp = { showInstallDialog = true },
            onToggleDesktopMode = { viewModel.setDesktopMode(!desktopModeEnabled) },
            onToggleHttpsOnly = { viewModel.setHttpsOnlyMode(!httpsOnlyMode) },
            onToggleAdBlock = { viewModel.setAdBlock(!adBlockEnabled) }
        )
    }

    if (showInstallDialog) {
        InstallSandboxDialog(
            initialUrl = if (activeTab.isStartPage) "https://" else activeTab.url,
            initialTitle = if (activeTab.isStartPage) "" else activeTab.title,
            onFetchMetadata = { url, title -> viewModel.fetchPwaMetadata(url, title) },
            onDismiss = { showInstallDialog = false },
            onConfirm = { name, url, emoji, colorHex, iconPath, adBlock, desktop, originLock, cam, mic, loc, pin ->
                showInstallDialog = false
                viewModel.installOrUpdateSandboxedApp(
                    name, url, emoji, colorHex, iconPath, adBlock, desktop, originLock,
                    cam, mic, loc, pin, sandboxedApps
                )
            }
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
