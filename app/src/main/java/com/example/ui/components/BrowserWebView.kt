package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.view.View
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.SandboxedWebActivity
import com.example.core.AdBlocker
import com.example.core.SecurityGuard
import com.example.ui.TabItem
import java.io.ByteArrayInputStream

/**
 * Multi-tab WebView pool that retains live WebView instances per tab ID so switching tabs
 * preserves scroll position, forms, and back/forward history without reloading or flashing.
 * Incognito tabs receive their own ephemeral ProfileStore profile when supported so they never
 * mutate the global CookieManager used by normal tabs.
 */
class WebViewPool {
    private val views = LinkedHashMap<String, WebView>()
    private val incognitoProfiles = HashMap<String, String>()
    private val lastCommandVersions = HashMap<String, Int>()

    fun get(tabId: String): WebView? = views[tabId]

    fun getOrCreate(tabId: String, creator: () -> WebView): WebView {
        return views.getOrPut(tabId, creator)
    }

    fun registerIncognitoProfile(tabId: String, profileName: String) {
        incognitoProfiles[tabId] = profileName
    }

    fun shouldExecuteLoadCommand(tabId: String, version: Int): Boolean {
        val last = lastCommandVersions[tabId] ?: -1
        return if (version > last) {
            lastCommandVersions[tabId] = version
            true
        } else false
    }

    fun pruneClosedTabs(openTabIds: Set<String>) {
        val iterator = views.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (!openTabIds.contains(entry.key)) {
                entry.value.stopLoading()
                entry.value.destroy()
                wipeAndDeleteIncognitoProfile(entry.key)
                lastCommandVersions.remove(entry.key)
                iterator.remove()
            }
        }
    }

    fun destroyAll() {
        views.forEach { (tabId, wv) ->
            wv.stopLoading()
            wv.destroy()
            wipeAndDeleteIncognitoProfile(tabId)
        }
        views.clear()
        incognitoProfiles.clear()
        lastCommandVersions.clear()
    }

    private fun wipeAndDeleteIncognitoProfile(tabId: String) {
        val profileName = incognitoProfiles.remove(tabId) ?: return
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            try {
                val store = ProfileStore.getInstance()
                store.getProfile(profileName)?.let { p ->
                    p.cookieManager.removeAllCookies(null)
                    p.cookieManager.flush()
                    p.webStorage.deleteAllData()
                }
                store.deleteProfile(profileName)
            } catch (_: Exception) {
                // Best-effort cleanup
            }
        }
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

    val tabIds = remember(tabs) { tabs.map { it.id }.toSet() }
    LaunchedEffect(tabIds) {
        pool.pruneClosedTabs(tabIds)
    }

    DisposableEffect(Unit) {
        onDispose {
            // Pool lifecycle is owned by caller/screen; do not destroy on temporary sub-screen switch
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        androidx.compose.runtime.key(activeTab.id) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    pool.getOrCreate(activeTab.id) {
                        createBrowserWebView(
                            context = context,
                            pool = pool,
                            tabId = activeTab.id,
                            initialUrl = activeTab.url,
                            isIncognito = activeTab.isIncognito,
                            desktopMode = currentDesktop,
                            forceDark = currentForceDark,
                            softwareRendering = currentSoftware,
                            isAdBlock = { currentAdBlock },
                            isHttpsOnly = { currentHttpsOnly },
                            onStart = currentOnStart,
                            onFinish = currentOnFinish,
                            onProgress = currentOnProgress,
                            onBlocked = currentOnBlocked,
                            onScheme = currentOnScheme,
                            onSslError = currentOnSslError,
                            onFileChooser = currentOnFileChooser
                        ).also {
                            pool.shouldExecuteLoadCommand(activeTab.id, activeTab.loadCommandVersion)
                        }
                    }
                },
                update = { webView ->
                    val targetLayer = if (currentSoftware) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_HARDWARE
                    if (webView.layerType != targetLayer) {
                        webView.setLayerType(targetLayer, null)
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        if (webView.settings.isAlgorithmicDarkeningAllowed != currentForceDark) {
                            webView.settings.isAlgorithmicDarkeningAllowed = currentForceDark
                        }
                    }

                    val targetUa = if (currentDesktop) SandboxedWebActivity.DESKTOP_UA else SandboxedWebActivity.MOBILE_UA
                    if (webView.settings.userAgentString != targetUa) {
                        webView.settings.userAgentString = targetUa
                        webView.reload()
                    }

                    if (pool.shouldExecuteLoadCommand(activeTab.id, activeTab.loadCommandVersion) &&
                        SecurityGuard.isSafeHttpUrl(activeTab.url)
                    ) {
                        val loadTarget = if (currentHttpsOnly) SecurityGuard.upgradeToHttps(activeTab.url) else activeTab.url
                        webView.loadUrl(loadTarget)
                    }
                }
            )
        }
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
    onStart: (String, String, String, Boolean, Boolean) -> Unit,
    onFinish: (String, String, String, Boolean, Boolean) -> Unit,
    onProgress: (String, Int, Boolean, Boolean) -> Unit,
    onBlocked: () -> Unit,
    onScheme: (String) -> Unit,
    onSslError: (String) -> Unit,
    onFileChooser: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams?) -> Boolean
): WebView {
    return WebView(context).apply {
        setLayerType(if (softwareRendering) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_HARDWARE, null)

        var incognitoCookieManager: CookieManager? = null
        if (isIncognito && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            try {
                val profileName = "incognito_${tabId.replace(Regex("[^a-zA-Z0-9_]"), "_").take(24)}"
                val profile = ProfileStore.getInstance().getOrCreateProfile(profileName)
                WebViewCompat.setProfile(this, profile.name)
                profile.cookieManager.setAcceptCookie(true)
                profile.cookieManager.setAcceptThirdPartyCookies(this, false)
                incognitoCookieManager = profile.cookieManager
                pool.registerIncognitoProfile(tabId, profile.name)
            } catch (_: Exception) {
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            }
        } else {
            // Never mutate global acceptCookie for normal tabs when opening incognito
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
        }

        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = !isIncognito
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            setSupportZoom(true)
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setGeolocationEnabled(false)
            cacheMode = if (isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled = true
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                isAlgorithmicDarkeningAllowed = forceDark
            }
            userAgentString = if (desktopMode) SandboxedWebActivity.DESKTOP_UA else SandboxedWebActivity.MOBILE_UA
        }

        setDownloadListener { downloadUrl, userAgent, contentDisposition, mimetype, _ ->
            SandboxedWebActivity.handleSafeDownload(
                context = context,
                downloadUrl = downloadUrl,
                userAgent = userAgent,
                contentDisposition = contentDisposition,
                mimetype = mimetype,
                cookieManager = incognitoCookieManager ?: if (isIncognito) null else CookieManager.getInstance(),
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
                if (url != null) {
                    onStart(tabId, url, view?.title.orEmpty(), view?.canGoBack() == true, view?.canGoForward() == true)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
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
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                }
                return super.shouldInterceptRequest(view, request)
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

        if (SecurityGuard.isSafeHttpUrl(initialUrl)) {
            val safeTarget = if (isHttpsOnly()) SecurityGuard.upgradeToHttps(initialUrl) else initialUrl
            loadUrl(safeTarget)
        }
    }
}
