package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.View
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.graphics.Color
import com.example.core.AppBackupManager
import com.example.core.AppLinkRouter
import com.example.core.NetworkPrivacyManager
import com.example.core.ReaderModeExtractor
import com.example.core.SandboxLauncher
import com.example.core.SecurityGuard
import com.example.core.SecurityLevel
import com.example.core.WebViewRuntimeGuard
import com.example.data.SandboxedAppEntity
import com.example.ui.AppScreen
import com.example.ui.BrowserViewModel
import com.example.ui.components.InstallSandboxRequest
import com.example.ui.components.parsePageTintColor
import com.example.ui.theme.CuratedPalette
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemeSurfaceStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WebLiteDeepRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `start page shows centered url bar hides bottom dock and opens apps tools and theme studio`() {
        composeTestRule.waitForIdle()

        // Centered start page search input & quiet bottom hub icons are visible
        composeTestRule.onNodeWithTag("start_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("start_manage_apps_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("start_tools_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("start_theme_studio_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("start_settings_button").assertIsDisplayed()

        // Browsing bottom bar must NOT appear on start page
        composeTestRule.onNodeWithTag("open_menu_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("url_display_field").assertDoesNotExist()

        // Initially clean canvas: no weblite/Private tab labels and mode pills stay hidden until search is clicked
        composeTestRule.onNodeWithText("weblite").assertDoesNotExist()
        composeTestRule.onNodeWithText("Private tab").assertDoesNotExist()
        composeTestRule.onNodeWithTag("start_secret_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("start_incognito_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("start_isolate_button").assertDoesNotExist()

        // Clicking search bar reveals Secret, Incognito, and Isolate pills
        composeTestRule.onNodeWithTag("start_search_input").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("start_secret_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("start_incognito_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("start_isolate_button").assertIsDisplayed()

        // Selecting a mode updates the search capsule state & placeholder cleanly without headers
        composeTestRule.onNodeWithTag("start_secret_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Search zero-trace secret or URL").assertIsDisplayed()

        composeTestRule.onNodeWithTag("start_incognito_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Search incognito or enter URL").assertIsDisplayed()

        composeTestRule.onNodeWithTag("start_search_input").performTextInput("example.com")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("start_search_clear").assertIsDisplayed()
        composeTestRule.onNodeWithTag("start_search_go").assertIsDisplayed()

        // Clear text & verify Settings still hides duplicate theme section
        composeTestRule.onNodeWithTag("start_search_clear").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_open_theme_studio").assertDoesNotExist()
    }

    @Test
    fun `settings screen hides duplicate theme section while theme studio opens cleanly`() {
        composeTestRule.waitForIdle()

        // Navigate to Settings via start hub
        composeTestRule.onNodeWithTag("start_settings_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("setting_https_only").assertIsDisplayed()
        composeTestRule.onNodeWithTag("setting_vpn_enabled").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("setting_dns_enabled").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("setting_vpn_enabled").performClick()
        composeTestRule.onNodeWithTag("setting_dns_enabled").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("test_doh_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_open_theme_studio").assertDoesNotExist()
        composeTestRule.onNodeWithTag("theme_chip_light").assertDoesNotExist()

        // Return to Start Page and open Theme Studio
        composeTestRule.onNodeWithTag("settings_back_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("start_theme_studio_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("theme_mode_dark").assertIsDisplayed()
        composeTestRule.onNodeWithTag("surface_style_glass").assertIsDisplayed()
        composeTestRule.onNodeWithTag("curated_palette_saga_sage").assertIsDisplayed()
        composeTestRule.onNodeWithTag("theme_studio_reset").performClick()
        composeTestRule.onNodeWithTag("theme_studio_close").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun `apps and tools bottom sheets open smoothly from start hub`() {
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("start_manage_apps_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("start_install_app_tile").assertIsDisplayed()
        composeTestRule.onNodeWithText("Open full apps manager").performClick()
        composeTestRule.waitForIdle()

        // Apps manager screen opened; return via back button
        composeTestRule.onNodeWithTag("drawer_back_button").performClick()
        composeTestRule.waitForIdle()

        // Open Tools sheet
        composeTestRule.onNodeWithTag("start_tools_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("start_open_files_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("start_bookmarks_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("start_tabs_button").assertIsDisplayed()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `viewmodel tab lifecycle bookmarks theme studio and sandbox apps work end to end`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = BrowserViewModel(app)

        // Fresh launch starts on start page
        assertEquals(1, vm.tabs.value.size)
        assertTrue(vm.tabs.value.first().isStartPage)

        // Navigate upgrades HTTP to HTTPS when httpsOnly is enabled
        vm.navigateActiveTab("http://example.org/docs")
        assertEquals("https://example.org/docs", vm.tabs.value.first().url)

        // Open private tab and switch tabs cyclically
        vm.openNewTab(isIncognito = true)
        assertEquals(2, vm.tabs.value.size)
        val tab2Id = vm.activeTabId.value
        vm.switchTabRelative(-1)
        assertTrue(vm.activeTabId.value != tab2Id)
        vm.switchTabRelative(1)
        assertEquals(tab2Id, vm.activeTabId.value)

        // Closing all tabs leaves a clean start page
        vm.closeTab(tab2Id)
        vm.closeTab(vm.tabs.value.first().id)
        assertEquals(1, vm.tabs.value.size)
        assertTrue(vm.tabs.value.first().isStartPage)

        // Reset to fresh tab
        vm.openNewTab("https://wikipedia.org")
        vm.setScreen(AppScreen.SETTINGS)
        vm.resetToFreshTab()
        assertEquals(AppScreen.BROWSER, vm.currentScreen.value)
        assertEquals(1, vm.tabs.value.size)
        assertTrue(vm.tabs.value.first().isStartPage)

        // Theme Studio updates & resets
        vm.setThemeMode(ThemeMode.DARK)
        vm.setCuratedPalette(CuratedPalette.EUCALYPTUS)
        vm.setSurfaceStyle(ThemeSurfaceStyle.GLASS)
        assertEquals(ThemeMode.DARK, vm.themeConfig.value.themeMode)
        assertEquals(CuratedPalette.EUCALYPTUS, vm.themeConfig.value.matchedPalette)
        assertEquals(ThemeSurfaceStyle.GLASS, vm.themeConfig.value.surfaceStyle)
        vm.resetThemeStudio()
        assertEquals(ThemeMode.SYSTEM, vm.themeConfig.value.themeMode)
        assertEquals(CuratedPalette.SAGA_SAGE, vm.themeConfig.value.matchedPalette)

        // Install, inspect, and remove sandboxed app via Room
        val req = InstallSandboxRequest(
            name = "DeepTestApp",
            url = "https://notes.example.org",
            emoji = "📝",
            colorHex = "#4F7A65",
            iconPath = null,
            adBlock = true,
            desktopDefault = false,
            originLock = true,
            allowCam = false,
            allowMic = false,
            allowLoc = false,
            allowFiles = true,
            securityLevel = SecurityLevel.STRICT.id,
            themeModeOverride = "DARK",
            blockScreenshots = true,
            immersiveFullscreen = false,
            biometricLockEnabled = true,
            autoWipeOnClose = true,
            dnsOverride = NetworkPrivacyManager.DNS_DISABLED,
            vpnPolicy = NetworkPrivacyManager.VPN_DISABLED,
            pinToHome = false,
            copyCurrentCookiesOnce = false
        )
        vm.installOrUpdateSandboxedApp(req, vm.sandboxedApps.first(), app)
        // Pump main looper & Room IO dispatcher until commit arrives
        var apps = emptyList<SandboxedAppEntity>()
        repeat(40) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            kotlinx.coroutines.delay(50)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            apps = vm.sandboxedApps.first()
            if (apps.any { it.name == "DeepTestApp" }) return@repeat
        }
        val saved = apps.firstOrNull { it.name == "DeepTestApp" }
        assertNotNull("Expected DeepTestApp saved in Room", saved)
        assertTrue(saved!!.biometricLockEnabled)
        assertTrue(saved.autoWipeOnClose)
        assertEquals("DARK", saved.themeModeOverride)
        assertEquals(NetworkPrivacyManager.DNS_DISABLED, saved.dnsOverride)
        assertEquals(NetworkPrivacyManager.VPN_DISABLED, saved.vpnPolicy)

        vm.removeSandboxedApp(saved)
        repeat(40) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            kotlinx.coroutines.delay(50)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            apps = vm.sandboxedApps.first()
            if (apps.none { it.id == saved.id }) return@repeat
        }
        assertTrue(apps.none { it.id == saved.id })
    }

    @Test
    fun `sandbox launcher builds valid dedicated overflow and secret intents`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val slot3App = SandboxedAppEntity(
            id = 42L,
            name = "Mail",
            url = "https://mail.example.com",
            originHost = "mail.example.com",
            iconEmoji = "📧",
            iconColorHex = "#4F7A65",
            processSlot = 3,
            profileKey = "slot_3",
            biometricLockEnabled = true,
            autoWipeOnClose = true,
            customUserAgent = "CustomUA/1.0",
            userScript = "console.log(1);",
            userCss = "body{margin:0}",
            userScriptEnabled = true,
            dnsOverride = NetworkPrivacyManager.DNS_DISABLED,
            vpnPolicy = NetworkPrivacyManager.VPN_DISABLED
        )
        val slotIntent = SandboxLauncher.buildLaunchIntent(context, slot3App)
        assertEquals(SandboxSlot3Activity::class.java.name, slotIntent.component?.className)
        assertTrue(slotIntent.getBooleanExtra(SandboxLauncher.EXTRA_BIOMETRIC_LOCK, false))
        assertTrue(slotIntent.getBooleanExtra(SandboxLauncher.EXTRA_AUTO_WIPE_CLOSE, false))
        assertEquals("CustomUA/1.0", slotIntent.getStringExtra(SandboxLauncher.EXTRA_CUSTOM_UA))
        assertEquals("body{margin:0}", slotIntent.getStringExtra(SandboxLauncher.EXTRA_USER_CSS))
        assertEquals(NetworkPrivacyManager.DNS_DISABLED, slotIntent.getStringExtra(SandboxLauncher.EXTRA_DNS_OVERRIDE))
        assertEquals(NetworkPrivacyManager.VPN_DISABLED, slotIntent.getStringExtra(SandboxLauncher.EXTRA_VPN_POLICY))

        // Per-app DNS & VPN resolution helper checks
        assertEquals(
            NetworkPrivacyManager.DNS_DISABLED,
            NetworkPrivacyManager.resolveEffectiveDns(NetworkPrivacyManager.DNS_DISABLED, true, "cloudflare")
        )
        assertEquals(
            NetworkPrivacyManager.DNS_DISABLED,
            NetworkPrivacyManager.resolveEffectiveDns(NetworkPrivacyManager.POLICY_INHERIT, false, "cloudflare")
        )
        assertEquals(
            "quad9",
            NetworkPrivacyManager.resolveEffectiveDns("quad9", false, "cloudflare")
        )
        assertFalse(NetworkPrivacyManager.isEffectiveVpnEnabled(NetworkPrivacyManager.VPN_DISABLED, true))
        assertTrue(NetworkPrivacyManager.isEffectiveVpnEnabled(NetworkPrivacyManager.VPN_ENABLED, false))
        assertFalse(NetworkPrivacyManager.isEffectiveVpnEnabled(NetworkPrivacyManager.POLICY_INHERIT, false))

        val overflowApp = slot3App.copy(processSlot = SandboxedAppEntity.OVERFLOW_SLOT)
        val overflowIntent = SandboxLauncher.buildLaunchIntent(context, overflowApp)
        assertEquals(SandboxOverflowActivity::class.java.name, overflowIntent.component?.className)

        // Secret sessions launch into SandboxSecretActivity with non-blanking default screenshot flag
        val secretIntent = SandboxLauncher.buildSecretLaunchIntent(context, "javascript:bad()", "Secret Test")
        assertEquals(SandboxSecretActivity::class.java.name, secretIntent.component?.className)
        assertEquals("https://duckduckgo.com", secretIntent.getStringExtra(SandboxLauncher.EXTRA_URL))
        assertFalse(secretIntent.getBooleanExtra(SandboxLauncher.EXTRA_BLOCK_SCREENSHOTS, true))
        assertTrue(secretIntent.getBooleanExtra(SandboxLauncher.EXTRA_SECRET_EPHEMERAL, false))
    }

    @Test
    fun `reader extractor and external intent sanitizer handle edge cases safely`() {
        val quotedFromWebView = "\"{\\\"title\\\":\\\"Sample\\\",\\\"byline\\\":\\\"Jane\\\",\\\"paragraphs\\\":[\\\"First paragraph of article.\\\",\\\"## Subhead\\\"]}\""
        val parsed = ReaderModeExtractor.parseEvaluateResult(quotedFromWebView, "https://news.example.com/1")
        assertNotNull(parsed)
        assertEquals("Sample", parsed!!.title)
        assertEquals("Jane", parsed.byline)
        assertEquals(2, parsed.paragraphs.size)

        assertNull(ReaderModeExtractor.parseEvaluateResult("null", "https://news.example.com/1"))
        assertNull(ReaderModeExtractor.parseEvaluateResult("not json", "https://news.example.com/1"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        assertNull(SecurityGuard.sanitizeExternalIntent("javascript:alert(1)", context.packageName))
        assertNull(SecurityGuard.sanitizeExternalIntent("file:///data/local/tmp/x", context.packageName))
        assertNull(SecurityGuard.sanitizeExternalIntent("content://com.example/db", context.packageName))
        assertNull(
            SecurityGuard.sanitizeExternalIntent(
                "intent://open#Intent;package=${context.packageName};end",
                context.packageName
            )
        )
        val safeMail = SecurityGuard.sanitizeExternalIntent("mailto:help@example.com", context.packageName)
        assertNotNull(safeMail)
        assertEquals(Intent.ACTION_VIEW, safeMail!!.action)
    }

    @Test
    fun `main activity handles shared url intent without crashing`() {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Read this https://kotlinlang.org/docs/home.html")
        }
        val controller = Robolectric.buildActivity(MainActivity::class.java, shareIntent).create().start().resume()
        assertNotNull(controller.get())
        controller.pause().stop().destroy()
    }

    @Test
    fun `hermit app link router backup manager html reader and dynamic dock tint work reliably`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ytApp = SandboxedAppEntity(
            id = 10L,
            name = "YouTube",
            url = "https://www.youtube.com",
            originHost = "www.youtube.com",
            iconEmoji = "📺",
            iconColorHex = "#CC3333",
            processSlot = 0,
            profileKey = "yt_0",
            biometricLockEnabled = true,
            userScript = "console.log('hi');",
            userCss = "body{background:#000}"
        )
        val ghApp = ytApp.copy(
            id = 11L,
            name = "GitHub",
            url = "https://github.com",
            originHost = "github.com",
            processSlot = 1,
            profileKey = "gh_1"
        )
        val apps = listOf(ytApp, ghApp)

        // Exact & subdomain app link routing
        assertEquals(ytApp, AppLinkRouter.findMatchingApp("https://m.youtube.com/watch?v=abc", apps))
        assertEquals(ghApp, AppLinkRouter.findMatchingApp("https://docs.github.com/en/get-started", apps))
        assertNull(AppLinkRouter.findMatchingApp("https://example.org", apps))
        assertNull(AppLinkRouter.findMatchingApp("javascript:alert(1)", apps))

        val deepIntent = SandboxLauncher.buildLaunchIntent(context, ghApp, overrideUrl = "https://github.com/kotlin/kotlinx")
        assertEquals("https://github.com/kotlin/kotlinx", deepIntent.getStringExtra(SandboxLauncher.EXTRA_URL))

        // Backup export & sanitized import
        val exported = AppBackupManager.exportToJson(apps)
        val imported = AppBackupManager.importFromJson(exported).getOrThrow()
        assertEquals(2, imported.size)
        assertEquals("YouTube", imported[0].name)
        assertTrue(imported[0].biometricLockEnabled)
        assertEquals("console.log('hi');", imported[0].userScript)

        val poisonedJson = """{"format":"weblite_apps_backup","version":1,"apps":[{"name":"Bad","url":"javascript:evil()"},{"name":"Wiki","url":"https://wikipedia.org"}]}"""
        val filtered = AppBackupManager.importFromJson(poisonedJson).getOrThrow()
        assertEquals(1, filtered.size)
        assertEquals("https://wikipedia.org", filtered[0].url)

        // HTML Share-to-Reader extraction strips boilerplate & preserves headings/body
        val sampleHtml = """
            <html>
              <head>
                <title>Fallback</title>
                <meta property="og:title" content="Kotlin &amp; Compose Guide" />
                <meta name="author" content="Alex" />
                <script>alert('bad')</script>
              </head>
              <body>
                <nav>Skip menu item that should not appear in article body</nav>
                <article>
                  <h2>Getting Started</h2>
                  <p>Modern Android UI relies on declarative state and unidirectional data flow across screens.</p>
                </article>
              </body>
            </html>
        """.trimIndent()
        val extracted = ReaderModeExtractor.extractFromHtml(sampleHtml, "https://kotlinlang.org/guide")
        assertNotNull(extracted)
        assertEquals("Kotlin & Compose Guide", extracted!!.title)
        assertEquals("Alex", extracted.byline)
        assertTrue(extracted.paragraphs.any { it == "## Getting Started" })
        assertTrue(extracted.paragraphs.none { it.contains("Skip menu") })

        // Dynamic dock color parsing
        assertEquals(Color(0x1F, 0x23, 0x28), parsePageTintColor("\"{\\\"tc\\\":\\\"#1f2328\\\",\\\"b\\\":\\\"\\\"}\""))
        assertEquals(Color(25, 40, 60), parsePageTintColor("\"{\\\"tc\\\":\\\"\\\",\\\"b\\\":\\\"rgb(25, 40, 60)\\\"}\""))
        assertNull(parsePageTintColor("\"{\\\"tc\\\":\\\"\\\",\\\"b\\\":\\\"rgba(0, 0, 0, 0)\\\"}\""))

        // WebViewRuntimeGuard avoids LAYER_TYPE_HARDWARE and auto-enables software raster on headless emulators
        assertEquals(
            View.LAYER_TYPE_SOFTWARE,
            WebViewRuntimeGuard.resolveLayerType(
                explicitSoftwarePreference = false,
                crashFallbackActive = false,
                isEmulator = true,
                hasRenderNode = false
            )
        )
        assertEquals(
            View.LAYER_TYPE_NONE,
            WebViewRuntimeGuard.resolveLayerType(
                explicitSoftwarePreference = false,
                crashFallbackActive = false,
                isEmulator = false,
                hasRenderNode = false
            )
        )
    }
}
