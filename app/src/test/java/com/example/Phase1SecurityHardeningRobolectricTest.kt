package com.example

import android.app.Application
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.core.IncognitoBindResult
import com.example.core.IncognitoIsolationManager
import com.example.core.IncognitoProfileAdapter
import com.example.core.ManifestMetadataFetcher
import com.example.core.SecretSessionCleaner
import com.example.ui.TabItem
import com.example.ui.components.BrowserWebViewHost
import com.example.ui.components.WebViewPool
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase1SecurityHardeningRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `incognito fails closed when multi-profile is unsupported without touching global CookieManager`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val webView = WebView(context)
        val adapter = object : IncognitoProfileAdapter {
            override fun isMultiProfileSupported(): Boolean = false
            override fun bindProfile(webView: WebView, profileName: String): Pair<CookieManager, WebStorage?> {
                error("Should never attempt bindProfile when unsupported")
            }
            override fun wipeAndDeleteProfile(profileName: String) {}
        }

        val result = IncognitoIsolationManager.bindStrictIncognito(webView, "tab_1", adapter)
        assertTrue(result is IncognitoBindResult.Unavailable)
        runCatching { webView.destroy() }
    }

    @Test
    fun `incognito fails closed and cleans up when profile creation throws`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val webView = WebView(context)
        val wiped = mutableListOf<String>()
        val adapter = object : IncognitoProfileAdapter {
            override fun isMultiProfileSupported(): Boolean = true
            override fun bindProfile(webView: WebView, profileName: String): Pair<CookieManager, WebStorage?> {
                throw IllegalStateException("ProfileStore failed")
            }
            override fun wipeAndDeleteProfile(profileName: String) {
                wiped.add(profileName)
            }
        }

        val result = IncognitoIsolationManager.bindStrictIncognito(webView, "tab_err", adapter)
        assertTrue(result is IncognitoBindResult.Unavailable)
        assertEquals(listOf("incognito_tab_err"), wiped)
        runCatching { webView.destroy() }
    }

    @Test
    fun `incognito isolation binds isolated CookieManager and wipes profile on close and destroyAll`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val webView = WebView(context)
        val isolatedCm = CookieManager.getInstance()
        val wipedProfiles = mutableListOf<String>()
        val adapter = object : IncognitoProfileAdapter {
            override fun isMultiProfileSupported(): Boolean = true
            override fun bindProfile(webView: WebView, profileName: String): Pair<CookieManager, WebStorage?> {
                return isolatedCm to null
            }
            override fun wipeAndDeleteProfile(profileName: String) {
                wipedProfiles.add(profileName)
            }
        }

        val result = IncognitoIsolationManager.bindStrictIncognito(webView, "tab-abc", adapter)
        assertTrue(result is IncognitoBindResult.Isolated)
        val isolated = result as IncognitoBindResult.Isolated
        assertEquals("incognito_tab_abc", isolated.profileName)

        val pool = WebViewPool(incognitoAdapter = adapter)
        pool.getOrCreate("tab-abc") { webView }
        pool.registerIncognitoProfile("tab-abc", isolated.profileName)
        pool.pruneClosedTabs(emptySet())
        assertEquals(listOf("incognito_tab_abc"), wipedProfiles)
        assertNull(pool.getIncognitoProfile("tab-abc"))

        val secondView = WebView(context)
        pool.getOrCreate("tab-2") { secondView }
        pool.registerIncognitoProfile("tab-2", "incognito_tab_2")
        pool.destroyAll()
        assertTrue(wipedProfiles.contains("incognito_tab_2"))
    }

    @Test
    fun `incognito unavailable UI card offers Secret session fallback and close tab`() {
        var secretUrl: String? = null
        var closedTabId: String? = null
        val incognitoTab = TabItem(
            id = "priv_1",
            url = "https://example.org",
            title = "Example",
            isIncognito = true
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                BrowserWebViewHost(
                    tabs = listOf(incognitoTab),
                    activeTab = incognitoTab,
                    pool = WebViewPool(),
                    adBlockEnabled = true,
                    httpsOnlyMode = true,
                    desktopModeEnabled = false,
                    forceDarkWeb = false,
                    softwareRendering = true,
                    onPageStarted = { _, _, _, _, _ -> },
                    onPageFinished = { _, _, _, _, _ -> },
                    onProgressChanged = { _, _, _, _ -> },
                    onBlockedCountChanged = {},
                    onExternalSchemeRequest = {},
                    onSslErrorDetected = {},
                    onFileChooserRequest = { _, _ -> false },
                    onOpenInSecretSession = { url -> secretUrl = url },
                    onCloseTab = { id -> closedTabId = id }
                )
            }
        }

        // Robolectric's WebViewFeature.MULTI_PROFILE is unsupported, so fail-closed card renders
        composeTestRule.onNodeWithTag("incognito_isolation_unavailable_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("incognito_open_secret_button").performClick()
        assertEquals("https://example.org", secretUrl)
        composeTestRule.onNodeWithTag("incognito_close_tab_button").performClick()
        assertEquals("priv_1", closedTabId)
    }

    @Test
    fun `secret session cleaner matches only secret dirs and sweeps abandoned data without harming sandbox slots`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataRoot = context.dataDir ?: context.filesDir.parentFile!!

        // Strictly classify directory names
        assertTrue(SecretSessionCleaner.isSecretDirectoryName("app_webview_sandbox_secret"))
        assertTrue(SecretSessionCleaner.isSecretDirectoryName("app_webview_sandbox_secret_1700000_42"))
        assertTrue(SecretSessionCleaner.isSecretDirectoryName("sandbox_secret_1700000_42"))
        assertFalse(SecretSessionCleaner.isSecretDirectoryName("app_webview_sandbox_slot_0"))
        assertFalse(SecretSessionCleaner.isSecretDirectoryName("app_webview_sandbox_overflow"))
        assertFalse(SecretSessionCleaner.isSecretDirectoryName("app_webview"))
        assertFalse(SecretSessionCleaner.isSecretDirectoryName("databases"))

        val staleSecretDir = File(dataRoot, "app_webview_sandbox_secret_1000_1").apply { mkdirs() }
        File(staleSecretDir, "Cookies").writeText("stale-secret-cookie")

        val activeSuffix = "sandbox_secret_2000_2"
        val activeSecretDir = File(dataRoot, "app_webview_$activeSuffix").apply { mkdirs() }
        File(activeSecretDir, "Cookies").writeText("active-secret-cookie")

        val regularSandboxDir = File(dataRoot, "app_webview_sandbox_slot_0").apply { mkdirs() }
        File(regularSandboxDir, "Cookies").writeText("regular-app-cookie")

        val staleCacheDir = File(context.cacheDir, "sandbox_secret_1000_1").apply { mkdirs() }
        File(staleCacheDir, "cache.bin").writeText("cached")

        val cleaned = SecretSessionCleaner.cleanupAbandonedSecretDirectories(context, keepSuffix = activeSuffix)
        assertTrue(cleaned >= 2)
        assertFalse("Stale crashed Secret directory must be deleted", staleSecretDir.exists())
        assertFalse("Stale Secret cache directory must be deleted", staleCacheDir.exists())
        assertTrue("Active Secret directory must remain until session finishes", activeSecretDir.exists())
        assertTrue("Regular isolated app slot 0 must never be deleted", regularSandboxDir.exists())

        // Sweep after Secret process dies deletes even the remaining activeSuffix directory
        val sweptDead = SecretSessionCleaner.sweepIfSecretProcessDead(context)
        assertTrue(sweptDead >= 1)
        assertFalse(activeSecretDir.exists())
        assertTrue("Regular isolated app slot 0 must still be preserved", regularSandboxDir.exists())
        regularSandboxDir.deleteRecursively()
    }

    @Test
    fun `manifest fetcher enforces bounded streams content types and bitmap dimensions`() {
        // Strict rejection when exceeding maxBytes
        val oversized = ByteArray(1025) { 65 }
        val rejected = ManifestMetadataFetcher.readBoundedStream(
            ByteArrayInputStream(oversized),
            maxBytes = 1024,
            rejectIfExceeded = true
        )
        assertNull(rejected)

        // Bounded truncation for HTML head scraping
        val capped = ManifestMetadataFetcher.readBoundedStream(
            ByteArrayInputStream(oversized),
            maxBytes = 512,
            rejectIfExceeded = false
        )
        assertNotNull(capped)
        assertEquals(512, capped!!.size)

        // Content-Type validation
        assertTrue(ManifestMetadataFetcher.isAllowedHtmlContentType("text/html; charset=UTF-8"))
        assertTrue(ManifestMetadataFetcher.isAllowedHtmlContentType("application/xhtml+xml"))
        assertFalse(ManifestMetadataFetcher.isAllowedHtmlContentType("application/octet-stream"))
        assertFalse(ManifestMetadataFetcher.isAllowedHtmlContentType("video/mp4"))
        assertFalse(ManifestMetadataFetcher.isAllowedHtmlContentType(null))

        assertTrue(ManifestMetadataFetcher.isAllowedManifestContentType("application/manifest+json; charset=utf-8"))
        assertTrue(ManifestMetadataFetcher.isAllowedManifestContentType("application/json"))
        assertFalse(ManifestMetadataFetcher.isAllowedManifestContentType("text/html"))

        assertTrue(ManifestMetadataFetcher.isAllowedImageContentType("image/png"))
        assertTrue(ManifestMetadataFetcher.isAllowedImageContentType("image/x-icon"))
        assertFalse(ManifestMetadataFetcher.isAllowedImageContentType("image/svg+xml"))
        assertFalse(ManifestMetadataFetcher.isAllowedImageContentType("application/pdf"))

        // Malformed / non-image / truncated bytes fail cleanly without crashing
        assertNull(ManifestMetadataFetcher.decodeBoundedBitmap(byteArrayOf(1, 2, 3, 4)))
        assertNull(
            ManifestMetadataFetcher.decodeBoundedBitmap(
                byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            )
        )
        assertFalse(ManifestMetadataFetcher.isValidImageDimensions(0, 100))
        assertFalse(ManifestMetadataFetcher.isValidImageDimensions(5000, 5000))
        assertTrue(ManifestMetadataFetcher.isValidImageDimensions(512, 512))

        // Valid complete 64x64 PNG decodes cleanly
        val bufferedImage = java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        val pngOut = ByteArrayOutputStream()
        javax.imageio.ImageIO.write(bufferedImage, "png", pngOut)
        val realPngBytes = pngOut.toByteArray()
        assertTrue(ManifestMetadataFetcher.hasKnownImageSignature(realPngBytes))
        val decoded = ManifestMetadataFetcher.decodeBoundedBitmap(realPngBytes)
        assertNotNull(decoded)
        assertEquals(64, decoded!!.width)
        decoded.recycle()
    }

    @Test
    fun `multiple simultaneous secret sessions have independent suffixes and do not cross-wipe`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataRoot = context.dataDir ?: context.filesDir.parentFile!!

        val suffix1 = SecretSessionCleaner.generateSessionSuffix("session_A_uuid")
        val suffix2 = SecretSessionCleaner.generateSessionSuffix("session_B_uuid")

        val dir1 = File(dataRoot, "app_webview_$suffix1").apply { mkdirs() }
        File(dir1, "Cookies").writeText("cookie-A")

        val dir2 = File(dataRoot, "app_webview_$suffix2").apply { mkdirs() }
        File(dir2, "Cookies").writeText("cookie-B")

        assertTrue(dir1.exists())
        assertTrue(dir2.exists())

        val cleaned = SecretSessionCleaner.cleanupAbandonedSecretDirectories(context, keepSuffixes = setOf(suffix1))
        assertTrue(cleaned >= 1)
        assertTrue("Session A directory must be preserved", dir1.exists())
        assertFalse("Session B directory must be cleaned up", dir2.exists())

        dir1.deleteRecursively()
    }

    @Test
    fun `mobile user agent strips wv and Version markers while preserving Chromium version`() {
        val rawWebViewUa =
            "Mozilla/5.0 (Linux; Android 15; Pixel 9 Build/AP3A; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/133.0.6943.49 Mobile Safari/537.36"
        val cleaned = SandboxedWebActivity.buildCleanMobileUserAgent(rawWebViewUa)

        assertFalse("Cleaned UA must not contain '; wv' token", cleaned.contains("; wv"))
        assertFalse("Cleaned UA must not contain 'Version/4.0' token", cleaned.contains("Version/4.0"))
        assertTrue("Cleaned UA must preserve Chromium version", cleaned.contains("Chrome/133.0.6943.49"))
        assertEquals(
            cleaned,
            SandboxedWebActivity.resolveEffectiveUa(rawWebViewUa, desktopMode = false, customUserAgent = "")
        )
        assertEquals(
            SandboxedWebActivity.DESKTOP_UA,
            SandboxedWebActivity.resolveEffectiveUa(rawWebViewUa, desktopMode = true, customUserAgent = "")
        )
        assertEquals(
            "CustomUA/1.0",
            SandboxedWebActivity.resolveEffectiveUa(rawWebViewUa, desktopMode = false, customUserAgent = "CustomUA/1.0")
        )
        assertEquals(
            SandboxedWebActivity.MOBILE_UA,
            SandboxedWebActivity.buildCleanMobileUserAgent("")
        )
    }

    @Test
    fun `backdrop filter compatibility script targets global rules in software mode and dialogs in hardware mode`() {
        val swJs = com.example.core.WebViewRuntimeGuard.buildBackdropCompatJs(useSoftwareLayer = true)
        val hwJs = com.example.core.WebViewRuntimeGuard.buildBackdropCompatJs(useSoftwareLayer = false)

        assertTrue(swJs.contains("weblite-backdrop-compat"))
        assertTrue(swJs.contains("*, *::before, *::after"))
        assertTrue(swJs.contains("backdrop-filter: none !important"))

        assertTrue(hwJs.contains("weblite-backdrop-compat"))
        assertTrue(hwJs.contains("[role=dialog]"))
        assertTrue(hwJs.contains("[class*=backdrop-blur]"))
        assertTrue(hwJs.contains(".app-modal"))
        assertFalse(hwJs.contains("*, *::before, *::after"))
    }
}
