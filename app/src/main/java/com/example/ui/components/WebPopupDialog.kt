package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Build
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.webkit.ProfileStore
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.SandboxedWebActivity
import com.example.core.AdBlocker
import com.example.core.UrlFormatter
import com.example.core.WebViewRuntimeGuard
import java.io.ByteArrayInputStream

data class PopupWindowRequest(
    val id: Long = System.nanoTime(),
    val transport: WebView.WebViewTransport,
    val resultMsg: Message,
    val isIncognito: Boolean = false,
    val incognitoProfileName: String? = null,
    val sandboxProfileName: String? = null,
    val isolatedCookieManager: CookieManager? = null,
    val isSecretSession: Boolean = false,
    val allow3pCookies: Boolean = false,
    val desktopMode: Boolean = false,
    val forceDark: Boolean = false,
    val softwareRendering: Boolean = false,
    val isAdBlock: () -> Boolean = { false },
    val onBlocked: () -> Unit = {}
)

/**
 * Dismissible in-app dialog hosting a child WebView created via window.open / target="_blank".
 * Preserves window.opener for OAuth flows (Google Sign-In, Firebase Auth) while maintaining
 * strict fail-closed incognito profile isolation.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebPopupDialog(
    request: PopupWindowRequest,
    onDismiss: () -> Unit
) {
    var popupUrl by remember(request.id) { mutableStateOf("") }
    var popupTitle by remember(request.id) { mutableStateOf("Sign in / Popup") }
    var progress by remember(request.id) { mutableIntStateOf(0) }
    var popupWebView by remember(request.id) { mutableStateOf<WebView?>(null) }
    var messageDispatched by remember(request.id) { mutableStateOf(false) }

    DisposableEffect(request.id) {
        onDispose {
            val wv = popupWebView
            popupWebView = null
            if (wv != null) {
                (wv.parent as? ViewGroup)?.removeView(wv)
                runCatching { wv.stopLoading() }
                runCatching { wv.destroy() }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 28.dp)
                .testTag("web_popup_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (request.isIncognito || request.isSecretSession) {
                            Icons.Default.VisibilityOff
                        } else {
                            Icons.Default.Lock
                        },
                        contentDescription = null,
                        tint = if (request.isIncognito || request.isSecretSession) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = popupTitle.ifBlank { "Popup" },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (popupUrl.isNotBlank()) {
                            Text(
                                text = UrlFormatter.displayHost(popupUrl),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("web_popup_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close popup",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                    )
                } else {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                AndroidView(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    factory = { ctx ->
                        val container = FrameLayout(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                        val wv = WebView(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setLayerType(
                                if (request.softwareRendering) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_NONE,
                                null
                            )

                            // Strictly bind isolated profile for incognito or sandboxed popups
                            val profileBound: Boolean = when {
                                request.isIncognito -> {
                                    val profileName = request.incognitoProfileName
                                    if (profileName != null && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                                        try {
                                            val profile = ProfileStore.getInstance().getOrCreateProfile(profileName)
                                            WebViewCompat.setProfile(this, profile.name)
                                            profile.cookieManager.setAcceptCookie(true)
                                            profile.cookieManager.setAcceptThirdPartyCookies(this, request.allow3pCookies)
                                            true
                                        } catch (_: Exception) {
                                            false
                                        }
                                    } else {
                                        false
                                    }
                                }
                                request.sandboxProfileName != null &&
                                    !request.isSecretSession &&
                                    WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) -> {
                                    try {
                                        val profile = ProfileStore.getInstance().getOrCreateProfile(request.sandboxProfileName)
                                        WebViewCompat.setProfile(this, profile.name)
                                        profile.cookieManager.setAcceptCookie(true)
                                        profile.cookieManager.setAcceptThirdPartyCookies(this, request.allow3pCookies)
                                        true
                                    } catch (_: Exception) {
                                        false
                                    }
                                }
                                request.isolatedCookieManager != null &&
                                    !request.isSecretSession &&
                                    WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) -> {
                                    false
                                }
                                else -> {
                                    val cm = request.isolatedCookieManager ?: CookieManager.getInstance()
                                    cm.setAcceptCookie(true)
                                    cm.setAcceptThirdPartyCookies(this, request.allow3pCookies)
                                    true
                                }
                            }

                            if (!profileBound) {
                                // Fail closed: never attach an un-isolated WebView in incognito mode
                                runCatching { stopLoading() }
                                runCatching { destroy() }
                                onDismiss()
                                return@apply
                            }

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = !request.isSecretSession
                                @Suppress("DEPRECATION")
                                databaseEnabled = !request.isSecretSession
                                @Suppress("DEPRECATION")
                                saveFormData = false
                                loadWithOverviewMode = true
                                useWideViewPort = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                setSupportZoom(true)
                                allowFileAccess = false
                                allowContentAccess = false
                                javaScriptCanOpenWindowsAutomatically = false
                                setSupportMultipleWindows(false)
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                cacheMode = if (request.isIncognito || request.isSecretSession) {
                                    WebSettings.LOAD_NO_CACHE
                                } else {
                                    WebSettings.LOAD_DEFAULT
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    safeBrowsingEnabled = true
                                }
                                if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                                    WebSettingsCompat.setAlgorithmicDarkeningAllowed(this, request.forceDark)
                                }
                            }
                            SandboxedWebActivity.applyDesktopMode(this, request.desktopMode)

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    req: WebResourceRequest?
                                ): Boolean {
                                    val reqUrl = req?.url?.toString() ?: return false
                                    return !(reqUrl.startsWith("http://", ignoreCase = true) ||
                                        reqUrl.startsWith("https://", ignoreCase = true))
                                }

                                override fun onPageCommitVisible(view: WebView?, url: String?) {
                                    super.onPageCommitVisible(view, url)
                                    if (view != null) {
                                        view.evaluateJavascript(
                                            WebViewRuntimeGuard.buildBackdropCompatJs(request.softwareRendering),
                                            null
                                        )
                                    }
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    if (!url.isNullOrBlank()) popupUrl = url
                                    if (view != null) {
                                        view.evaluateJavascript(
                                            WebViewRuntimeGuard.buildBackdropCompatJs(request.softwareRendering),
                                            null
                                        )
                                        view.post { view.requestLayout() }
                                    }
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    req: WebResourceRequest?
                                ): WebResourceResponse? {
                                    if (request.isAdBlock() && req != null) {
                                        if (AdBlocker.shouldBlock(req.url?.toString(), req.isForMainFrame)) {
                                            request.onBlocked()
                                            val mime = if (req.url?.path?.endsWith(".js") == true) {
                                                "application/javascript"
                                            } else {
                                                "text/plain"
                                            }
                                            return WebResourceResponse(
                                                mime,
                                                "utf-8",
                                                204,
                                                "No Content",
                                                emptyMap(),
                                                ByteArrayInputStream(ByteArray(0))
                                            )
                                        }
                                    }
                                    return super.shouldInterceptRequest(view, req)
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    super.onProgressChanged(view, newProgress)
                                    progress = newProgress
                                }

                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    super.onReceivedTitle(view, title)
                                    if (!title.isNullOrBlank()) popupTitle = title
                                }

                                override fun onCloseWindow(window: WebView?) {
                                    onDismiss()
                                }
                            }
                        }

                        if (!messageDispatched) {
                            messageDispatched = true
                            popupWebView = wv
                            container.addView(wv)
                            request.transport.webView = wv
                            runCatching { request.resultMsg.sendToTarget() }
                        }
                        container
                    }
                )
            }
        }
    }
}
