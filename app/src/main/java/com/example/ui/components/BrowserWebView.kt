package com.example.ui.components

import android.annotation.SuppressLint
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Parcel
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.example.SandboxedWebActivity
import com.example.core.AdBlocker
import com.example.core.AndroidWebKitIncognitoAdapter
import com.example.core.IncognitoBindResult
import com.example.core.IncognitoIsolationManager
import com.example.core.IncognitoProfileAdapter
import com.example.core.SecurityGuard
import com.example.core.WebViewRuntimeGuard
import com.example.ui.TabItem
import java.io.ByteArrayInputStream

/**
 * Bounded LRU multi-tab WebView pool that retains live WebView instances up to [maxSize] (default 5).
 * When exceeding max size, least-recently-used tabs are detached and destroyed cleanly, and background
 * tabs pause timers/JS execution to conserve battery.
 */
class WebViewPool(
    private val maxPoolSize: Int = 5,
    private val maxSavedStates: Int = 10,
    private val maxBundleBytes: Int = 512 * 1024,
    private val incognitoAdapter: IncognitoProfileAdapter = AndroidWebKitIncognitoAdapter
) {
    private val views = LinkedHashMap<String, WebView>(16, 0.75f, true)
    private val savedStates = LinkedHashMap<String, Bundle>(16, 0.75f, true)
    private val savedScrollPositions = HashMap<String, Pair<Int, Int>>()
    private val incognitoProfiles = HashMap<String, String>()
    private val lastCommandVersions = HashMap<String, Int>()

    fun get(tabId: String): WebView? = views[tabId]

    fun getPoolSize(): Int = views.size

    fun getSavedStateCount(): Int = savedStates.size

    fun hasSavedState(tabId: String): Boolean = savedStates.containsKey(tabId)

    fun getOrCreate(tabId: String, creator: () -> WebView): WebView {
        val existing = views[tabId]
        if (existing != null) {
            views.remove(tabId)
            views[tabId] = existing
            (existing.parent as? ViewGroup)?.removeView(existing)
            runCatching { existing.onResume() }
            return existing
        }

        // Evict LRU tab if pool is full, saving navigation state for normal tabs only
        if (views.size >= maxPoolSize) {
            val oldestEntry = views.entries.iterator().takeIf { it.hasNext() }?.next()
            if (oldestEntry != null) {
                evictTabInternal(oldestEntry.key, oldestEntry.value, saveState = true)
            }
        }

        val created = creator()
        views[tabId] = created
        return created
    }

    /**
     * Releases inactive WebViews under Android memory pressure while preserving the active tab.
     * Saves navigation history and scroll position for non-incognito evicted tabs within bounds.
     */
    fun trimMemory(activeTabId: String?, level: Int) {
        @Suppress("DEPRECATION")
        val keepInactiveCount = when (level) {
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
            ComponentCallbacks2.TRIM_MEMORY_MODERATE,
            ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> 0
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE,
            ComponentCallbacks2.TRIM_MEMORY_BACKGROUND,
            ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> 1
            else -> return
        }

        trimInactiveViews(activeTabId, keepInactiveCount)

        @Suppress("DEPRECATION")
        if (level == ComponentCallbacks2.TRIM_MEMORY_COMPLETE) {
            while (savedStates.size > 3) {
                val oldestKey = savedStates.entries.iterator().takeIf { it.hasNext() }?.next()?.key ?: break
                savedStates.remove(oldestKey)
                savedScrollPositions.remove(oldestKey)
            }
        }
    }

    internal fun trimInactiveViews(activeTabId: String?, keepInactiveCount: Int) {
        val inactiveKeys = views.keys.filter { it != activeTabId }
        val toEvictCount = (inactiveKeys.size - keepInactiveCount.coerceAtLeast(0)).coerceAtLeast(0)
        // views is access-ordered LinkedHashMap, so earliest keys are least recently used
        for (i in 0 until toEvictCount) {
            val key = inactiveKeys[i]
            val view = views[key] ?: continue
            evictTabInternal(key, view, saveState = true)
        }
    }

    fun restoreStateIfAvailable(tabId: String, webView: WebView): Boolean {
        if (incognitoProfiles.containsKey(tabId)) {
            savedStates.remove(tabId)
            savedScrollPositions.remove(tabId)
            return false
        }
        val bundle = savedStates.remove(tabId) ?: return false
        return runCatching {
            webView.restoreState(bundle) != null
        }.getOrDefault(false)
    }

    fun consumeSavedScroll(tabId: String): Pair<Int, Int>? = savedScrollPositions.remove(tabId)

    internal fun saveWebViewState(tabId: String, webView: WebView): Boolean {
        // Never retain saved state bundles across incognito profile destruction/recreation
        if (incognitoProfiles.containsKey(tabId)) {
            savedStates.remove(tabId)
            savedScrollPositions.remove(tabId)
            return false
        }
        return runCatching {
            val bundle = Bundle()
            val saved = webView.saveState(bundle)
            if (saved == null || bundle.isEmpty) return@runCatching false
            val byteSize = estimateBundleBytes(bundle)
            if (byteSize <= 0 || byteSize > maxBundleBytes) return@runCatching false
            savedStates[tabId] = bundle
            savedScrollPositions[tabId] = webView.scrollX to webView.scrollY
            while (savedStates.size > maxSavedStates) {
                val oldestKey = savedStates.entries.iterator().takeIf { it.hasNext() }?.next()?.key ?: break
                savedStates.remove(oldestKey)
                savedScrollPositions.remove(oldestKey)
            }
            true
        }.getOrDefault(false)
    }

    private fun estimateBundleBytes(bundle: Bundle): Int {
        val parcel = Parcel.obtain()
        return try {
            parcel.writeBundle(bundle)
            parcel.dataSize()
        } catch (_: Exception) {
            -1
        } finally {
            parcel.recycle()
        }
    }

    private fun evictTabInternal(tabId: String, view: WebView, saveState: Boolean) {
        if (saveState) {
            saveWebViewState(tabId, view)
        } else {
            savedStates.remove(tabId)
            savedScrollPositions.remove(tabId)
        }
        views.remove(tabId)
        (view.parent as? ViewGroup)?.removeView(view)
        runCatching { view.stopLoading() }
        runCatching { view.destroy() }
        wipeAndDeleteIncognitoProfile(tabId)
        lastCommandVersions.remove(tabId)
    }

    fun setActiveTab(activeTabId: String) {
        views.forEach { (tabId, wv) ->
            if (tabId == activeTabId) {
                runCatching { wv.onResume() }
            } else {
                runCatching { wv.onPause() }
            }
        }
    }

    fun registerIncognitoProfile(tabId: String, profileName: String) {
        incognitoProfiles[tabId] = profileName
        // Ensure no stale saved state remains for an incognito tab
        savedStates.remove(tabId)
        savedScrollPositions.remove(tabId)
    }

    fun getIncognitoProfile(tabId: String): String? = incognitoProfiles[tabId]

    fun shouldExecuteLoadCommand(tabId: String, version: Int): Boolean {
        val last = lastCommandVersions[tabId] ?: -1
        return if (version > last) {
            lastCommandVersions[tabId] = version
            true
        } else false
    }

    fun evictCrashed(tabId: String, crashedView: WebView?) {
        val removed = views.remove(tabId)
        val target = crashedView ?: removed
        if (target != null) {
            (target.parent as? ViewGroup)?.removeView(target)
            runCatching { target.stopLoading() }
            runCatching { target.destroy() }
        }
        savedStates.remove(tabId)
        savedScrollPositions.remove(tabId)
        wipeAndDeleteIncognitoProfile(tabId)
        lastCommandVersions.remove(tabId)
    }

    fun pruneClosedTabs(openTabIds: Set<String>) {
        val iterator = views.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (!openTabIds.contains(entry.key)) {
                (entry.value.parent as? ViewGroup)?.removeView(entry.value)
                runCatching { entry.value.stopLoading() }
                runCatching { entry.value.destroy() }
                wipeAndDeleteIncognitoProfile(entry.key)
                savedStates.remove(entry.key)
                savedScrollPositions.remove(entry.key)
                lastCommandVersions.remove(entry.key)
                iterator.remove()
            }
        }
        savedStates.keys.filter { it !in openTabIds }.forEach {
            savedStates.remove(it)
            savedScrollPositions.remove(it)
        }
    }

    fun destroyAll() {
        views.forEach { (tabId, wv) ->
            (wv.parent as? ViewGroup)?.removeView(wv)
            runCatching { wv.stopLoading() }
            runCatching { wv.destroy() }
            wipeAndDeleteIncognitoProfile(tabId)
        }
        views.clear()
        savedStates.clear()
        savedScrollPositions.clear()
        incognitoProfiles.clear()
        lastCommandVersions.clear()
    }

    private fun wipeAndDeleteIncognitoProfile(tabId: String) {
        val profileName = incognitoProfiles.remove(tabId) ?: return
        IncognitoIsolationManager.wipeProfile(profileName, incognitoAdapter)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserWebViewHost(
    tabs: List<TabItem>,
    activeTab: TabItem,
    pool: WebViewPool,
    adBlockEnabled: Boolean,
    httpsOnlyMode: Boolean,
    desktopModeEnabled: Boolean,
    forceDarkWeb: Boolean,
    softwareRendering: Boolean,
    onPageStarted: (String, String, String, Boolean, Boolean) -> Unit,
    onPageFinished: (String, String, String, Boolean, Boolean) -> Unit,
    onProgressChanged: (String, Int, Boolean, Boolean) -> Unit,
    onBlockedCountChanged: () -> Unit,
    onExternalSchemeRequest: (String) -> Unit,
    onSslErrorDetected: (String) -> Unit,
    onFileChooserRequest: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams?) -> Boolean,
    onScrollHideChange: (Boolean) -> Unit = {},
    onPageColorExtracted: (String, Color?) -> Unit = { _, _ -> },
    onOpenInSecretSession: (String) -> Unit = {},
    onCloseTab: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val currentAdBlock by rememberUpdatedState(adBlockEnabled)
    val currentHttpsOnly by rememberUpdatedState(httpsOnlyMode)
    val currentDesktop by rememberUpdatedState(desktopModeEnabled)
    val currentForceDark by rememberUpdatedState(forceDarkWeb)
    val currentSoftware by rememberUpdatedState(softwareRendering)
    val currentOnStart by rememberUpdatedState(onPageStarted)
    val currentOnFinish by rememberUpdatedState(onPageFinished)
    val currentOnProgress by rememberUpdatedState(onProgressChanged)
    val currentOnBlocked by rememberUpdatedState(onBlockedCountChanged)
    val currentOnScheme by rememberUpdatedState(onExternalSchemeRequest)
    val currentOnSslError by rememberUpdatedState(onSslErrorDetected)
    val currentOnFileChooser by rememberUpdatedState(onFileChooserRequest)
    val currentOnScrollHide by rememberUpdatedState(onScrollHideChange)
    val currentOnPageColor by rememberUpdatedState(onPageColorExtracted)
    val currentOnOpenSecret by rememberUpdatedState(onOpenInSecretSession)
    val currentOnCloseTab by rememberUpdatedState(onCloseTab)

    val crashedTabs = remember { mutableStateMapOf<String, Boolean>() }
    val isolationUnavailableReasons = remember { mutableStateMapOf<String, String>() }
    val softwareFallbackTabs = remember { mutableStateMapOf<String, Boolean>() }
    val recoveryAttempts = remember { mutableStateMapOf<String, Int>() }
    var recoveryEpoch by remember { mutableIntStateOf(0) }
    var pendingPopup by remember { mutableStateOf<PopupWindowRequest?>(null) }

    LaunchedEffect(activeTab.id) {
        pool.setActiveTab(activeTab.id)
    }

    val tabIds = remember(tabs) { tabs.map { it.id }.toSet() }
    LaunchedEffect(tabIds) {
        pool.pruneClosedTabs(tabIds)
        crashedTabs.keys.filter { it !in tabIds }.forEach { crashedTabs.remove(it) }
        isolationUnavailableReasons.keys.filter { it !in tabIds }.forEach { isolationUnavailableReasons.remove(it) }
        softwareFallbackTabs.keys.filter { it !in tabIds }.forEach { softwareFallbackTabs.remove(it) }
        recoveryAttempts.keys.filter { it !in tabIds }.forEach { recoveryAttempts.remove(it) }
    }

    DisposableEffect(Unit) {
        onDispose {
            // Pool lifecycle is owned by caller/screen; do not destroy on temporary sub-screen switch
        }
    }

    val isActiveCrashed = crashedTabs[activeTab.id] == true
    val isolationBlockedReason = isolationUnavailableReasons[activeTab.id]
        ?: if (activeTab.isIncognito && !AndroidWebKitIncognitoAdapter.isMultiProfileSupported()) {
            "Private multi-profile isolation is unsupported by this WebView version. Opening here would share cookies with normal tabs."
        } else {
            null
        }
    val useSoftwareForActive = WebViewRuntimeGuard.shouldUseSoftwareLayer(
        explicitSoftwarePreference = currentSoftware,
        crashFallbackActive = softwareFallbackTabs[activeTab.id] == true
    )

    Box(modifier = modifier.fillMaxSize()) {
        if (isolationBlockedReason != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(32.dp)
                    .testTag("incognito_isolation_unavailable_card"),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Incognito isolation unavailable",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "$isolationBlockedReason Use Secret mode for an isolated container process instead.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    shape = RoundedCornerShape(12.dp),
                    onClick = { currentOnOpenSecret(activeTab.url) },
                    modifier = Modifier.testTag("incognito_open_secret_button")
                ) {
                    Text("Open in Secret session")
                }
                Spacer(modifier = Modifier.height(8.dp))
                androidx.compose.material3.TextButton(
                    onClick = { currentOnCloseTab(activeTab.id) },
                    modifier = Modifier.testTag("incognito_close_tab_button")
                ) {
                    Text("Close private tab")
                }
            }
        } else if (isActiveCrashed) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Page renderer restarted",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "The web engine stopped unexpectedly. Reload to continue safely in compatibility mode.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        softwareFallbackTabs[activeTab.id] = true
                        crashedTabs.remove(activeTab.id)
                        recoveryEpoch++
                    }
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Reload safely")
                }
            }
        } else {
            androidx.compose.runtime.key(activeTab.id, recoveryEpoch) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        val container = FrameLayout(context).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                        val webView = pool.getOrCreate(activeTab.id) {
                            createBrowserWebView(
                                context = context,
                                pool = pool,
                                tabId = activeTab.id,
                                initialUrl = activeTab.url,
                                isIncognito = activeTab.isIncognito,
                                desktopMode = currentDesktop,
                                forceDark = currentForceDark,
                                softwareRendering = useSoftwareForActive,
                                isAdBlock = { currentAdBlock },
                                isHttpsOnly = { currentHttpsOnly },
                                isDesktop = { currentDesktop },
                                isForceDark = { currentForceDark },
                                isSoftware = {
                                    WebViewRuntimeGuard.shouldUseSoftwareLayer(
                                        explicitSoftwarePreference = currentSoftware,
                                        crashFallbackActive = softwareFallbackTabs[activeTab.id] == true
                                    )
                                },
                                onStart = currentOnStart,
                                onFinish = currentOnFinish,
                                onProgress = currentOnProgress,
                                onBlocked = currentOnBlocked,
                                onScheme = currentOnScheme,
                                onSslError = currentOnSslError,
                                onFileChooser = currentOnFileChooser,
                                onScrollHide = { hide -> currentOnScrollHide(hide) },
                                onPageColor = { id, c -> currentOnPageColor(id, c) },
                                onOpenPopup = { req -> pendingPopup = req },
                                onIsolationUnavailable = { id, reason ->
                                    isolationUnavailableReasons[id] = reason
                                },
                                onRendererCrashed = { crashedId ->
                                    val attempts = recoveryAttempts[crashedId] ?: 0
                                    softwareFallbackTabs[crashedId] = true
                                    if (attempts < 1) {
                                        recoveryAttempts[crashedId] = attempts + 1
                                        recoveryEpoch++
                                    } else {
                                        crashedTabs[crashedId] = true
                                    }
                                }
                            ).also {
                                pool.shouldExecuteLoadCommand(activeTab.id, activeTab.loadCommandVersion)
                            }
                        }
                        (webView.parent as? ViewGroup)?.removeView(webView)
                        webView.layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        container.addView(webView)
                        container
                    },
                    update = { container ->
                        val webView = container.getChildAt(0) as? WebView ?: return@AndroidView
                        val targetLayer = if (useSoftwareForActive) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_NONE
                        if (webView.layerType != targetLayer) {
                            webView.setLayerType(targetLayer, null)
                        }

                        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                            if (WebSettingsCompat.isAlgorithmicDarkeningAllowed(webView.settings) != currentForceDark) {
                                WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, currentForceDark)
                            }
                        }

                        val isDesktopUa = webView.settings.userAgentString == SandboxedWebActivity.DESKTOP_UA
                        if (currentDesktop != isDesktopUa) {
                            SandboxedWebActivity.applyDesktopMode(webView, currentDesktop)
                            webView.reload()
                        }

                        if (pool.shouldExecuteLoadCommand(activeTab.id, activeTab.loadCommandVersion) &&
                            SecurityGuard.isSafeHttpUrl(activeTab.url)
                        ) {
                            val loadTarget = if (currentHttpsOnly) SecurityGuard.upgradeToHttps(activeTab.url) else activeTab.url
                            webView.loadUrl(loadTarget)
                        }
                    },
                    onRelease = { container ->
                        container.removeAllViews()
                    }
                )
            }
        }
    }

    pendingPopup?.let { popupRequest ->
        WebPopupDialog(
            request = popupRequest,
            onDismiss = { pendingPopup = null }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createBrowserWebView(
    context: Context,
    pool: WebViewPool,
    tabId: String,
    initialUrl: String,
    isIncognito: Boolean,
    desktopMode: Boolean,
    forceDark: Boolean,
    softwareRendering: Boolean,
    isAdBlock: () -> Boolean,
    isHttpsOnly: () -> Boolean,
    isDesktop: () -> Boolean,
    isForceDark: () -> Boolean,
    isSoftware: () -> Boolean,
    onStart: (String, String, String, Boolean, Boolean) -> Unit,
    onFinish: (String, String, String, Boolean, Boolean) -> Unit,
    onProgress: (String, Int, Boolean, Boolean) -> Unit,
    onBlocked: () -> Unit,
    onScheme: (String) -> Unit,
    onSslError: (String) -> Unit,
    onFileChooser: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams?) -> Boolean,
    onScrollHide: (Boolean) -> Unit,
    onPageColor: (String, Color?) -> Unit,
    onOpenPopup: (PopupWindowRequest) -> Unit,
    onIsolationUnavailable: (String, String) -> Unit,
    onRendererCrashed: (String) -> Unit
): WebView {
    return WebView(context).apply {
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        setLayerType(if (softwareRendering) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_NONE, null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
        }
        setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            val dy = scrollY - oldScrollY
            when {
                scrollY <= 16 -> onScrollHide(false)
                dy > 14 -> onScrollHide(true)
                dy < -14 -> onScrollHide(false)
            }
        }

        val incognitoCookieManager: CookieManager?
        if (isIncognito) {
            when (val bindResult = IncognitoIsolationManager.bindStrictIncognito(this, tabId)) {
                is IncognitoBindResult.Isolated -> {
                    incognitoCookieManager = bindResult.cookieManager
                    pool.registerIncognitoProfile(tabId, bindResult.profileName)
                }
                is IncognitoBindResult.Unavailable -> {
                    // Fail closed: never touch global CookieManager or load URL in an un-isolated WebView
                    runCatching { stopLoading() }
                    runCatching { destroy() }
                    onIsolationUnavailable(tabId, bindResult.reason)
                    return this
                }
            }
        } else {
            incognitoCookieManager = null
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
        }

        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            @Suppress("DEPRECATION")
            databaseEnabled = true
            @Suppress("DEPRECATION")
            saveFormData = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            textZoom = 100
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            setGeolocationEnabled(false)
            cacheMode = if (isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled = true
            }
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(this, forceDark)
            }
        }
        SandboxedWebActivity.applyDesktopMode(this, desktopMode)

        setDownloadListener { downloadUrl, userAgent, contentDisposition, mimetype, _ ->
            SandboxedWebActivity.handleSafeDownload(
                context = context,
                downloadUrl = downloadUrl,
                userAgent = userAgent,
                contentDisposition = contentDisposition,
                mimetype = mimetype,
                cookieManager = if (isIncognito) incognitoCookieManager else CookieManager.getInstance(),
                skipCookies = isIncognito && incognitoCookieManager == null
            )
        }

        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val reqUrl = request?.url?.toString() ?: return false
                if (reqUrl.startsWith("http://", ignoreCase = true) ||
                    reqUrl.startsWith("https://", ignoreCase = true)
                ) {
                    if (isHttpsOnly() && request.isForMainFrame && reqUrl.startsWith("http://", ignoreCase = true)) {
                        val upgraded = SecurityGuard.upgradeToHttps(reqUrl)
                        if (upgraded != reqUrl) {
                            view?.loadUrl(upgraded)
                            return true
                        }
                    }
                    return false
                }
                onScheme(reqUrl)
                return true
            }

            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                // Strictly reject invalid TLS certificates rather than silently proceeding
                handler?.cancel()
                val failingHost = error?.url.orEmpty()
                onSslError(failingHost)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                onScrollHide(false)
                if (url != null) {
                    onStart(tabId, url, view?.title.orEmpty(), view?.canGoBack() == true, view?.canGoForward() == true)
                }
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                super.onPageCommitVisible(view, url)
                if (view != null) {
                    view.evaluateJavascript(WebViewRuntimeGuard.buildBackdropCompatJs(isSoftware()), null)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (view != null) {
                    view.evaluateJavascript(WebViewRuntimeGuard.buildBackdropCompatJs(isSoftware()), null)
                    if (isDesktop() && view.settings.userAgentString == SandboxedWebActivity.DESKTOP_UA) {
                        SandboxedWebActivity.injectDesktopViewport(view)
                    }
                    view.evaluateJavascript(PAGE_COLOR_PROBE_JS) { raw ->
                        onPageColor(tabId, parsePageTintColor(raw))
                    }
                    pool.consumeSavedScroll(tabId)?.let { (sx, sy) ->
                        view.post { runCatching { view.scrollTo(sx, sy) } }
                    }
                    view.post { view.requestLayout() }
                }
                if (url != null) {
                    onFinish(tabId, url, view?.title.orEmpty(), view?.canGoBack() == true, view?.canGoForward() == true)
                }
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                if (isAdBlock() && request != null) {
                    if (AdBlocker.shouldBlock(request.url?.toString(), request.isForMainFrame)) {
                        onBlocked()
                        val mime = if (request.url?.path?.endsWith(".js") == true) "application/javascript" else "text/plain"
                        return WebResourceResponse(mime, "utf-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                    }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                // Prevent renderer crashes/OOM kills from crashing the host browser process
                pool.evictCrashed(tabId, view)
                onRendererCrashed(tabId)
                return true
            }
        }

        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                onProgress(tabId, newProgress, view?.canGoBack() == true, view?.canGoForward() == true)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                super.onReceivedTitle(view, title)
                val current = view?.url
                if (!title.isNullOrBlank() && !current.isNullOrBlank()) {
                    onFinish(tabId, current, title, view.canGoBack(), view.canGoForward())
                }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                val profileName = if (isIncognito) pool.getIncognitoProfile(tabId) else null
                if (isIncognito && (profileName == null || !AndroidWebKitIncognitoAdapter.isMultiProfileSupported())) {
                    // Fail closed: never open an incognito popup without verified profile isolation
                    return false
                }
                onOpenPopup(
                    PopupWindowRequest(
                        transport = transport,
                        resultMsg = resultMsg,
                        isIncognito = isIncognito,
                        incognitoProfileName = profileName,
                        allow3pCookies = false,
                        desktopMode = isDesktop(),
                        forceDark = isForceDark(),
                        softwareRendering = isSoftware(),
                        isAdBlock = isAdBlock,
                        onBlocked = onBlocked
                    )
                )
                return true
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                // Main minimal browser denies camera/mic prompts by default; use isolated Sandboxed Apps for explicit access
                request?.deny()
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                callback?.invoke(origin, false, false)
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                return if (filePathCallback != null) {
                    onFileChooser(filePathCallback, fileChooserParams)
                } else false
            }
        }

        val restoredHistory = if (!isIncognito) pool.restoreStateIfAvailable(tabId, this) else false
        if (!restoredHistory && SecurityGuard.isSafeHttpUrl(initialUrl)) {
            val safeTarget = if (isHttpsOnly()) SecurityGuard.upgradeToHttps(initialUrl) else initialUrl
            loadUrl(safeTarget)
        }
    }
}

