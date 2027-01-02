package com.example

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Process
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DesktopMac
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.webkit.ProfileStore
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.core.AdBlocker
import com.example.core.BiometricLockHelper
import com.example.core.NetworkPrivacyManager
import com.example.core.OriginPermissionStore
import com.example.core.ProcessSlotAllocator
import com.example.core.ReaderArticle
import com.example.core.ReaderModeExtractor
import com.example.core.SandboxLauncher
import com.example.core.SecretIsolationMode
import com.example.core.SecretSessionCleaner
import com.example.core.SecurityGuard
import com.example.core.SecurityLevel
import com.example.core.ShareUtils
import com.example.core.SitePermissionManager
import com.example.core.SiteSecurityConfig
import com.example.core.UrlFormatter
import com.example.core.UserAgentPresets
import com.example.core.UserScriptPresets
import com.example.core.WebSitePermission
import com.example.core.WebViewRuntimeGuard
import com.example.data.BrowserDatabase
import com.example.data.BrowserRepository
import com.example.data.SandboxedAppEntity
import com.example.ui.components.DocumentViewerDialog
import com.example.ui.components.FindInPageBar
import com.example.ui.components.ReaderModeDialog
import com.example.ui.components.UserscriptEditorDialog
import com.example.ui.theme.AccentPalette
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.SagaSagePrimaryHex
import com.example.ui.theme.SagaSageSecondaryHex
import com.example.ui.theme.ShieldGreen
import com.example.ui.theme.ThemeConfig
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemeSurfaceStyle
import com.example.ui.theme.normalizeHex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import kotlin.math.roundToInt

/**
 * Isolated full-screen container for sandboxed web apps and zero-trace secret sessions.
 * Handles status bar, camera cutout, and bottom navigation bar insets cleanly via WindowInsets.safeDrawing,
 * with an optional Immersive Full-Screen mode that hides system bars until edge-swiped.
 */
open class SandboxedWebActivity : FragmentActivity() {
    private data class PendingSitePermissionPrompt(
        val origin: String,
        val requestedPermissions: List<WebSitePermission>,
        val unsupportedResources: List<String> = emptyList(),
        val webPermissionRequest: PermissionRequest? = null,
        val geoCallback: GeolocationPermissions.Callback? = null
    )

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var activeWebView: WebView? = null
    private var isSecretSession: Boolean = false
    private var secretSessionId: String = ""
    private var activeSecretMode: SecretIsolationMode = SecretIsolationMode.SINGLE_SESSION_FALLBACK
    private var activeProfileKey: String = ""
    private var usingMultiProfile: Boolean = false
    private var shouldAutoWipeOnClose: Boolean = false
    private var biometricLockedFlag: Boolean = false
    private var skipNextRelock: Boolean = false
    private var onBackgroundLock: (() -> Unit)? = null

    @OptIn(ExperimentalMaterial3Api::class)
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialSlot = intent?.getIntExtra(SandboxLauncher.EXTRA_SLOT, SandboxedAppEntity.OVERFLOW_SLOT)
            ?: SandboxedAppEntity.OVERFLOW_SLOT
        isSecretSession = intent?.getBooleanExtra(SandboxLauncher.EXTRA_SECRET_EPHEMERAL, false) == true ||
            initialSlot == SandboxedAppEntity.SECRET_SLOT
        secretSessionId = intent?.getStringExtra(SandboxLauncher.EXTRA_SECRET_SESSION_ID)?.takeIf { it.isNotBlank() }
            ?: java.util.UUID.randomUUID().toString()
        val activeSecretCount = if (isSecretSession) {
            SecretSessionCleaner.registerActiveSession(secretSessionId)
        } else 0
        val dataSuffix = if (isSecretSession) {
            SecretSessionCleaner.generateSessionSuffix(secretSessionId)
        } else {
            ProcessSlotAllocator.slotDataSuffix(initialSlot)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val effectiveSuffix = try {
                WebView.setDataDirectorySuffix(dataSuffix)
                dataSuffix
            } catch (_: IllegalStateException) {
                // Android permits setDataDirectorySuffix only once per process; record/keep existing
                SecretSessionCleaner.getProcessDataSuffix() ?: dataSuffix
            }
            if (isSecretSession) {
                SecretSessionCleaner.recordProcessDataSuffix(effectiveSuffix)
            }
        }

        val multiProfileSupported = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        if (isSecretSession) {
            activeSecretMode = SecretSessionCleaner.resolveIsolationMode(
                isMultiProfileSupported = multiProfileSupported,
                activeSessionCount = activeSecretCount
            )
        }

        val appId = if (isSecretSession) -1L else (intent?.getLongExtra(SandboxLauncher.EXTRA_APP_ID, -1L) ?: -1L)
        val appName = intent?.getStringExtra(SandboxLauncher.EXTRA_APP_NAME)
            ?: if (isSecretSession) "Secret Session" else "Sandboxed App"
        val rawTargetUrl = intent?.getStringExtra(SandboxLauncher.EXTRA_URL)
            ?: intent?.data?.toString()
            ?: "https://duckduckgo.com"
        val targetUrl = if (SecurityGuard.isSafeHttpUrl(rawTargetUrl)) rawTargetUrl else "https://duckduckgo.com"
        val originHostExtra = intent?.getStringExtra(SandboxLauncher.EXTRA_ORIGIN_HOST)
            ?.takeIf { it.isNotBlank() }
            ?: UrlFormatter.extractHost(targetUrl)
        val profileKeyExtra = intent?.getStringExtra(SandboxLauncher.EXTRA_PROFILE_KEY)
            ?.takeIf { it.isNotBlank() }
            ?: if (isSecretSession) SecretSessionCleaner.secretProfileNameForSession(secretSessionId)
            else "overflow_${originHostExtra.replace(Regex("[^a-zA-Z0-9_]"), "_")}"
        activeProfileKey = profileKeyExtra

        val initialAdBlock = intent?.getBooleanExtra(SandboxLauncher.EXTRA_AD_BLOCK, true) ?: true
        val initialDesktop = intent?.getBooleanExtra(SandboxLauncher.EXTRA_DESKTOP_MODE, false) ?: false
        val initialOriginLock = intent?.getBooleanExtra(SandboxLauncher.EXTRA_ORIGIN_LOCK, !isSecretSession) ?: !isSecretSession
        val initialCam = if (isSecretSession) false else (intent?.getBooleanExtra(SandboxLauncher.EXTRA_ALLOW_CAMERA, false) ?: false)
        val initialMic = if (isSecretSession) false else (intent?.getBooleanExtra(SandboxLauncher.EXTRA_ALLOW_MIC, false) ?: false)
        val initialLoc = if (isSecretSession) false else (intent?.getBooleanExtra(SandboxLauncher.EXTRA_ALLOW_LOCATION, false) ?: false)
        val initialFiles = if (isSecretSession) false else (intent?.getBooleanExtra(SandboxLauncher.EXTRA_ALLOW_FILE_UPLOADS, true) ?: true)
        val initialJs = intent?.getBooleanExtra(SandboxLauncher.EXTRA_ALLOW_JS, true) ?: true
        val initialPopups = if (isSecretSession) false else (intent?.getBooleanExtra(SandboxLauncher.EXTRA_ALLOW_POPUPS, false) ?: false)
        val initial3pCookies = if (isSecretSession) false else (intent?.getBooleanExtra(SandboxLauncher.EXTRA_ALLOW_3P_COOKIES, false) ?: false)
        val initialImages = intent?.getBooleanExtra(SandboxLauncher.EXTRA_LOAD_IMAGES, true) ?: true
        val initialAutoPlay = intent?.getBooleanExtra(SandboxLauncher.EXTRA_AUTOPLAY_MEDIA, false) ?: false
        val initialZoom = intent?.getIntExtra(SandboxLauncher.EXTRA_TEXT_ZOOM, 100) ?: 100
        val initialThemeOverride = intent?.getStringExtra(SandboxLauncher.EXTRA_THEME_OVERRIDE) ?: "INHERIT"
        val initialBlockScreenshots = intent?.getBooleanExtra(SandboxLauncher.EXTRA_BLOCK_SCREENSHOTS, false) ?: false
        val initialImmersive = intent?.getBooleanExtra(SandboxLauncher.EXTRA_IMMERSIVE_FULLSCREEN, false) ?: false
        val initialBiometricLock = !isSecretSession && (intent?.getBooleanExtra(SandboxLauncher.EXTRA_BIOMETRIC_LOCK, false) ?: false)
        val initialAutoWipe = isSecretSession || (intent?.getBooleanExtra(SandboxLauncher.EXTRA_AUTO_WIPE_CLOSE, false) ?: false)
        val initialCustomUa = intent?.getStringExtra(SandboxLauncher.EXTRA_CUSTOM_UA).orEmpty()
        val initialUserScript = if (isSecretSession) "" else intent?.getStringExtra(SandboxLauncher.EXTRA_USER_SCRIPT).orEmpty()
        val initialUserCss = if (isSecretSession) "" else intent?.getStringExtra(SandboxLauncher.EXTRA_USER_CSS).orEmpty()
        val initialUserScriptEnabled = !isSecretSession && (intent?.getBooleanExtra(SandboxLauncher.EXTRA_USER_SCRIPT_ENABLED, true) ?: true)
        val initialDnsOverride = intent?.getStringExtra(SandboxLauncher.EXTRA_DNS_OVERRIDE) ?: NetworkPrivacyManager.POLICY_INHERIT
        val initialVpnPolicy = intent?.getStringExtra(SandboxLauncher.EXTRA_VPN_POLICY) ?: NetworkPrivacyManager.POLICY_INHERIT
        val initialMainDnsEnabled = intent?.getBooleanExtra(SandboxLauncher.EXTRA_MAIN_DNS_ENABLED, true) ?: true
        val initialMainVpnEnabled = intent?.getBooleanExtra(SandboxLauncher.EXTRA_MAIN_VPN_ENABLED, true) ?: true
        shouldAutoWipeOnClose = initialAutoWipe
        biometricLockedFlag = initialBiometricLock
        val forceSoftware = intent?.getBooleanExtra(SandboxLauncher.EXTRA_FORCE_SOFTWARE, false) ?: false
        val needsWipeOnStart = isSecretSession || (intent?.getBooleanExtra(SandboxLauncher.EXTRA_NEEDS_WIPE, false) ?: false)
        val oneTimeSeedCookies = if (isSecretSession) null else intent?.getStringExtra(SandboxLauncher.EXTRA_SEED_COOKIES)
        // Consume one-time seed extra immediately so it never replays on configuration change
        intent?.removeExtra(SandboxLauncher.EXTRA_SEED_COOKIES)

