package com.example

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Process
import android.view.View
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DesktopMac
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import android.net.http.SslError
import android.view.WindowManager
import android.webkit.SslErrorHandler
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Screenshot
import com.example.core.AdBlocker
import com.example.core.ProcessSlotAllocator
import com.example.core.SandboxLauncher
import com.example.core.SecurityGuard
import com.example.core.UrlFormatter
import com.example.data.BrowserDatabase
import com.example.data.BrowserRepository
import com.example.data.SandboxedAppEntity
import com.example.ui.theme.AccentPalette
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.ShieldGreen
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream

/**
 * Truly isolated full-screen container for installed sandboxed web apps.
 * Each subclass (SandboxSlot0Activity .. SandboxSlot9Activity, SandboxOverflowActivity)
 * runs in its own Linux OS process declared in AndroidManifest.xml so memory, heap,
 * execution lifecycle, Recents task, and WebView data directory are strictly separated.
 */
open class SandboxedWebActivity : ComponentActivity() {
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var activeWebView: WebView? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = filePathCallback
        filePathCallback = null
        if (callback != null) {
            val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
            callback.onReceiveValue(uris)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialSlot = intent?.getIntExtra(SandboxLauncher.EXTRA_SLOT, SandboxedAppEntity.OVERFLOW_SLOT)
            ?: SandboxedAppEntity.OVERFLOW_SLOT
        val dataSuffix = ProcessSlotAllocator.slotDataSuffix(initialSlot)

        // MUST run before any WebView is initialized inside this dedicated OS process.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                WebView.setDataDirectorySuffix(dataSuffix)
            } catch (_: IllegalStateException) {
                // Already set for this isolated process
            }
        }

        val appId = intent?.getLongExtra(SandboxLauncher.EXTRA_APP_ID, -1L) ?: -1L
        val appName = intent?.getStringExtra(SandboxLauncher.EXTRA_APP_NAME) ?: "Sandboxed App"
        val rawTargetUrl = intent?.getStringExtra(SandboxLauncher.EXTRA_URL)
            ?: intent?.data?.toString()
            ?: "https://www.google.com"
        val targetUrl = if (SecurityGuard.isSafeHttpUrl(rawTargetUrl)) rawTargetUrl else "https://www.google.com"
        val originHostExtra = intent?.getStringExtra(SandboxLauncher.EXTRA_ORIGIN_HOST)
            ?.takeIf { it.isNotBlank() }
            ?: UrlFormatter.extractHost(targetUrl)
        val profileKeyExtra = intent?.getStringExtra(SandboxLauncher.EXTRA_PROFILE_KEY)
            ?.takeIf { it.isNotBlank() }
            ?: "overflow_${originHostExtra.replace(Regex("[^a-zA-Z0-9_]"), "_")}"
        val initialAdBlock = intent?.getBooleanExtra(SandboxLauncher.EXTRA_AD_BLOCK, true) ?: true
        val initialDesktop = intent?.getBooleanExtra(SandboxLauncher.EXTRA_DESKTOP_MODE, false) ?: false
        val initialOriginLock = intent?.getBooleanExtra(SandboxLauncher.EXTRA_ORIGIN_LOCK, true) ?: true
        val initialCam = intent?.getBooleanExtra(SandboxLauncher.EXTRA_ALLOW_CAMERA, false) ?: false
        val initialMic = intent?.getBooleanExtra(SandboxLauncher.EXTRA_ALLOW_MIC, false) ?: false
        val initialLoc = intent?.getBooleanExtra(SandboxLauncher.EXTRA_ALLOW_LOCATION, false) ?: false
        val forceSoftware = intent?.getBooleanExtra(SandboxLauncher.EXTRA_FORCE_SOFTWARE, false) ?: false
        val needsWipeOnStart = intent?.getBooleanExtra(SandboxLauncher.EXTRA_NEEDS_WIPE, false) ?: false

        val repo = BrowserRepository(BrowserDatabase.getDatabase(applicationContext).browserDao())

        // Update Android Recents card title cleanly
        @Suppress("DEPRECATION")
        setTaskDescription(ActivityManager.TaskDescription("$appName (Sandbox)"))

        // Mark last-used timestamp cleanly
        if (appId > 0L) {
            lifecycleScope.launch {
                repo.touchSandboxedApp(appId)
            }
        }

        setContent {
            var themeMode by remember { mutableStateOf(ThemeMode.AMOLED_DARK) }
            var accentPalette by remember { mutableStateOf(AccentPalette.SAGE) }
            LaunchedEffect(Unit) {
                themeMode = ThemeMode.fromValue(repo.getSetting("theme_mode", ThemeMode.AMOLED_DARK.name))
                accentPalette = AccentPalette.fromValue(repo.getSetting("accent_palette", AccentPalette.SAGE.name))
            }

            MyApplicationTheme(themeMode = themeMode, accentPalette = accentPalette) {
                val scope = rememberCoroutineScope()
                var currentUrl by remember { mutableStateOf(targetUrl) }
                var progress by remember { mutableIntStateOf(0) }
                var desktopMode by remember { mutableStateOf(initialDesktop) }
                var adBlockEnabled by remember { mutableStateOf(initialAdBlock) }
                var originLockEnabled by remember { mutableStateOf(initialOriginLock) }
                var allowCamera by remember { mutableStateOf(initialCam) }
                var allowMic by remember { mutableStateOf(initialMic) }
                var allowLocation by remember { mutableStateOf(initialLoc) }
                var jsEnabled by remember { mutableStateOf(true) }
                var blockScreenshots by remember { mutableStateOf(false) }
                var showControlsSheet by remember { mutableStateOf(false) }
                var showWipeConfirm by remember { mutableStateOf(false) }
                var pendingExternalUrl by remember { mutableStateOf<String?>(null) }
                var pendingSchemeUrl by remember { mutableStateOf<String?>(null) }
                var pendingSslWarningUrl by remember { mutableStateOf<String?>(null) }
                var blockedCount by remember { mutableIntStateOf(0) }
                var profileIsolationActive by remember { mutableStateOf(false) }
                var webViewRef by remember { mutableStateOf<WebView?>(null) }
                var isolatedCookieManager by remember { mutableStateOf<CookieManager?>(null) }

                // Auto-hiding corner floating handle state
                var handleActive by remember { mutableStateOf(true) }
                var interactionTick by remember { mutableIntStateOf(0) }
                LaunchedEffect(interactionTick, showControlsSheet) {
                    handleActive = true
                    if (!showControlsSheet) {
                        delay(3200L)
                        handleActive = false
                    }
                }
                val handleAlpha by animateFloatAsState(
                    targetValue = if (handleActive || showControlsSheet) 0.92f else 0.18f,
                    animationSpec = if (handleActive) spring() else tween(450),
                    label = "corner_handle_alpha"
                )

                fun persistUpdate(mutate: (SandboxedAppEntity) -> SandboxedAppEntity) {
                    if (appId <= 0L) return
                    scope.launch {
                        repo.getSandboxedAppById(appId)?.let { existing ->
                            repo.updateSandboxedApp(mutate(existing))
                        }
                    }
                }

                fun wipeAppData(reloadAfter: Boolean) {
                    val wv = webViewRef ?: return
                    try {
                        if (profileIsolationActive && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                            val profile = ProfileStore.getInstance().getOrCreateProfile(profileKeyExtra)
                            profile.cookieManager.removeAllCookies(null)
                            profile.cookieManager.flush()
                            profile.webStorage.deleteAllData()
                        } else {
                            CookieManager.getInstance().removeAllCookies(null)
                            CookieManager.getInstance().flush()
                            WebStorage.getInstance().deleteAllData()
                        }
                        wv.clearCache(true)
                        wv.clearHistory()
                        wv.clearFormData()
                        Toast.makeText(this@SandboxedWebActivity, "Isolated data wiped for $appName", Toast.LENGTH_SHORT).show()
                        if (reloadAfter) {
                            wv.loadUrl(targetUrl)
                        }
                    } catch (_: Exception) {
                        Toast.makeText(this@SandboxedWebActivity, "Could not wipe sandbox data", Toast.LENGTH_SHORT).show()
                    }
                }

                BackHandler {
                    when {
                        showControlsSheet -> showControlsSheet = false
                        webViewRef?.canGoBack() == true -> webViewRef?.goBack()
                        else -> finish()
                    }
                }

                // Pure full-screen viewport with zero bottom bar or address bar
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .systemBarsPadding()
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                if (forceSoftware) {
                                    setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                                } else {
                                    setLayerType(View.LAYER_TYPE_HARDWARE, null)
                                }

                                // Layer per-app Chromium ProfileStore isolation inside the process
                                if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                                    try {
                                        val profile = ProfileStore.getInstance().getOrCreateProfile(profileKeyExtra)
                                        WebViewCompat.setProfile(this, profile.name)
                                        profile.cookieManager.setAcceptCookie(true)
                                        profile.cookieManager.setAcceptThirdPartyCookies(this, false)
                                        isolatedCookieManager = profile.cookieManager
                                        profileIsolationActive = true
                                    } catch (_: Exception) {
                                        profileIsolationActive = false
                                    }
                                }

                                if (!profileIsolationActive) {
                                    val cm = CookieManager.getInstance()
                                    cm.setAcceptCookie(true)
                                    cm.setAcceptThirdPartyCookies(this, false)
                                    isolatedCookieManager = cm
                                }

                                // Wipe recycled/new slot once on launch if flagged
                                if (needsWipeOnStart) {
                                    try {
                                        if (profileIsolationActive && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                                            val profile = ProfileStore.getInstance().getOrCreateProfile(profileKeyExtra)
                                            profile.cookieManager.removeAllCookies(null)
                                            profile.webStorage.deleteAllData()
                                        } else {
                                            CookieManager.getInstance().removeAllCookies(null)
                                            WebStorage.getInstance().deleteAllData()
                                        }
                                        clearCache(true)
                                        clearHistory()
                                    } catch (_: Exception) {
                                    }
                                    if (appId > 0L) {
                                        lifecycleScope.launch { repo.markAppNeedsWipe(appId, false) }
                                    }
                                }

                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    loadWithOverviewMode = true
                                    useWideViewPort = true
                                    builtInZoomControls = true
                                    displayZoomControls = false
                                    setSupportZoom(true)
                                    cacheMode = WebSettings.LOAD_DEFAULT
                                    // Strict access isolation: block local file/content URI access, mixed content & popups
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    javaScriptCanOpenWindowsAutomatically = false
                                    setSupportMultipleWindows(false)
                                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    setGeolocationEnabled(allowLocation)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        safeBrowsingEnabled = true
                                    }
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                        isAlgorithmicDarkeningAllowed = themeMode != ThemeMode.LIGHT
                                    }
                                    userAgentString = if (desktopMode) DESKTOP_UA else MOBILE_UA
                                }

                                setDownloadListener { downloadUrl, userAgent, contentDisposition, mimetype, _ ->
                                    handleSafeDownload(
                                        context = ctx,
                                        downloadUrl = downloadUrl,
                                        userAgent = userAgent,
                                        contentDisposition = contentDisposition,
                                        mimetype = mimetype,
                                        cookieManager = isolatedCookieManager,
                                        skipCookies = false
                                    )
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                        val reqUrl = request?.url?.toString() ?: return false
                                        val isMain = request.isForMainFrame
                                        if (!reqUrl.startsWith("http://", ignoreCase = true) &&
                                            !reqUrl.startsWith("https://", ignoreCase = true)
                                        ) {
                                            pendingSchemeUrl = reqUrl
                                            return true
                                        }
                                        if (isMain && originLockEnabled &&
                                            !UrlFormatter.isSameOriginOrSubdomain(originHostExtra, reqUrl)
                                        ) {
                                            pendingExternalUrl = reqUrl
                                            return true
                                        }
                                        return false
                                    }

                                    override fun onReceivedSslError(
                                        view: WebView?,
                                        handler: SslErrorHandler?,
                                        error: SslError?
                                    ) {
                                        handler?.cancel()
                                        pendingSslWarningUrl = error?.url ?: currentUrl
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        super.onPageStarted(view, url, favicon)
                                        if (url != null) currentUrl = url
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        if (url != null) currentUrl = url
                                    }

                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): WebResourceResponse? {
                                        if (adBlockEnabled && request != null) {
                                            if (AdBlocker.shouldBlock(request.url?.toString(), request.isForMainFrame)) {
                                                blockedCount = AdBlocker.getBlockedCount()
                                                return WebResourceResponse(
                                                    "text/plain",
                                                    "utf-8",
                                                    ByteArrayInputStream(ByteArray(0))
                                                )
                                            }
                                        }
                                        return super.shouldInterceptRequest(view, request)
                                    }
                                }

                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        super.onProgressChanged(view, newProgress)
                                        progress = newProgress
                                    }

                                    override fun onPermissionRequest(request: PermissionRequest?) {
                                        request ?: return
                                        val allowed = request.resources.filter { res ->
                                            when (res) {
                                                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> allowCamera
                                                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> allowMic
                                                else -> false
                                            }
                                        }.toTypedArray()
                                        if (allowed.isNotEmpty()) {
                                            request.grant(allowed)
                                        } else {
                                            request.deny()
                                        }
                                    }

                                    override fun onGeolocationPermissionsShowPrompt(
                                        origin: String?,
                                        callback: GeolocationPermissions.Callback?
                                    ) {
                                        callback?.invoke(origin, allowLocation, false)
                                    }

                                    override fun onShowFileChooser(
                                        webView: WebView?,
                                        filePathCallback: ValueCallback<Array<Uri>>?,
                                        fileChooserParams: FileChooserParams?
                                    ): Boolean {
                                        this@SandboxedWebActivity.filePathCallback?.onReceiveValue(null)
                                        this@SandboxedWebActivity.filePathCallback = filePathCallback
                                        return try {
                                            val chooserIntent = fileChooserParams?.createIntent()
                                                ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                                    addCategory(Intent.CATEGORY_OPENABLE)
                                                    type = "*/*"
                                                }
                                            fileChooserLauncher.launch(chooserIntent)
                                            true
                                        } catch (_: Exception) {
                                            this@SandboxedWebActivity.filePathCallback = null
                                            false
                                        }
                                    }
                                }

                                activeWebView = this
                                webViewRef = this
                                loadUrl(targetUrl)
                            }
                        },
                        update = { wv ->
                            if (wv.settings.javaScriptEnabled != jsEnabled) {
                                wv.settings.javaScriptEnabled = jsEnabled
                                wv.reload()
                            }
                            wv.settings.setGeolocationEnabled(allowLocation)
                            val targetUa = if (desktopMode) DESKTOP_UA else MOBILE_UA
                            if (wv.settings.userAgentString != targetUa) {
                                wv.settings.userAgentString = targetUa
                                wv.reload()
                            }
                        }
                    )

                    // Subtle top loading hairline
                    if (progress in 1..99) {
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .align(Alignment.TopCenter),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Auto-hiding corner floating button (zero bottom bar!)
                    Surface(
                        onClick = {
                            if (!handleActive) {
                                interactionTick++
                            } else {
                                showControlsSheet = true
                            }
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        tonalElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp)
                            .alpha(handleAlpha)
                            .size(48.dp)
                            .testTag("sandbox_floating_control_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Sandbox Controls",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Minimal Web-App-Only Controls Sheet
                if (showControlsSheet) {
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    ModalBottomSheet(
                        onDismissRequest = {
                            showControlsSheet = false
                            interactionTick++
                        },
                        sheetState = sheetState,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp)
                                .padding(bottom = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Identity & live isolation badge
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ShieldGreen.copy(alpha = 0.14f),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Shield,
                                            contentDescription = null,
                                            tint = ShieldGreen,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = appName,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = UrlFormatter.displayHost(currentUrl),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Process & Memory Diagnostics Pill
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "${ProcessSlotAllocator.slotLabel(initialSlot)} · OS PID ${Process.myPid()}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = ShieldGreen
                                    )
                                    Text(
                                        text = buildString {
                                            append("3P cookies OFF · File access OFF · ")
                                            if (profileIsolationActive) append("Profile isolated · ")
                                            append("$blockedCount trackers blocked")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Quick Action Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        showControlsSheet = false
                                        webViewRef?.reload()
                                    },
                                    modifier = Modifier.weight(1f).testTag("sandbox_reload_button")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Reload")
                                }
                                OutlinedButton(
                                    onClick = {
                                        showControlsSheet = false
                                        val browserIntent = Intent(this@SandboxedWebActivity, MainActivity::class.java).apply {
                                            action = Intent.ACTION_VIEW
                                            data = Uri.parse(currentUrl)
                                            putExtra("open_url", currentUrl)
                                        }
                                        startActivity(browserIntent)
                                    },
                                    modifier = Modifier.weight(1f).testTag("sandbox_open_browser_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Browser")
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            SandboxToggleRow(
                                icon = Icons.Default.DesktopMac,
                                label = "Desktop Site Mode",
                                subtitle = "Load desktop layout for this app",
                                checked = desktopMode,
                                onCheckedChange = {
                                    desktopMode = it
                                    persistUpdate { app -> app.copy(desktopModeDefault = it) }
                                }
                            )
                            SandboxToggleRow(
                                icon = Icons.Default.Block,
                                label = "Ad & Tracker Blocker",
                                subtitle = "Block known ad/telemetry hosts",
                                checked = adBlockEnabled,
                                onCheckedChange = {
                                    adBlockEnabled = it
                                    persistUpdate { app -> app.copy(adBlock = it) }
                                }
                            )
                            SandboxToggleRow(
                                icon = Icons.Default.Lock,
                                label = "Strict Origin Lock",
                                subtitle = "Prompt before leaving ${UrlFormatter.displayHost(originHostExtra)}",
                                checked = originLockEnabled,
                                onCheckedChange = {
                                    originLockEnabled = it
                                    persistUpdate { app -> app.copy(originLockEnabled = it) }
                                }
                            )
                            SandboxToggleRow(
                                icon = Icons.Default.Code,
                                label = "Allow JavaScript",
                                subtitle = "Turn off for static reading & extra lockdown",
                                checked = jsEnabled,
                                onCheckedChange = { jsEnabled = it }
                            )
                            SandboxToggleRow(
                                icon = Icons.Default.Screenshot,
                                label = "Block Screenshots & Preview",
                                subtitle = "Hide sensitive sessions from Recents switcher",
                                checked = blockScreenshots,
                                onCheckedChange = { enabled ->
                                    blockScreenshots = enabled
                                    if (enabled) {
                                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                                    } else {
                                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                                    }
                                }
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = "ACCESS WALL (OFF BY DEFAULT)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SandboxToggleRow(
                                icon = Icons.Default.CameraAlt,
                                label = "Camera Access",
                                subtitle = "Only allow when you need scanning/calls",
                                checked = allowCamera,
                                onCheckedChange = {
                                    allowCamera = it
                                    persistUpdate { app -> app.copy(allowCamera = it) }
                                }
                            )
                            SandboxToggleRow(
                                icon = Icons.Default.Mic,
                                label = "Microphone Access",
                                subtitle = "Keep blocked for non-voice web apps",
                                checked = allowMic,
                                onCheckedChange = {
                                    allowMic = it
                                    persistUpdate { app -> app.copy(allowMicrophone = it) }
                                }
                            )
                            SandboxToggleRow(
                                icon = Icons.Default.LocationOn,
                                label = "Location Access",
                                subtitle = "Prevent silent geolocation tracking",
                                checked = allowLocation,
                                onCheckedChange = {
                                    allowLocation = it
                                    persistUpdate { app -> app.copy(allowLocation = it) }
                                }
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showWipeConfirm = true },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    modifier = Modifier.weight(1f).testTag("sandbox_wipe_button")
                                ) {
                                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Wipe Data")
                                }
                                Button(
                                    onClick = { finish() },
                                    modifier = Modifier.weight(1f).testTag("sandbox_exit_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Exit App")
                                }
                            }
                        }
                    }
                }

                // Wipe Confirmation
                if (showWipeConfirm) {
                    AlertDialog(
                        onDismissRequest = { showWipeConfirm = false },
                        title = { Text("Wipe $appName Data?") },
                        text = {
                            Text("Clears cookies, cache, storage, and login sessions for this sandboxed app only. Other apps and your main browser stay untouched.")
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showWipeConfirm = false
                                    showControlsSheet = false
                                    wipeAppData(reloadAfter = true)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("Wipe & Reload")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") }
                        }
                    )
                }

                // Origin Lock Confirmation Dialog
                pendingExternalUrl?.let { externalUrl ->
                    AlertDialog(
                        onDismissRequest = { pendingExternalUrl = null },
                        icon = { Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        title = { Text("External Domain Blocked") },
                        text = {
                            Text(
                                "Origin Lock stopped navigation outside ${UrlFormatter.displayHost(originHostExtra)}:\n\n$externalUrl",
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        confirmButton = {
                            Button(onClick = {
                                pendingExternalUrl = null
                                val intent = Intent(this@SandboxedWebActivity, MainActivity::class.java).apply {
                                    action = Intent.ACTION_VIEW
                                    data = Uri.parse(externalUrl)
                                    putExtra("open_url", externalUrl)
                                }
                                startActivity(intent)
                            }) {
                                Text("Open in Browser")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingExternalUrl = null }) { Text("Stay Sandboxed") }
                        }
                    )
                }

                // SSL Certificate Warning Dialog
                pendingSslWarningUrl?.let { failingUrl ->
                    AlertDialog(
                        onDismissRequest = { pendingSslWarningUrl = null },
                        icon = { Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        title = { Text("Untrusted Certificate Blocked") },
                        text = {
                            Text(
                                "WebLite blocked an insecure TLS connection to:\n\n${UrlFormatter.displayHost(failingUrl)}\n\nContinuing is disabled to protect your session.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        confirmButton = {
                            Button(onClick = { pendingSslWarningUrl = null }) { Text("Close") }
                        }
                    )
                }

                // External URL Scheme Confirmation Dialog
                pendingSchemeUrl?.let { schemeUrl ->
                    AlertDialog(
                        onDismissRequest = { pendingSchemeUrl = null },
                        title = { Text("Open External App?") },
                        text = {
                            Text("This site wants to open an external link:\n\n$schemeUrl", style = MaterialTheme.typography.bodySmall)
                        },
                        confirmButton = {
                            Button(onClick = {
                                pendingSchemeUrl = null
                                val safeIntent = SecurityGuard.sanitizeExternalIntent(schemeUrl, packageName)
                                if (safeIntent == null) {
                                    Toast.makeText(this@SandboxedWebActivity, "Blocked unsafe external link", Toast.LENGTH_SHORT).show()
                                } else {
                                    try {
                                        startActivity(safeIntent)
                                    } catch (_: Exception) {
                                        Toast.makeText(this@SandboxedWebActivity, "No app available to handle this link", Toast.LENGTH_SHORT).show()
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
        }
    }

    override fun onDestroy() {
        activeWebView?.stopLoading()
        activeWebView?.destroy()
        activeWebView = null
        super.onDestroy()
    }

    companion object {
        const val MOBILE_UA = "Mozilla/5.0 (Linux; Android 13; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        const val DESKTOP_UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

        fun handleSafeDownload(
            context: Context,
            downloadUrl: String,
            userAgent: String?,
            contentDisposition: String?,
            mimetype: String?,
            cookieManager: CookieManager? = null,
            skipCookies: Boolean = false
        ) {
            if (!SecurityGuard.isSafeHttpUrl(downloadUrl)) {
                Toast.makeText(context, "Blocked unsafe download link", Toast.LENGTH_SHORT).show()
                return
            }
            try {
                val uri = Uri.parse(downloadUrl)
                val request = DownloadManager.Request(uri)
                if (!mimetype.isNullOrBlank()) request.setMimeType(mimetype)
                if (!skipCookies) {
                    val cookies = (cookieManager ?: CookieManager.getInstance()).getCookie(downloadUrl)
                    if (!cookies.isNullOrBlank()) request.addRequestHeader("cookie", cookies)
                }
                if (!userAgent.isNullOrBlank()) request.addRequestHeader("User-Agent", userAgent)
                val guessed = URLUtil.guessFileName(downloadUrl, contentDisposition, mimetype)
                val fileName = SecurityGuard.sanitizeDownloadFileName(guessed)
                request.setTitle(fileName)
                request.setDescription("Downloading via WebLite")
                request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(request)
                Toast.makeText(context, "Downloading $fileName", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(context, "Unable to download file", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
private fun SandboxToggleRow(
    icon: ImageVector,
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

// 10 Dedicated OS process container subclasses + 1 overflow ProfileStore container
class SandboxSlot0Activity : SandboxedWebActivity()
class SandboxSlot1Activity : SandboxedWebActivity()
class SandboxSlot2Activity : SandboxedWebActivity()
class SandboxSlot3Activity : SandboxedWebActivity()
class SandboxSlot4Activity : SandboxedWebActivity()
class SandboxSlot5Activity : SandboxedWebActivity()
class SandboxSlot6Activity : SandboxedWebActivity()
class SandboxSlot7Activity : SandboxedWebActivity()
class SandboxSlot8Activity : SandboxedWebActivity()
class SandboxSlot9Activity : SandboxedWebActivity()
class SandboxOverflowActivity : SandboxedWebActivity()