private const val PAGE_COLOR_PROBE_JS = """
(function() {
    try {
        var meta = document.querySelector('meta[name="theme-color"]');
        var tc = meta && meta.content ? meta.content.trim() : '';
        var b = document.body ? window.getComputedStyle(document.body).backgroundColor : '';
        var h = window.getComputedStyle(document.documentElement).backgroundColor || '';
        return JSON.stringify({ tc: tc, b: b, h: h });
    } catch (e) {
        return '';
    }
})();
"""

internal fun parsePageTintColor(rawEvaluateResult: String?): Color? {
    if (rawEvaluateResult.isNullOrBlank() || rawEvaluateResult == "null") return null
    return try {
        val unquoted = if (rawEvaluateResult.startsWith("\"") && rawEvaluateResult.endsWith("\"")) {
            org.json.JSONTokener(rawEvaluateResult).nextValue() as? String ?: return null
        } else {
            rawEvaluateResult
        }
        if (unquoted.isBlank()) return null
        val obj = org.json.JSONObject(unquoted)
        parseCssColor(obj.optString("tc"))
            ?: parseCssColor(obj.optString("b"))
            ?: parseCssColor(obj.optString("h"))
    } catch (_: Exception) {
        null
    }
}

private fun parseCssColor(raw: String?): Color? {
    val value = raw?.trim()?.lowercase() ?: return null
    if (value.isEmpty() || value == "transparent") return null
    if (value.startsWith("#")) {
        val hex = value.removePrefix("#")
        return when (hex.length) {
            3 -> {
                val r = hex[0].toString().repeat(2).toIntOrNull(16) ?: return null
                val g = hex[1].toString().repeat(2).toIntOrNull(16) ?: return null
                val b = hex[2].toString().repeat(2).toIntOrNull(16) ?: return null
                Color(r, g, b)
            }
            6 -> {
                val rgb = hex.toIntOrNull(16) ?: return null
                Color((rgb shr 16) and 0xFF, (rgb shr 8) and 0xFF, rgb and 0xFF)
            }
            else -> null
        }
    }
    val rgbMatch = Regex("""rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*([0-9.]+))?\s*\)""").find(value)
    if (rgbMatch != null) {
        val r = rgbMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 255) ?: return null
        val g = rgbMatch.groupValues[2].toIntOrNull()?.coerceIn(0, 255) ?: return null
        val b = rgbMatch.groupValues[3].toIntOrNull()?.coerceIn(0, 255) ?: return null
        val a = rgbMatch.groupValues[4].toFloatOrNull() ?: 1f
        if (a <= 0.1f) return null
        return Color(r, g, b)
    }
    return null
}