        if (initialBlockScreenshots) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        applyImmersiveMode(initialImmersive)

        val repo = BrowserRepository(BrowserDatabase.getDatabase(applicationContext).browserDao())

        @Suppress("DEPRECATION")
        setTaskDescription(ActivityManager.TaskDescription(if (isSecretSession) "Secret Session" else appName))

        if (!isSecretSession && appId > 0L) {
            lifecycleScope.launch { repo.touchSandboxedApp(appId) }
        }

        setContent {
            val fileChooserLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                val callback = filePathCallback
                filePathCallback = null
                if (callback != null) {
                    val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
                    callback.onReceiveValue(uris)
                }
            }
            var baseThemeConfig by remember { mutableStateOf(ThemeConfig()) }
            var themeOverride by remember { mutableStateOf(initialThemeOverride) }
            var mainDnsEnabled by remember { mutableStateOf(initialMainDnsEnabled) }
            var mainVpnEnabled by remember { mutableStateOf(initialMainVpnEnabled) }
            var mainDohResolverId by remember { mutableStateOf(NetworkPrivacyManager.resolvers.first().id) }
            var forceDarkWeb by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                val loadedMode = ThemeMode.fromValue(repo.getSetting("theme_mode", ThemeMode.SYSTEM.name))
                val legacyPalette = AccentPalette.fromValue(repo.getSetting("accent_palette", AccentPalette.SAGE.name)).toCurated()
                val primaryHex = normalizeHex(repo.getSetting("theme_primary_hex", legacyPalette.primaryHex), SagaSagePrimaryHex)
                val secondaryHex = normalizeHex(repo.getSetting("theme_secondary_hex", legacyPalette.secondaryHex), SagaSageSecondaryHex)
                val surfaceStyle = ThemeSurfaceStyle.fromValue(repo.getSetting("theme_surface_style", ThemeSurfaceStyle.SOLID.name))
                val tintBg = repo.getSetting("theme_tint_bg", "true").toBoolean()
                val amoled = repo.getSetting("theme_amoled_black", (loadedMode == ThemeMode.AMOLED_DARK).toString()).toBoolean()
                mainDnsEnabled = repo.getSetting("dns_enabled", "true").toBoolean()
                mainVpnEnabled = repo.getSetting("vpn_enabled", "true").toBoolean()
                mainDohResolverId = repo.getSetting("doh_resolver_id", NetworkPrivacyManager.resolvers.first().id)
                forceDarkWeb = repo.getSetting("dark_mode", "false").toBoolean()
                baseThemeConfig = ThemeConfig(
                    themeMode = if (loadedMode == ThemeMode.AMOLED_DARK) ThemeMode.DARK else loadedMode,
                    surfaceStyle = surfaceStyle,
                    primaryHex = primaryHex,
                    secondaryHex = secondaryHex,
                    tintBackground = tintBg,
                    amoledBlack = amoled
                )
            }

            val effectiveThemeMode = if (themeOverride == "INHERIT") baseThemeConfig.themeMode else ThemeMode.fromValue(themeOverride)
            val effectiveThemeConfig = baseThemeConfig.copy(
                themeMode = if (effectiveThemeMode == ThemeMode.AMOLED_DARK) ThemeMode.DARK else effectiveThemeMode,
                amoledBlack = if (effectiveThemeMode == ThemeMode.AMOLED_DARK) true
                else if (themeOverride == "INHERIT") baseThemeConfig.amoledBlack else false
            )

            MyApplicationTheme(themeConfig = effectiveThemeConfig) {
                val scope = rememberCoroutineScope()
                var currentUrl by remember { mutableStateOf(targetUrl) }
                var progress by remember { mutableIntStateOf(0) }
                var desktopMode by remember { mutableStateOf(initialDesktop) }
                var immersiveFullscreen by remember { mutableStateOf(initialImmersive) }
                var textZoomPercent by remember { mutableIntStateOf(initialZoom) }

                var adBlockEnabled by remember { mutableStateOf(initialAdBlock) }
                var originLockEnabled by remember { mutableStateOf(initialOriginLock) }
                var allowCamera by remember { mutableStateOf(initialCam) }
                var allowMic by remember { mutableStateOf(initialMic) }
                var allowLocation by remember { mutableStateOf(initialLoc) }
                var allowFileUploads by remember { mutableStateOf(initialFiles) }
                var allowJs by remember { mutableStateOf(initialJs) }
                var allowPopups by remember { mutableStateOf(initialPopups) }
                var allow3pCookies by remember { mutableStateOf(initial3pCookies) }
                var loadImages by remember { mutableStateOf(initialImages) }
                var autoPlayMedia by remember { mutableStateOf(initialAutoPlay) }
                var blockScreenshots by remember { mutableStateOf(initialBlockScreenshots) }
                var biometricLockEnabled by remember { mutableStateOf(initialBiometricLock) }
                var isUnlocked by remember { mutableStateOf(!initialBiometricLock) }
                var lockError by remember { mutableStateOf<String?>(null) }
                var autoWipeOnClose by remember { mutableStateOf(initialAutoWipe) }
                var customUserAgent by remember { mutableStateOf(initialCustomUa) }
                var userScript by remember { mutableStateOf(initialUserScript) }
                var userCss by remember { mutableStateOf(initialUserCss) }
                var userScriptEnabled by remember { mutableStateOf(initialUserScriptEnabled) }
                var dnsOverride by remember { mutableStateOf(initialDnsOverride) }
                var vpnPolicy by remember { mutableStateOf(initialVpnPolicy) }
                var showVpnDisabledNotice by remember { mutableStateOf(false) }

                val effectiveDnsId = NetworkPrivacyManager.resolveEffectiveDns(dnsOverride, mainDnsEnabled, mainDohResolverId)
                val effectiveVpnAllowed = NetworkPrivacyManager.isEffectiveVpnEnabled(vpnPolicy, mainVpnEnabled)

                LaunchedEffect(effectiveVpnAllowed) {
                    if (!effectiveVpnAllowed) {
                        val nm = NetworkPrivacyManager(this@SandboxedWebActivity)
                        if (nm.checkVpnActiveNow()) {
                            showVpnDisabledNotice = true
                        }
                    } else {
                        showVpnDisabledNotice = false
                    }
                }

                var showControlsSheet by remember { mutableStateOf(false) }
                var showAdvancedPermissions by remember { mutableStateOf(false) }
                var showWipeConfirm by remember { mutableStateOf(false) }
                var showUserscriptDialog by remember { mutableStateOf(false) }
                var showDocViewer by remember { mutableStateOf(false) }
                var readerArticle by remember { mutableStateOf<ReaderArticle?>(null) }
                var showFindBar by remember { mutableStateOf(false) }
                var findQuery by remember { mutableStateOf("") }
                var findActiveIndex by remember { mutableIntStateOf(0) }
                var findTotalMatches by remember { mutableIntStateOf(0) }
                var pendingExternalUrl by remember { mutableStateOf<String?>(null) }
                var pendingSchemeUrl by remember { mutableStateOf<String?>(null) }
                var pendingSslWarningUrl by remember { mutableStateOf<String?>(null) }
                var pendingPermissionPrompt by remember { mutableStateOf<PendingSitePermissionPrompt?>(null) }
                var awaitingRuntimePermissionPrompt by remember { mutableStateOf<PendingSitePermissionPrompt?>(null) }
                var showPermissionSettingsDialog by remember { mutableStateOf(false) }
                var originGrantsVersion by remember { mutableIntStateOf(0) }
                var blockedSecretConcurrent by remember {
                    mutableStateOf(isSecretSession && activeSecretMode == SecretIsolationMode.BLOCKED_CONCURRENT_SESSION)
                }
                var blockedCount by remember { mutableIntStateOf(0) }
                var profileIsolationActive by remember { mutableStateOf(false) }
                var activeProfileName by remember { mutableStateOf<String?>(null) }
                var webViewRef by remember { mutableStateOf<WebView?>(null) }
                var isolatedCookieManager by remember { mutableStateOf<CookieManager?>(null) }
                var lastAppliedUa by remember { mutableStateOf<String?>(null) }
                var pendingPopup by remember { mutableStateOf<com.example.ui.components.PopupWindowRequest?>(null) }

                fun containerAllowedSet(): Set<WebSitePermission> = buildSet {
                    if (SitePermissionManager.isPermissionAllowedInContainer(WebSitePermission.CAMERA, isSecretSession, allowCamera, allowMic, allowLocation)) {
                        add(WebSitePermission.CAMERA)
                    }
                    if (SitePermissionManager.isPermissionAllowedInContainer(WebSitePermission.MICROPHONE, isSecretSession, allowCamera, allowMic, allowLocation)) {
                        add(WebSitePermission.MICROPHONE)
                    }
                    if (SitePermissionManager.isPermissionAllowedInContainer(WebSitePermission.LOCATION, isSecretSession, allowCamera, allowMic, allowLocation)) {
                        add(WebSitePermission.LOCATION)
                    }
                }

                fun finalizePermissionPrompt(prompt: PendingSitePermissionPrompt) {
                    val containerAllowed = containerAllowedSet()
                    val androidGranted = prompt.requestedPermissions.filter { perm ->
                        SitePermissionManager.hasAndroidPermission(this@SandboxedWebActivity, perm)
                    }.toSet()
                    val approvedAndGranted = prompt.requestedPermissions.filter { perm ->
                        perm in androidGranted && perm in containerAllowed
                    }.toSet()

                    if (approvedAndGranted.isNotEmpty()) {
                        OriginPermissionStore.shared.grant(activeProfileKey, prompt.origin, approvedAndGranted)
                        originGrantsVersion++
                    }

                    val webReq = prompt.webPermissionRequest
                    if (webReq != null) {
                        val resourcesToGrant = SitePermissionManager.buildGrantableResources(
                            requestedResources = webReq.resources,
                            originApproved = approvedAndGranted,
                            androidGranted = androidGranted,
                            containerAllowed = containerAllowed
                        )
                        if (resourcesToGrant.isNotEmpty()) {
                            webReq.grant(resourcesToGrant)
                        } else {
                            webReq.deny()
                        }
                    }

                    val geoCb = prompt.geoCallback
                    if (geoCb != null) {
                        val allowGeo = WebSitePermission.LOCATION in approvedAndGranted
                        geoCb.invoke(prompt.origin, allowGeo, false)
                    }

                    val missingAndDenied = prompt.requestedPermissions.any { it !in androidGranted }
                    if (missingAndDenied) {
                        val permanentlyDenied = prompt.requestedPermissions
                            .flatMap { it.androidPermissions }
                            .any { permName ->
                                androidx.core.content.ContextCompat.checkSelfPermission(this@SandboxedWebActivity, permName) !=
                                    android.content.pm.PackageManager.PERMISSION_GRANTED &&
                                    !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(this@SandboxedWebActivity, permName)
                            }
                        if (permanentlyDenied) {
                            showPermissionSettingsDialog = true
                        }
                    }
                }

                val runtimePermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { _ ->
                    val prompt = awaitingRuntimePermissionPrompt
                    awaitingRuntimePermissionPrompt = null
                    skipNextRelock = false
                    if (prompt != null) {
                        finalizePermissionPrompt(prompt)
                    }
                }

                LaunchedEffect(biometricLockEnabled) {
                    biometricLockedFlag = biometricLockEnabled
                    onBackgroundLock = { if (biometricLockEnabled) isUnlocked = false }
                }
                LaunchedEffect(autoWipeOnClose) {
                    shouldAutoWipeOnClose = autoWipeOnClose
                }

                fun triggerBiometricUnlock() {
                    if (!BiometricLockHelper.canAuthenticate(this@SandboxedWebActivity)) {
                        lockError = "No fingerprint or screen lock configured in Android Settings."
                        return
                    }
                    lockError = null
                    BiometricLockHelper.authenticate(
                        activity = this@SandboxedWebActivity,
                        title = "Unlock $appName",
                        subtitle = "Verify to open this isolated app",
                        onSuccess = {
                            lockError = null
                            isUnlocked = true
                        },
                        onError = { err -> lockError = err }
                    )
                }

                LaunchedEffect(isUnlocked, biometricLockEnabled) {
                    if (biometricLockEnabled && !isUnlocked) {
                        triggerBiometricUnlock()
                    }
                }

                val currentConfig = SiteSecurityConfig(
                    adBlock = adBlockEnabled,
                    originLock = originLockEnabled,
                    allowJs = allowJs,
                    allowPopups = allowPopups,
                    allowThirdPartyCookies = allow3pCookies,
                    loadImages = loadImages,
                    autoPlayMedia = autoPlayMedia,
                    allowFileUploads = allowFileUploads,
                    allowCamera = allowCamera,
                    allowMicrophone = allowMic,
                    allowLocation = allowLocation,
                    blockScreenshots = blockScreenshots
                )
                val matchedLevel = SiteSecurityConfig.detectMatchingLevel(currentConfig)

                LaunchedEffect(immersiveFullscreen) {
                    applyImmersiveMode(immersiveFullscreen)
                }

                var rendererCrashed by remember { mutableStateOf(false) }
                var rendererRecoveryAttempts by remember { mutableIntStateOf(0) }
                var useSoftwareFallback by remember {
                    mutableStateOf(
                        WebViewRuntimeGuard.shouldUseSoftwareLayer(
                            explicitSoftwarePreference = forceSoftware,
                            crashFallbackActive = false
                        )
                    )
                }
                var webViewEpoch by remember { mutableIntStateOf(0) }
                var loadErrorMessage by remember { mutableStateOf<String?>(null) }

                // Minimal edge-docked three-dot pill handle matching WebApp screenshot
                var handleActive by remember { mutableStateOf(true) }
                var interactionTick by remember { mutableIntStateOf(0) }
                var snapToRight by remember { mutableStateOf(true) }
                var handleOffsetYFraction by remember { mutableFloatStateOf(0.16f) }
                var isDragging by remember { mutableStateOf(false) }
                var dragOffsetX by remember { mutableFloatStateOf(0f) }

                LaunchedEffect(interactionTick, showControlsSheet, isDragging) {
                    handleActive = true
                    if (!showControlsSheet && !isDragging) {
                        delay(3000L)
                        handleActive = false
                    }
                }
                val handleAlpha by animateFloatAsState(
                    targetValue = if (handleActive || showControlsSheet || isDragging) 0.92f else 0.55f,
                    animationSpec = if (handleActive) spring() else tween(400),
                    label = "floating_handle_alpha"
                )

                fun persistUpdate(mutate: (SandboxedAppEntity) -> SandboxedAppEntity) {
                    if (isSecretSession || appId <= 0L) return
                    scope.launch {
                        repo.getSandboxedAppById(appId)?.let { existing ->
                            repo.updateSandboxedApp(mutate(existing))
                        }
                    }
                }

                fun applySecurityPreset(level: SecurityLevel) {
                    val preset = SiteSecurityConfig.forLevel(level)
                    adBlockEnabled = preset.adBlock
                    originLockEnabled = preset.originLock
                    allowJs = preset.allowJs
                    allowPopups = preset.allowPopups
                    allow3pCookies = preset.allowThirdPartyCookies
                    loadImages = preset.loadImages
                    autoPlayMedia = preset.autoPlayMedia
                    allowFileUploads = preset.allowFileUploads
                    allowCamera = preset.allowCamera
                    allowMic = preset.allowMicrophone
                    allowLocation = preset.allowLocation
                    val effectiveSecure = isSecretSession || preset.blockScreenshots
                    blockScreenshots = effectiveSecure
                    if (effectiveSecure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)

                    persistUpdate { app ->
                        app.copy(
                            securityLevel = level.id,
                            adBlock = preset.adBlock,
                            originLockEnabled = preset.originLock,
                            allowJs = preset.allowJs,
                            allowPopups = preset.allowPopups,
                            allowThirdPartyCookies = preset.allowThirdPartyCookies,
                            loadImages = preset.loadImages,
                            autoPlayMedia = preset.autoPlayMedia,
                            allowFileUploads = preset.allowFileUploads,
                            allowCamera = preset.allowCamera,
                            allowMicrophone = preset.allowMicrophone,
                            allowLocation = preset.allowLocation,
                            blockScreenshots = effectiveSecure
                        )
                    }
                    webViewRef?.reload()
                }

                fun wipeAppData(reloadAfter: Boolean) {
                    val wv = webViewRef ?: return
                    wipeStorageNow(wv, deleteProfile = false)
                    Toast.makeText(
                        this@SandboxedWebActivity,
                        if (isSecretSession) "Secret session data wiped" else "Isolated data wiped for $appName",
                        Toast.LENGTH_SHORT
                    ).show()
                    if (reloadAfter) wv.loadUrl(targetUrl)
                }

                BackHandler {
                    when {
                        showControlsSheet -> showControlsSheet = false
                        webViewRef?.canGoBack() == true -> webViewRef?.goBack()
                        else -> finish()
                    }
                }

                // Hard biometric lock gate: WebView is NOT instantiated or loaded until authenticated
                if (biometricLockEnabled && !isUnlocked) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .windowInsetsPadding(WindowInsets.safeDrawing),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Fingerprint,
                                contentDescription = "Locked",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(56.dp)
                            )
                            Text(text = "$appName is locked", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = lockError ?: "Authenticate to access this isolated container.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (lockError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { triggerBiometricUnlock() },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.testTag("sandbox_unlock_button")
                            ) {
                                Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Unlock")
                            }
                            TextButton(onClick = { finish() }) { Text("Close") }
                        }
                    }
                    return@MyApplicationTheme
                }

                // Fail-closed gate when WebView lacks MULTI_PROFILE and another Secret session is active
                if (blockedSecretConcurrent) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(32.dp)
                            .testTag("secret_concurrent_blocked_card"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VisibilityOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "Secret session already active",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "This device's WebView version does not support isolated multi-profile Secret windows. Close the existing Secret session first so cookies are never shared.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { finish() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("secret_concurrent_close_button")
                            ) {
                                Text("Close")
                            }
                        }
                    }
                    return@MyApplicationTheme
                }

                // When immersive is OFF, WindowInsets.safeDrawing handles status bar, cutout, and bottom nav bar cleanly.
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .then(if (immersiveFullscreen) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing))
                ) {
                    val density = LocalDensity.current
                    val maxWidthPx = with(density) { maxWidth.toPx() }
                    val maxHeightPx = with(density) { maxHeight.toPx() }
                    val handleSizePx = with(density) { 48.dp.toPx() }
                    val edgePadPx = with(density) { 6.dp.toPx() }

                    if (rendererCrashed) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                .padding(32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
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
                                text = "This container's web renderer stopped unexpectedly. Reload safely to continue.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            Button(
                                shape = RoundedCornerShape(12.dp),
                                onClick = {
                                    useSoftwareFallback = true
                                    rendererCrashed = false
                                    webViewEpoch++
                                }
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Reload safely")
                            }
                        }
                    } else {
                    androidx.compose.runtime.key(webViewEpoch) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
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
                                    if (useSoftwareFallback) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_NONE,
                                    null
                                )
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
                                }

                                if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                                    try {
                                        val profile = ProfileStore.getInstance().getOrCreateProfile(profileKeyExtra)
                                        WebViewCompat.setProfile(this, profile.name)
                                        profile.cookieManager.setAcceptCookie(true)
                                        profile.cookieManager.setAcceptThirdPartyCookies(this, allow3pCookies)
                                        isolatedCookieManager = profile.cookieManager
                                        activeProfileName = profile.name
                                        profileIsolationActive = true
                                        usingMultiProfile = true
                                    } catch (_: Exception) {
                                        activeProfileName = null
                                        profileIsolationActive = false
                                        usingMultiProfile = false
                                    }
                                }

                                if (!profileIsolationActive) {
                                    if (isSecretSession && SecretSessionCleaner.getActiveSessionCount() > 1) {
                                        // Fail closed: never share global CookieManager with another active Secret session
                                        runCatching { stopLoading() }
                                        runCatching { destroy() }
                                        blockedSecretConcurrent = true
                                        return@apply
                                    }
                                    val cm = CookieManager.getInstance()
                                    cm.setAcceptCookie(true)
                                    cm.setAcceptThirdPartyCookies(this, allow3pCookies)
                                    isolatedCookieManager = cm
                                }

                                if (needsWipeOnStart) {
                                    wipeStorageNow(this, deleteProfile = false)
                                    if (!isSecretSession && appId > 0L) {
                                        lifecycleScope.launch { repo.markAppNeedsWipe(appId, false) }
                                    }
                                }

                                // Optional one-time single-domain login handoff from main browser
                                if (!oneTimeSeedCookies.isNullOrBlank()) {
                                    val cm = isolatedCookieManager ?: CookieManager.getInstance()
                                    oneTimeSeedCookies.split(";").forEach { cookiePair ->
                                        val trimmed = cookiePair.trim()
                                        if (trimmed.contains("=")) {
                                            cm.setCookie(targetUrl, trimmed)
                                        }
                                    }
                                    cm.flush()
                                }

                                settings.apply {
                                    javaScriptEnabled = allowJs
                                    domStorageEnabled = !isSecretSession
                                    @Suppress("DEPRECATION")
                                    databaseEnabled = !isSecretSession
                                    @Suppress("DEPRECATION")
                                    saveFormData = !isSecretSession
                                    loadWithOverviewMode = true
                                    useWideViewPort = true
                                    builtInZoomControls = true
                                    displayZoomControls = false
                                    setSupportZoom(true)
                                    loadsImagesAutomatically = loadImages
                                    mediaPlaybackRequiresUserGesture = !autoPlayMedia
                                    textZoom = textZoomPercent
                                    cacheMode = if (isSecretSession) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    javaScriptCanOpenWindowsAutomatically = allowPopups
                                    setSupportMultipleWindows(allowPopups)
                                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                    setGeolocationEnabled(allowLocation && !isSecretSession)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        safeBrowsingEnabled = true
                                    }
                                    if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                                        WebSettingsCompat.setAlgorithmicDarkeningAllowed(this, forceDarkWeb)
                                    }
                                }

                                val defaultUa = runCatching { WebSettings.getDefaultUserAgent(ctx) }.getOrDefault(MOBILE_UA)
                                val effectiveUa = resolveEffectiveUa(defaultUa, desktopMode, customUserAgent)
                                if (customUserAgent.isNotBlank()) {
                                    settings.userAgentString = customUserAgent
                                } else {
                                    applyDesktopMode(this, desktopMode)
                                }
                                lastAppliedUa = effectiveUa

                                setDownloadListener { downloadUrl, userAgent, contentDisposition, mimetype, _ ->
                                    if (!allowFileUploads) {
                                        Toast.makeText(ctx, "Files & downloads are disabled", Toast.LENGTH_SHORT).show()
                                    } else {
                                        handleSafeDownload(
                                            context = ctx,
                                            downloadUrl = downloadUrl,
                                            userAgent = userAgent,
                                            contentDisposition = contentDisposition,
                                            mimetype = mimetype,
                                            cookieManager = isolatedCookieManager,
                                            skipCookies = isSecretSession,
                                            appSubfolder = if (isSecretSession) null else appName
                                        )
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                        val reqUrl = request?.url?.toString() ?: return false
                                        if (!reqUrl.startsWith("http://", ignoreCase = true) &&
                                            !reqUrl.startsWith("https://", ignoreCase = true)
                                        ) {
                                            pendingSchemeUrl = reqUrl
                                            return true
                                        }
                                        if (request.isForMainFrame && originLockEnabled &&
                                            !UrlFormatter.isSameOriginOrSubdomain(originHostExtra, reqUrl)
                                        ) {
                                            pendingExternalUrl = reqUrl
                                            return true
                                        }
                                        return false
                                    }

                                    override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                                        handler?.cancel()
                                        pendingSslWarningUrl = error?.url ?: currentUrl
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        super.onPageStarted(view, url, favicon)
                                        loadErrorMessage = null
                                        if (url != null) currentUrl = url
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        super.onReceivedError(view, request, error)
                                        if (request?.isForMainFrame == true) {
                                            val desc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                                error?.description?.toString().orEmpty()
                                            } else ""
                                            loadErrorMessage = desc.ifBlank { "Check your connection and try again." }
                                        }
                                    }

                                    override fun onPageCommitVisible(view: WebView?, url: String?) {
                                        super.onPageCommitVisible(view, url)
                                        if (view != null) {
                                            view.evaluateJavascript(
                                                com.example.core.WebViewRuntimeGuard.buildBackdropCompatJs(useSoftwareFallback),
                                                null
                                            )
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        if (url != null) currentUrl = url
                                        if (view != null) {
                                            view.evaluateJavascript(
                                                com.example.core.WebViewRuntimeGuard.buildBackdropCompatJs(useSoftwareFallback),
                                                null
                                            )
                                            if (desktopMode) {
                                                injectDesktopViewport(view)
                                            }
                                            if (!isSecretSession && userScriptEnabled && (userCss.isNotBlank() || userScript.isNotBlank())) {
                                                val payload = UserScriptPresets.buildInjectionScript(userCss, userScript)
                                                if (payload.isNotBlank()) view.evaluateJavascript(payload, null)
                                            }
                                            view.post { view.requestLayout() }
                                        }
                                    }

                                    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                                        if (adBlockEnabled && request != null) {
                                            if (AdBlocker.shouldBlock(request.url?.toString(), request.isForMainFrame)) {
                                                blockedCount = AdBlocker.getBlockedCount()
                                                val mime = if (request.url?.path?.endsWith(".js") == true) {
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
                                        return super.shouldInterceptRequest(view, request)
                                    }

                                    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                                        if (view != null) {
                                            (view.parent as? ViewGroup)?.removeView(view)
                                            runCatching { view.stopLoading() }
                                            runCatching { view.destroy() }
                                        }
                                        activeWebView = null
                                        webViewRef = null
                                        useSoftwareFallback = true
                                        if (rendererRecoveryAttempts < 1) {
                                            rendererRecoveryAttempts++
                                            webViewEpoch++
                                        } else {
                                            rendererCrashed = true
                                        }
                                        return true
                                    }
                                }

                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        super.onProgressChanged(view, newProgress)
                                        progress = newProgress
                                    }

                                    override fun onPermissionRequest(request: PermissionRequest?) {
                                        request ?: return
                                        val mapped = SitePermissionManager.mapRequestedResources(request.resources)
                                        val containerAllowed = containerAllowedSet()
                                        val candidates = mapped.supported.filter { it in containerAllowed }
                                        if (candidates.isEmpty()) {
                                            request.deny()
                                            return
                                        }
                                        val origin = SitePermissionManager.normalizeOrigin(request.origin?.toString())
                                            .ifBlank { SitePermissionManager.normalizeOrigin(currentUrl) }
                                        val alreadyApproved = candidates.filter { perm ->
                                            OriginPermissionStore.shared.isGranted(activeProfileKey, origin, perm)
                                        }.toSet()
                                        val androidGranted = candidates.filter { perm ->
                                            SitePermissionManager.hasAndroidPermission(this@SandboxedWebActivity, perm)
                                        }.toSet()

                                        if (candidates.all { it in alreadyApproved && it in androidGranted }) {
                                            val resourcesToGrant = SitePermissionManager.buildGrantableResources(
                                                requestedResources = request.resources,
                                                originApproved = alreadyApproved,
                                                androidGranted = androidGranted,
                                                containerAllowed = containerAllowed
                                            )
                                            if (resourcesToGrant.isNotEmpty()) request.grant(resourcesToGrant) else request.deny()
                                        } else {
                                            pendingPermissionPrompt?.webPermissionRequest?.deny()
                                            pendingPermissionPrompt?.geoCallback?.invoke(pendingPermissionPrompt?.origin, false, false)
                                            pendingPermissionPrompt = PendingSitePermissionPrompt(
                                                origin = origin,
                                                requestedPermissions = candidates,
                                                unsupportedResources = mapped.unsupportedResources,
                                                webPermissionRequest = request
                                            )
                                        }
                                    }

                                    override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
                                        callback ?: return
                                        val normalizedOrigin = SitePermissionManager.normalizeOrigin(origin)
                                            .ifBlank { SitePermissionManager.normalizeOrigin(currentUrl) }
                                        if (isSecretSession || !allowLocation) {
                                            callback.invoke(origin, false, false)
                                            return
                                        }
                                        val alreadyApproved = OriginPermissionStore.shared.isGranted(
                                            activeProfileKey,
                                            normalizedOrigin,
                                            WebSitePermission.LOCATION
                                        )
                                        val androidGranted = SitePermissionManager.hasAndroidPermission(
                                            this@SandboxedWebActivity,
                                            WebSitePermission.LOCATION
                                        )
                                        if (alreadyApproved && androidGranted) {
                                            // Always pass retain=false so OS permission revocation takes effect immediately
                                            callback.invoke(origin, true, false)
                                        } else {
                                            pendingPermissionPrompt?.webPermissionRequest?.deny()
                                            pendingPermissionPrompt?.geoCallback?.invoke(pendingPermissionPrompt?.origin, false, false)
                                            pendingPermissionPrompt = PendingSitePermissionPrompt(
                                                origin = normalizedOrigin,
                                                requestedPermissions = listOf(WebSitePermission.LOCATION),
                                                geoCallback = callback
                                            )
                                        }
                                    }

                                    override fun onShowFileChooser(
                                        webView: WebView?,
                                        filePathCallback: ValueCallback<Array<Uri>>?,
                                        fileChooserParams: FileChooserParams?
                                    ): Boolean {
                                        if (!allowFileUploads) {
                                            filePathCallback?.onReceiveValue(null)
                                            Toast.makeText(this@SandboxedWebActivity, "Files are OFF in Site Settings", Toast.LENGTH_SHORT).show()
                                            return true
                                        }
                                        this@SandboxedWebActivity.filePathCallback?.onReceiveValue(null)
                                        this@SandboxedWebActivity.filePathCallback = filePathCallback
                                        return try {
                                            val chooserIntent = fileChooserParams?.createIntent()
                                                ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                                    addCategory(Intent.CATEGORY_OPENABLE)
                                                    type = "*/*"
                                                }
                                            skipNextRelock = true
                                            fileChooserLauncher.launch(chooserIntent)
                                            true
                                        } catch (_: Exception) {
                                            this@SandboxedWebActivity.filePathCallback = null
                                            false
                                        }
                                    }
                                    override fun onCreateWindow(
                                        view: WebView?,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: android.os.Message?
                                    ): Boolean {
                                        if (!allowPopups) return false
                                        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                        pendingPopup = com.example.ui.components.PopupWindowRequest(
                                            transport = transport,
                                            resultMsg = resultMsg,
                                            isIncognito = false,
                                            sandboxProfileName = activeProfileName,
                                            isolatedCookieManager = isolatedCookieManager,
                                            isSecretSession = isSecretSession,
                                            allow3pCookies = allow3pCookies,
                                            desktopMode = desktopMode,
                                            forceDark = forceDarkWeb,
                                            softwareRendering = useSoftwareFallback,
                                            isAdBlock = { adBlockEnabled },
                                            onBlocked = { blockedCount = AdBlocker.getBlockedCount() }
                                        )
                                        return true
                                    }
                                }

                                activeWebView = this
                                webViewRef = this
                                loadErrorMessage = null
                                post { loadUrl(targetUrl) }
                            }
                            container.addView(wv)
                            container
                        },
                        update = { container ->
                            val wv = container.getChildAt(0) as? WebView ?: return@AndroidView
                            wv.settings.javaScriptEnabled = allowJs
                            wv.settings.loadsImagesAutomatically = loadImages
                            wv.settings.mediaPlaybackRequiresUserGesture = !autoPlayMedia
                            wv.settings.javaScriptCanOpenWindowsAutomatically = allowPopups
                            wv.settings.setSupportMultipleWindows(allowPopups)
                            wv.settings.textZoom = textZoomPercent
                            wv.settings.setGeolocationEnabled(allowLocation && !isSecretSession)
                            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                                if (WebSettingsCompat.isAlgorithmicDarkeningAllowed(wv.settings) != forceDarkWeb) {
                                    WebSettingsCompat.setAlgorithmicDarkeningAllowed(wv.settings, forceDarkWeb)
                                }
                            }
                            isolatedCookieManager?.setAcceptThirdPartyCookies(wv, allow3pCookies)

                            val defaultUa = runCatching { WebSettings.getDefaultUserAgent(wv.context) }.getOrDefault(MOBILE_UA)
                            val wantUa = resolveEffectiveUa(defaultUa, desktopMode, customUserAgent)
                            if (lastAppliedUa != wantUa) {
                                lastAppliedUa = wantUa
                                if (customUserAgent.isNotBlank()) {
                                    wv.settings.userAgentString = customUserAgent
                                } else {
                                    applyDesktopMode(wv, desktopMode)
                                }
                                wv.reload()
                            }
                        }
                    )
                    }
                    }

                    if (showFindBar) {
                        FindInPageBar(
                            query = findQuery,
                            activeMatchIndex = findActiveIndex,
                            totalMatches = findTotalMatches,
                            onQueryChange = { q ->
                                findQuery = q
                                val wv = webViewRef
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
                            onPrev = { webViewRef?.findNext(false) },
                            onNext = { webViewRef?.findNext(true) },
                            onClose = {
                                showFindBar = false
                                findQuery = ""
                                findActiveIndex = 0
                                findTotalMatches = 0
                                webViewRef?.clearMatches()
                            },
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp)
                        )
                    }

                    if (progress in 1..99) {
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .align(Alignment.TopCenter),
                            color = if (isSecretSession) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                        )
                    }

                    // Edge-docked translucent three-dot pill handle matching WebApp screenshot
                    val flushPadPx = 0f
                    val targetX = if (isDragging) dragOffsetX
                    else if (snapToRight) (maxWidthPx - handleSizePx).coerceAtLeast(0f)
                    else flushPadPx
                    val targetY = (maxHeightPx * handleOffsetYFraction)
                        .coerceIn(edgePadPx, (maxHeightPx - handleSizePx - edgePadPx).coerceAtLeast(edgePadPx))

                    val tabShape = when {
                        isDragging -> RoundedCornerShape(12.dp)
                        snapToRight -> RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp, topEnd = 0.dp, bottomEnd = 0.dp)
                        else -> RoundedCornerShape(topStart = 0.dp, bottomStart = 0.dp, topEnd = 12.dp, bottomEnd = 12.dp)
                    }

                    Box(
                        contentAlignment = when {
                            isDragging -> Alignment.Center
                            snapToRight -> Alignment.CenterEnd
                            else -> Alignment.CenterStart
                        },
                        modifier = Modifier
                            .offset { IntOffset(targetX.roundToInt(), targetY.roundToInt()) }
                            .size(48.dp)
                            .alpha(handleAlpha)
                            .pointerInput(maxWidthPx, maxHeightPx) {
                                detectDragGestures(
                                    onDragStart = {
                                        isDragging = true
                                        dragOffsetX = if (snapToRight) (maxWidthPx - handleSizePx).coerceAtLeast(0f) else flushPadPx
                                    },
                                    onDragEnd = {
                                        snapToRight = dragOffsetX + handleSizePx / 2f >= maxWidthPx / 2f
                                        isDragging = false
                                        interactionTick++
                                    },
                                    onDragCancel = {
                                        isDragging = false
                                        interactionTick++
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetX = (dragOffsetX + dragAmount.x)
                                            .coerceIn(flushPadPx, (maxWidthPx - handleSizePx).coerceAtLeast(0f))
                                        val nextY = (handleOffsetYFraction * maxHeightPx + dragAmount.y)
                                            .coerceIn(edgePadPx, (maxHeightPx - handleSizePx - edgePadPx).coerceAtLeast(edgePadPx))
                                        if (maxHeightPx > 0f) handleOffsetYFraction = nextY / maxHeightPx
                                    }
                                )
                            }
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null
                            ) {
                                interactionTick++
                                showControlsSheet = true
                            }
                            .testTag("sandbox_floating_control_button")
                    ) {
                        Surface(
                            shape = tabShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.78f),
                            shadowElevation = 2.dp,
                            border = BorderStroke(
                                0.5.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .width(22.dp)
                                .height(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = if (isSecretSession) "Secret session menu" else "App menu",
                                    tint = if (isSecretSession) MaterialTheme.colorScheme.tertiary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    // Show friendly retry card if a page fails to load in Secret/Isolated mode
                    loadErrorMessage?.let { errMsg ->
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 32.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Couldn't load page",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = errMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    shape = RoundedCornerShape(24.dp),
                                    onClick = {
                                        loadErrorMessage = null
                                        webViewRef?.loadUrl(currentUrl)
                                    }
                                ) { Text("Retry") }
                            }
                        }
                    }
                }

                // Minimal-by-default Site Settings sheet (advanced permissions collapsed until tapped)
                if (showControlsSheet) {
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    ModalBottomSheet(
                        onDismissRequest = {
                            showControlsSheet = false
                            interactionTick++
                        },
                        sheetState = sheetState,
                        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(
                            alpha = if (effectiveThemeConfig.surfaceStyle == ThemeSurfaceStyle.GLASS) 0.92f else 1f
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 22.dp)
                                .padding(bottom = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Identity + compact PID readout
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (isSecretSession) "Secret session" else appName,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val dnsTag = if (effectiveDnsId == NetworkPrivacyManager.DNS_DISABLED) "dns off" else effectiveDnsId
                                val vpnTag = if (effectiveVpnAllowed) "vpn ok" else "vpn off"
                                Text(
                                    text = "${UrlFormatter.displayHost(currentUrl)} · pid ${Process.myPid()} · $dnsTag · $vpnTag · $blockedCount blocked",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (isSecretSession) MaterialTheme.colorScheme.tertiary else ShieldGreen,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Quick action bar
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    shape = RoundedCornerShape(12.dp),
                                    onClick = { showControlsSheet = false; webViewRef?.reload() },
                                    modifier = Modifier.weight(1f).testTag("sandbox_reload_button")
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Reload")
                                }
                                if (!isSecretSession) {
                                    OutlinedButton(
                                        shape = RoundedCornerShape(12.dp),
                                        onClick = {
                                            showControlsSheet = false
                                            SandboxLauncher.launchSecret(this@SandboxedWebActivity, currentUrl, "$appName (Secret)", forceSoftware)
                                        },
                                        modifier = Modifier.weight(1f).testTag("sandbox_open_secret_button")
                                    ) {
                                        Icon(Icons.Default.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Secret")
                                    }
                                }
                                OutlinedButton(
                                    shape = RoundedCornerShape(12.dp),
                                    onClick = {
                                        showControlsSheet = false
                                        startActivity(
                                            Intent(this@SandboxedWebActivity, MainActivity::class.java).apply {
                                                action = Intent.ACTION_VIEW
                                                data = Uri.parse(currentUrl)
                                                putExtra("open_url", currentUrl)
                                            }
                                        )
                                    },
                                    modifier = Modifier.weight(1f).testTag("sandbox_open_browser_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Browser")
                                }
                            }

                            // Compact tool bar: Find, Reader, PDF, Share, Docs
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SandboxMiniTool(Icons.Default.FindInPage, "Find", Modifier.weight(1f)) {
                                    showControlsSheet = false; showFindBar = true
                                }
                                SandboxMiniTool(Icons.AutoMirrored.Filled.Article, "Reader", Modifier.weight(1f)) {
                                    showControlsSheet = false
                                    webViewRef?.evaluateJavascript(ReaderModeExtractor.extractionJs) { raw ->
                                        val parsed = ReaderModeExtractor.parseEvaluateResult(raw, currentUrl)
                                        if (parsed != null) readerArticle = parsed
                                        else Toast.makeText(this@SandboxedWebActivity, "Reader unavailable", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                SandboxMiniTool(Icons.Default.PictureAsPdf, "PDF", Modifier.weight(1f)) {
                                    showControlsSheet = false
                                    skipNextRelock = true
                                    ShareUtils.printWebViewAsPdf(this@SandboxedWebActivity, webViewRef, appName)
                                }
                                SandboxMiniTool(Icons.Default.Share, "Share", Modifier.weight(1f)) {
                                    showControlsSheet = false
                                    skipNextRelock = true
                                    ShareUtils.shareLink(this@SandboxedWebActivity, appName, currentUrl)
                                }
                                SandboxMiniTool(Icons.Default.FolderOpen, "Docs", Modifier.weight(1f)) {
                                    showControlsSheet = false; showDocViewer = true
                                }
                            }

                            if (!isSecretSession) {
                                OutlinedButton(
                                    shape = RoundedCornerShape(12.dp),
                                    onClick = { showControlsSheet = false; showUserscriptDialog = true },
                                    modifier = Modifier.fillMaxWidth().testTag("sandbox_userscript_button")
                                ) {
                                    Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val hasRules = userCss.isNotBlank() || userScript.isNotBlank()
                                    Text(if (hasRules && userScriptEnabled) "Userscript & CSS (Active)" else "Userscript & CSS")
                                }
                            }

                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            // 1. Security Profile preset switcher
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Security profile", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                    Text(
                                        text = matchedLevel?.label ?: "Custom",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                MinimalSegmentedRow(
                                    options = SecurityLevel.entries.map { it.label },
                                    selectedIndex = matchedLevel?.let { SecurityLevel.entries.indexOf(it) } ?: -1,
                                    onSelect = { idx -> applySecurityPreset(SecurityLevel.entries[idx]) }
                                )
                                Text(
                                    text = matchedLevel?.summary ?: "Customized permissions active",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // 2. Per-App Theme switcher
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("App theme", style = MaterialTheme.typography.labelLarge)
                                val themeOptions = listOf(
                                    "INHERIT" to "Main",
                                    ThemeMode.AMOLED_DARK.name to "AMOLED",
                                    ThemeMode.DARK.name to "Dark",
                                    ThemeMode.LIGHT.name to "Paper",
                                    ThemeMode.SYSTEM.name to "Sys"
                                )
                                MinimalSegmentedRow(
                                    options = themeOptions.map { it.second },
                                    selectedIndex = themeOptions.indexOfFirst { it.first == themeOverride }.coerceAtLeast(0),
                                    onSelect = { idx ->
                                        val next = themeOptions[idx].first
                                        themeOverride = next
                                        persistUpdate { app -> app.copy(themeModeOverride = next) }
                                    }
                                )
                            }

                            // 3. Minimal Display controls
                            Column {
                                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                SandboxSwitchRow(
                                    icon = Icons.Default.DesktopMac,
                                    label = "Desktop mode",
                                    checked = desktopMode,
                                    onCheckedChange = {
                                        desktopMode = it
                                        persistUpdate { app -> app.copy(desktopModeDefault = it) }
                                    }
                                )
                                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                SandboxSwitchRow(
                                    icon = Icons.Default.Fullscreen,
                                    label = "Immersive full-screen",
                                    checked = immersiveFullscreen,
                                    onCheckedChange = {
                                        immersiveFullscreen = it
                                        persistUpdate { app -> app.copy(immersiveFullscreen = it) }
                                    }
                                )
                                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Text size", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    val zooms = listOf(85, 100, 115, 135)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        zooms.forEach { pct ->
                                            val sel = textZoomPercent == pct
                                            Surface(
                                                onClick = {
                                                    textZoomPercent = pct
                                                    persistUpdate { app -> app.copy(textZoomPercent = pct) }
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
                                            ) {
                                                Text(
                                                    text = "$pct%",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                    color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 4. Collapsible fine-grained Site Permissions (minimal by default!)
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { showAdvancedPermissions = !showAdvancedPermissions }
                                    .padding(vertical = 8.dp)
                                    .testTag("sandbox_expand_permissions"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Site permissions", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = if (showAdvancedPermissions) "Hide detailed controls"
                                        else "JS ${if (allowJs) "on" else "off"} · files ${if (allowFileUploads) "on" else "off"} · 3p ${if (allow3pCookies) "on" else "off"}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = if (showAdvancedPermissions) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = if (showAdvancedPermissions) "Collapse" else "Expand",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            AnimatedVisibility(visible = showAdvancedPermissions) {
                                Column {
                                    SandboxSwitchRow(Icons.Default.Block, "Ad & tracker blocker", adBlockEnabled) {
                                        adBlockEnabled = it; persistUpdate { a -> a.copy(adBlock = it) }
                                    }
                                    SandboxSwitchRow(Icons.Default.Lock, "Strict origin lock", originLockEnabled) {
                                        originLockEnabled = it; persistUpdate { a -> a.copy(originLockEnabled = it) }
                                    }
                                    SandboxSwitchRow(Icons.Default.Code, "JavaScript", allowJs) {
                                        allowJs = it; persistUpdate { a -> a.copy(allowJs = it) }
                                    }
                                    SandboxSwitchRow(Icons.Default.Cookie, "Third-party cookies", allow3pCookies) {
                                        allow3pCookies = it; persistUpdate { a -> a.copy(allowThirdPartyCookies = it) }
                                    }
                                    SandboxSwitchRow(Icons.Default.OpenInBrowser, "Pop-ups & redirects", allowPopups) {
                                        allowPopups = it; persistUpdate { a -> a.copy(allowPopups = it) }
                                    }
                                    SandboxSwitchRow(Icons.Default.Image, "Load images", loadImages) {
                                        loadImages = it; persistUpdate { a -> a.copy(loadImages = it) }
                                    }
                                    SandboxSwitchRow(Icons.AutoMirrored.Filled.VolumeUp, "Autoplay media", autoPlayMedia) {
                                        autoPlayMedia = it; persistUpdate { a -> a.copy(autoPlayMedia = it) }
                                    }
                                    SandboxSwitchRow(Icons.Default.FolderOpen, "Files & downloads", allowFileUploads) {
                                        allowFileUploads = it; persistUpdate { a -> a.copy(allowFileUploads = it) }
                                    }
                                    SandboxSwitchRow(Icons.Default.CameraAlt, "Camera", allowCamera) {
                                        allowCamera = it; persistUpdate { a -> a.copy(allowCamera = it) }
                                    }
                                    SandboxSwitchRow(Icons.Default.Mic, "Microphone", allowMic) {
                                        allowMic = it; persistUpdate { a -> a.copy(allowMicrophone = it) }
                                    }
                                    SandboxSwitchRow(Icons.Default.LocationOn, "Location", allowLocation) {
                                        allowLocation = it; persistUpdate { a -> a.copy(allowLocation = it) }
                                    }
                                    val grantedByOrigin = remember(activeProfileKey, originGrantsVersion) {
                                        OriginPermissionStore.shared.getGrantedForContainer(activeProfileKey)
                                    }
                                    if (grantedByOrigin.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Granted website permissions",
                                                style = MaterialTheme.typography.labelLarge,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(
                                                onClick = {
                                                    OriginPermissionStore.shared.revokeAllForContainer(activeProfileKey)
                                                    originGrantsVersion++
                                                },
                                                modifier = Modifier.testTag("revoke_all_origin_permissions")
                                            ) {
                                                Text("Revoke all")
                                            }
                                        }
                                        grantedByOrigin.forEach { (origin, perms) ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(origin, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                                    Text(
                                                        text = perms.joinToString(", ") { it.label },
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                TextButton(
                                                    onClick = {
                                                        OriginPermissionStore.shared.revoke(activeProfileKey, origin)
                                                        originGrantsVersion++
                                                    }
                                                ) {
                                                    Text("Revoke")
                                                }
                                            }
                                        }
                                    }
                                    SandboxSwitchRow(Icons.Default.Screenshot, "Block screenshots (FLAG_SECURE)", blockScreenshots) { enabled ->
                                        blockScreenshots = enabled
                                        if (enabled) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                                        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                                        persistUpdate { a -> a.copy(blockScreenshots = enabled) }
                                    }
                                    if (!isSecretSession) {
                                        SandboxSwitchRow(Icons.Default.Fingerprint, "Biometric / PIN lock", biometricLockEnabled) { enabled ->
                                            if (enabled && !BiometricLockHelper.canAuthenticate(this@SandboxedWebActivity)) {
                                                Toast.makeText(this@SandboxedWebActivity, "Set up a screen lock in Android Settings first", Toast.LENGTH_SHORT).show()
                                            } else {
                                                biometricLockEnabled = enabled
                                                persistUpdate { a -> a.copy(biometricLockEnabled = enabled) }
                                            }
                                        }
                                        SandboxSwitchRow(Icons.Default.DeleteSweep, "Auto-wipe on close", autoWipeOnClose) { enabled ->
                                            autoWipeOnClose = enabled
                                            persistUpdate { a -> a.copy(autoWipeOnClose = enabled) }
                                        }
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text("User-Agent profile", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            MinimalSegmentedRow(
                                                options = UserAgentPresets.presets.map { it.label },
                                                selectedIndex = UserAgentPresets.presets.indexOfFirst { it.value == customUserAgent }.coerceAtLeast(0),
                                                onSelect = { idx ->
                                                    val nextUa = UserAgentPresets.presets[idx].value
                                                    customUserAgent = nextUa
                                                    persistUpdate { a -> a.copy(customUserAgent = nextUa) }
                                                }
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text("Encrypted DNS (DoH)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            val dnsOptions = listOf(
                                                NetworkPrivacyManager.POLICY_INHERIT to "Main",
                                                NetworkPrivacyManager.DNS_DISABLED to "Disable",
                                                "cloudflare" to "1.1.1.1",
                                                "quad9" to "Quad9",
                                                "adguard" to "AdGuard"
                                            )
                                            MinimalSegmentedRow(
                                                options = dnsOptions.map { it.second },
                                                selectedIndex = dnsOptions.indexOfFirst { it.first == dnsOverride }.coerceAtLeast(0),
                                                onSelect = { idx ->
                                                    val next = dnsOptions[idx].first
                                                    dnsOverride = next
                                                    persistUpdate { a -> a.copy(dnsOverride = next) }
                                                }
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text("VPN policy", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            val vpnOptions = listOf(
                                                NetworkPrivacyManager.POLICY_INHERIT to "Main",
                                                NetworkPrivacyManager.VPN_ENABLED to "Allow",
                                                NetworkPrivacyManager.VPN_DISABLED to "Disable"
                                            )
                                            MinimalSegmentedRow(
                                                options = vpnOptions.map { it.second },
                                                selectedIndex = vpnOptions.indexOfFirst { it.first == vpnPolicy }.coerceAtLeast(0),
                                                onSelect = { idx ->
                                                    val next = vpnOptions[idx].first
                                                    vpnPolicy = next
                                                    persistUpdate { a -> a.copy(vpnPolicy = next) }
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    shape = RoundedCornerShape(12.dp),
                                    onClick = { showWipeConfirm = true },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier.weight(1f).testTag("sandbox_wipe_button")
                                ) {
                                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Clear data")
                                }
                                Button(
                                    shape = RoundedCornerShape(12.dp),
                                    onClick = { finish() },
                                    modifier = Modifier.weight(1f).testTag("sandbox_exit_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isSecretSession) "Close & wipe" else "Exit")
                                }
                            }
                        }
                    }
                }

                if (showUserscriptDialog) {
                    UserscriptEditorDialog(
                        appName = appName,
                        initialEnabled = userScriptEnabled,
                        initialCss = userCss,
                        initialJs = userScript,
                        onSave = { en, css, js ->
                            userScriptEnabled = en
                            userCss = css
                            userScript = js
                            persistUpdate { a -> a.copy(userScriptEnabled = en, userCss = css, userScript = js) }
                            showUserscriptDialog = false
                            webViewRef?.reload()
                        },
                        onDismiss = { showUserscriptDialog = false }
                    )
                }

                if (showDocViewer) {
                    DocumentViewerDialog(
                        onBeforeLaunchPicker = { skipNextRelock = true },
                        onDismiss = { showDocViewer = false }
                    )
                }

                readerArticle?.let { article ->
                    ReaderModeDialog(
                        article = article,
                        onSaveAsPdf = {
                            skipNextRelock = true
                            ShareUtils.printWebViewAsPdf(this@SandboxedWebActivity, webViewRef, article.title)
                        },
                        onShare = {
                            skipNextRelock = true
                            ShareUtils.shareLink(this@SandboxedWebActivity, article.title, article.sourceUrl)
                        },
                        onDismiss = { readerArticle = null }
                    )
                }

                pendingPopup?.let { popupRequest ->
                    com.example.ui.components.WebPopupDialog(
                        request = popupRequest,
                        onDismiss = { pendingPopup = null }
                    )
                }

                if (showWipeConfirm) {
                    AlertDialog(
                        onDismissRequest = { showWipeConfirm = false },
                        title = { Text("Clear $appName data?") },
                        text = { Text("Removes cookies, cache, storage, and login sessions for this container only.") },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showWipeConfirm = false
                                    showControlsSheet = false
                                    wipeAppData(reloadAfter = true)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) { Text("Clear") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") }
                        }
                    )
                }

                pendingPermissionPrompt?.let { prompt ->
                    AlertDialog(
                        onDismissRequest = {
                            pendingPermissionPrompt = null
                            prompt.webPermissionRequest?.deny()
                            prompt.geoCallback?.invoke(prompt.origin, false, false)
                        },
                        icon = { Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        title = { Text("Allow site access?") },
                        text = {
                            val labels = prompt.requestedPermissions.joinToString(", ") { it.label }
                            val extra = if (prompt.unsupportedResources.isNotEmpty()) {
                                "\n\nUnsupported requests will remain blocked."
                            } else ""
                            Text(
                                text = "${prompt.origin.ifBlank { "This website" }} is requesting:\n$labels\n\nGrants are scoped to this site and container only.$extra",
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    pendingPermissionPrompt = null
                                    val missingAndroid = prompt.requestedPermissions.filter { perm ->
                                        !SitePermissionManager.hasAndroidPermission(this@SandboxedWebActivity, perm)
                                    }
                                    if (missingAndroid.isNotEmpty()) {
                                        awaitingRuntimePermissionPrompt = prompt
                                        skipNextRelock = true
                                        runtimePermissionLauncher.launch(
                                            SitePermissionManager.requiredAndroidPermissions(missingAndroid)
                                        )
                                    } else {
                                        finalizePermissionPrompt(prompt)
                                    }
                                },
                                modifier = Modifier.testTag("site_permission_allow_button")
                            ) { Text("Allow") }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    pendingPermissionPrompt = null
                                    prompt.webPermissionRequest?.deny()
                                    prompt.geoCallback?.invoke(prompt.origin, false, false)
                                },
                                modifier = Modifier.testTag("site_permission_deny_button")
                            ) { Text("Deny") }
                        }
                    )
                }

                if (showPermissionSettingsDialog) {
                    AlertDialog(
                        onDismissRequest = { showPermissionSettingsDialog = false },
                        icon = { Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
                        title = { Text("Permission blocked in Android") },
                        text = {
                            Text(
                                "To let this site use the requested hardware, enable the permission in Android App Settings.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        confirmButton = {
                            Button(onClick = {
                                showPermissionSettingsDialog = false
                                skipNextRelock = true
                                val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", packageName, null)
                                }
                                runCatching { startActivity(intent) }
                            }) { Text("App Settings") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showPermissionSettingsDialog = false }) { Text("Not now") }
                        }
                    )
                }

                pendingExternalUrl?.let { externalUrl ->
                    AlertDialog(
                        onDismissRequest = { pendingExternalUrl = null },
                        icon = { Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        title = { Text("External domain blocked") },
                        text = { Text("Origin Lock stopped navigation outside ${UrlFormatter.displayHost(originHostExtra)}:\n\n$externalUrl", style = MaterialTheme.typography.bodySmall) },
                        confirmButton = {
                            Button(onClick = {
                                pendingExternalUrl = null
                                startActivity(Intent(this@SandboxedWebActivity, MainActivity::class.java).apply {
                                    action = Intent.ACTION_VIEW
                                    data = Uri.parse(externalUrl)
                                    putExtra("open_url", externalUrl)
                                })
                            }) { Text("Open in browser") }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingExternalUrl = null }) { Text("Stay here") }
                        }
                    )
                }

                pendingSslWarningUrl?.let { failingUrl ->
                    AlertDialog(
                        onDismissRequest = { pendingSslWarningUrl = null },
                        icon = { Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        title = { Text("Untrusted certificate blocked") },
                        text = { Text("Blocked insecure TLS connection to ${UrlFormatter.displayHost(failingUrl)}.", style = MaterialTheme.typography.bodySmall) },
                        confirmButton = {
                            Button(onClick = { pendingSslWarningUrl = null }) { Text("Close") }
                        }
                    )
                }

                pendingSchemeUrl?.let { schemeUrl ->
                    AlertDialog(
                        onDismissRequest = { pendingSchemeUrl = null },
                        title = { Text("Open external app?") },
                        text = { Text(schemeUrl, style = MaterialTheme.typography.bodySmall) },
                        confirmButton = {
                            Button(onClick = {
                                pendingSchemeUrl = null
                                val safeIntent = SecurityGuard.sanitizeExternalIntent(schemeUrl, packageName)
                                if (safeIntent == null) {
                                    Toast.makeText(this@SandboxedWebActivity, "Blocked unsafe link", Toast.LENGTH_SHORT).show()
                                } else {
                                    try { startActivity(safeIntent) }
                                    catch (_: Exception) {
                                        Toast.makeText(this@SandboxedWebActivity, "No app available", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }) { Text("Open") }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingSchemeUrl = null }) { Text("Cancel") }
                        }
                    )
                }

                if (showVpnDisabledNotice) {
                    AlertDialog(
                        onDismissRequest = { showVpnDisabledNotice = false },
                        icon = { Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        title = { Text("Device VPN is active") },
                        text = {
                            Text(
                                "VPN is disabled for $appName, but a system VPN tunnel is currently connected. You can pause it in Android VPN settings or continue anyway.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        confirmButton = {
                            Button(onClick = {
                                showVpnDisabledNotice = false
                                skipNextRelock = true
                                NetworkPrivacyManager(this@SandboxedWebActivity).openSystemVpnSettings()
                            }) { Text("VPN Settings") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showVpnDisabledNotice = false }) { Text("Continue") }
                        }
                    )
                }
            }
        }
    }

    private fun applyImmersiveMode(enabled: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (enabled) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun wipeStorageNow(wv: WebView?, deleteProfile: Boolean) {
        try {
            OriginPermissionStore.shared.revokeAllForContainer(activeProfileKey)
            if (usingMultiProfile && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                val store = ProfileStore.getInstance()
                store.getProfile(activeProfileKey)?.let { profile ->
                    profile.cookieManager.removeAllCookies(null)
                    profile.cookieManager.flush()
                    profile.webStorage.deleteAllData()
                }
                if (deleteProfile) runCatching { store.deleteProfile(activeProfileKey) }
            } else {
                // Only wipe shared process storage when no other Secret session depends on it
                val canWipeProcessStorage = !isSecretSession || SecretSessionCleaner.getActiveSessionCount() <= 1
                if (canWipeProcessStorage) {
                    CookieManager.getInstance().removeSessionCookies(null)
                    CookieManager.getInstance().removeAllCookies(null)
                    CookieManager.getInstance().flush()
                    WebStorage.getInstance().deleteAllData()
                }
            }
            wv?.clearSslPreferences()
            if (!isSecretSession || SecretSessionCleaner.getActiveSessionCount() <= 1) {
                wv?.clearCache(true)
            }
            wv?.clearHistory()
            wv?.clearFormData()
        } catch (_: Exception) { }
    }

    override fun onStop() {
        activeWebView?.onPause()
        if (biometricLockedFlag && !skipNextRelock && !isChangingConfigurations) {
            onBackgroundLock?.invoke()
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        activeWebView?.onResume()
        skipNextRelock = false
    }

    override fun onDestroy() {
        val wv = activeWebView
        if (!isChangingConfigurations && (isSecretSession || shouldAutoWipeOnClose)) {
            wipeStorageNow(wv, deleteProfile = isSecretSession)
        }
        (wv?.parent as? ViewGroup)?.removeView(wv)
        runCatching { wv?.stopLoading() }
        runCatching { wv?.destroy() }
        activeWebView = null
        if (isSecretSession && !isChangingConfigurations) {
            val remaining = SecretSessionCleaner.unregisterActiveSession(secretSessionId)
            if (remaining == 0) {
                SecretSessionCleaner.cleanupAbandonedSecretDirectories(
                    applicationContext,
                    keepSuffixes = emptySet()
                )
            }
        }
        super.onDestroy()
    }

    companion object {
        const val MOBILE_UA = "Mozilla/5.0 (Linux; Android 13; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        const val DESKTOP_UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

        fun buildCleanMobileUserAgent(defaultUa: String): String {
            if (defaultUa.isBlank()) return MOBILE_UA
            return defaultUa
                .replace(Regex(";\\s*wv\\b", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s*Version/\\d+(?:\\.\\d+)*\\s*", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("\\s{2,}"), " ")
                .trim()
                .ifBlank { MOBILE_UA }
        }

        fun resolveEffectiveUa(
            defaultUa: String,
            desktopMode: Boolean,
            customUserAgent: String
        ): String {
            if (customUserAgent.isNotBlank()) return customUserAgent
            return if (desktopMode) DESKTOP_UA else buildCleanMobileUserAgent(defaultUa)
        }

        fun applyDesktopMode(webView: WebView, enabled: Boolean) {
            val defaultUa = runCatching { WebSettings.getDefaultUserAgent(webView.context) }.getOrDefault(MOBILE_UA)
            webView.settings.apply {
                userAgentString = if (enabled) DESKTOP_UA else buildCleanMobileUserAgent(defaultUa)
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = true
                displayZoomControls = false
                setSupportZoom(true)
            }
            if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
                try {
                    val metadata = if (enabled) {
                        UserAgentMetadata.Builder()
                            .setPlatform("Linux")
                            .setMobile(false)
                            .setArchitecture("x86")
                            .setBitness(64)
                            .setModel("")
                            .build()
                    } else {
                        UserAgentMetadata.Builder()
                            .setPlatform("Android")
                            .setMobile(true)
                            .build()
                    }
                    WebSettingsCompat.setUserAgentMetadata(webView.settings, metadata)
                } catch (_: Exception) { }
            }
        }

        fun injectDesktopViewport(webView: WebView) {
            val js = """
                (function() {
                    try {
                        var meta = document.querySelector('meta[name="viewport"]');
                        if (!meta) {
                            meta = document.createElement('meta');
                            meta.name = 'viewport';
                            document.head.appendChild(meta);
                        }
                        meta.setAttribute('content', 'width=1280, initial-scale=0.35, minimum-scale=0.25, maximum-scale=5.0, user-scalable=yes');
                    } catch (e) {}
                })();
            """.trimIndent()
            webView.evaluateJavascript(js, null)
        }

        fun handleSafeDownload(
            context: Context,
            downloadUrl: String,
            userAgent: String?,
            contentDisposition: String?,
            mimetype: String?,
            cookieManager: CookieManager? = null,
            skipCookies: Boolean = false,
            appSubfolder: String? = null
        ) {
            if (!SecurityGuard.isSafeHttpUrl(downloadUrl)) {
                Toast.makeText(context, "Blocked unsafe download link", Toast.LENGTH_SHORT).show()
                return
            }
            try {
                val request = DownloadManager.Request(Uri.parse(downloadUrl))
                if (!mimetype.isNullOrBlank()) request.setMimeType(mimetype)
                if (!skipCookies) {
                    val cookies = (cookieManager ?: CookieManager.getInstance()).getCookie(downloadUrl)
                    if (!cookies.isNullOrBlank()) request.addRequestHeader("cookie", cookies)
                }
                if (!userAgent.isNullOrBlank()) request.addRequestHeader("User-Agent", userAgent)
                val fileName = SecurityGuard.sanitizeDownloadFileName(
                    URLUtil.guessFileName(downloadUrl, contentDisposition, mimetype)
                )
                val destPath = if (!appSubfolder.isNullOrBlank()) {
                    "WebLite/${SecurityGuard.sanitizeDownloadFileName(appSubfolder).take(32)}/$fileName"
                } else "WebLite/$fileName"
                request.setTitle(fileName)
                request.setDescription("Downloading via WebLite")
                request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, destPath)
                (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                Toast.makeText(context, "Saved to Downloads/$destPath", Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Toast.makeText(context, "Unable to download file", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
private fun MinimalSegmentedRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Surface(
                onClick = { onSelect(idx) },
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.background else Color.Transparent,
                modifier = Modifier.weight(1f).height(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 2.dp)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SandboxSwitchRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SandboxMiniTool(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.heightIn(min = 52.dp)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                maxLines = 1,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

// 10 Dedicated OS process slots + 1 overflow ProfileStore container + 1 zero-trace Secret process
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
class SandboxSecretActivity : SandboxedWebActivity()
