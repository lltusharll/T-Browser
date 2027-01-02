package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import com.example.core.DnsEnforcementStatus
import com.example.core.DohProbeResult
import com.example.core.IncognitoProfileAdapter
import com.example.core.NetworkPrivacyManager
import com.example.core.OriginPermissionStore
import com.example.core.PrivateDnsStatus
import com.example.core.SecretIsolationMode
import com.example.core.SecretSessionCleaner
import com.example.core.SitePermissionManager
import com.example.core.VpnStatus
import com.example.core.WebSitePermission
import com.example.ui.components.WebViewPool
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityHardeningPhase2RobolectricTest {

    @Before
    fun setUp() {
        SecretSessionCleaner.clearStateForTest()
    }

    @After
    fun tearDown() {
        SecretSessionCleaner.clearStateForTest()
    }

    @Test
    fun `simultaneous secret sessions isolate profile keys ref-count cleanup and fail closed without multi-profile`() {
        val profileA = SecretSessionCleaner.secretProfileNameForSession("sess-A")
        val profileB = SecretSessionCleaner.secretProfileNameForSession("sess-B")
        assertNotEquals(profileA, profileB)

        assertEquals(1, SecretSessionCleaner.registerActiveSession("sess-A"))
        assertEquals(
            SecretIsolationMode.SINGLE_SESSION_FALLBACK,
            SecretSessionCleaner.resolveIsolationMode(isMultiProfileSupported = false, activeSessionCount = 1)
        )
        assertEquals(
            SecretIsolationMode.PER_SESSION_PROFILE,
            SecretSessionCleaner.resolveIsolationMode(isMultiProfileSupported = true, activeSessionCount = 1)
        )

        assertEquals(2, SecretSessionCleaner.registerActiveSession("sess-B"))
        assertEquals(
            SecretIsolationMode.BLOCKED_CONCURRENT_SESSION,
            SecretSessionCleaner.resolveIsolationMode(isMultiProfileSupported = false, activeSessionCount = 2)
        )
        assertEquals(
            SecretIsolationMode.PER_SESSION_PROFILE,
            SecretSessionCleaner.resolveIsolationMode(isMultiProfileSupported = true, activeSessionCount = 2)
        )

        // Closing A leaves B active
        assertEquals(1, SecretSessionCleaner.unregisterActiveSession("sess-A"))
        assertTrue(SecretSessionCleaner.getActiveSessionIds().contains("sess-B"))
        assertFalse(SecretSessionCleaner.getActiveSessionIds().contains("sess-A"))

        // Closing B drops active count to 0
        assertEquals(0, SecretSessionCleaner.unregisterActiveSession("sess-B"))
        assertTrue(SecretSessionCleaner.getActiveSessionIds().isEmpty())
    }

    @Test
    fun `process suffix is recorded once and dead-process sweep preserves regular sandbox slots`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val dataRoot = context.dataDir ?: context.filesDir.parentFile!!

        val firstSuffix = SecretSessionCleaner.recordProcessDataSuffix("sandbox_secret_first")
        val secondAttempt = SecretSessionCleaner.recordProcessDataSuffix("sandbox_secret_second")
        assertEquals("sandbox_secret_first", firstSuffix)
        assertEquals("sandbox_secret_first", secondAttempt)

        val secretDir = File(dataRoot, "app_webview_sandbox_secret_crash_1").apply { mkdirs() }
        File(secretDir, "Cookies").writeText("secret-token")
        val regularSlot = File(dataRoot, "app_webview_sandbox_slot_0").apply { mkdirs() }
        File(regularSlot, "Cookies").writeText("regular-token")

        val swept = SecretSessionCleaner.sweepIfSecretProcessDead(context)
        assertTrue(swept >= 1)
        assertFalse("Abandoned Secret dir must be wiped after force-stop/restart", secretDir.exists())
        assertTrue("Regular sandbox slot must survive Secret cleanup", regularSlot.exists())
        regularSlot.deleteRecursively()
    }

    @Test
    fun `webview pool enforces LRU eviction trims inactive tabs under memory pressure and wipes incognito`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val wipedProfiles = mutableListOf<String>()
        val adapter = object : IncognitoProfileAdapter {
            override fun isMultiProfileSupported(): Boolean = true
            override fun bindProfile(webView: WebView, profileName: String): Pair<CookieManager, WebStorage?> {
                return CookieManager.getInstance() to null
            }
            override fun wipeAndDeleteProfile(profileName: String) {
                wipedProfiles.add(profileName)
            }
        }

        val pool = WebViewPool(maxPoolSize = 3, incognitoAdapter = adapter)
        pool.getOrCreate("t1") { WebView(context) }
        pool.getOrCreate("t2") { WebView(context) }
        pool.getOrCreate("t3") { WebView(context) }
        assertEquals(3, pool.getPoolSize())

        // Touch t1 so t2 becomes least-recently used
        pool.getOrCreate("t1") { error("Should reuse existing t1") }
        pool.getOrCreate("t4") { WebView(context) }
        assertEquals(3, pool.getPoolSize())
        assertNull("t2 should have been LRU evicted", pool.get("t2"))
        assertTrue(pool.get("t1") != null && pool.get("t3") != null && pool.get("t4") != null)

        // Memory pressure releases inactive tabs while keeping active tab alive
        pool.trimMemory(activeTabId = "t4", level = ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        assertEquals(1, pool.getPoolSize())
        assertTrue(pool.get("t4") != null)

        // Register incognito tab, ensure state is never saved and profile is wiped on crash eviction
        val incogView = WebView(context)
        pool.getOrCreate("incog") { incogView }
        pool.registerIncognitoProfile("incog", "incognito_incog")
        assertFalse(pool.saveWebViewState("incog", incogView))
        assertFalse(pool.hasSavedState("incog"))
        pool.evictCrashed("incog", incogView)
        assertEquals(listOf("incognito_incog"), wipedProfiles)
        pool.destroyAll()
    }

    @Test
    fun `webview pool restores safely and drops invalid state bundles without throwing`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val pool = WebViewPool(maxPoolSize = 2)
        val view = WebView(context)
        // Fresh Robolectric WebView has no history bundle; verify graceful false return
        assertFalse(pool.restoreStateIfAvailable("missing_tab", view))
        assertNull(pool.consumeSavedScroll("missing_tab"))
        assertFalse(pool.saveWebViewState("empty_tab", view))
        pool.destroyAll()
    }

    @Test
    fun `site permission manager isolates origins denies unsupported resources and enforces secret default-deny`() {
        assertEquals(
            "https://example.com",
            SitePermissionManager.normalizeOrigin("https://EXAMPLE.COM:443/path?q=1")
        )
        assertEquals(
            "https://example.com:8443",
            SitePermissionManager.normalizeOrigin("https://example.com:8443/app")
        )

        val mapped = SitePermissionManager.mapRequestedResources(
            arrayOf(
                PermissionRequest.RESOURCE_VIDEO_CAPTURE,
                PermissionRequest.RESOURCE_MIDI_SYSEX,
                "UNKNOWN_RESOURCE"
            )
        )
        assertEquals(listOf(WebSitePermission.CAMERA), mapped.supported)
        assertEquals(2, mapped.unsupportedResources.size)

        // Secret mode denies all hardware permissions by default
        assertFalse(
            SitePermissionManager.isPermissionAllowedInContainer(
                WebSitePermission.CAMERA,
                isSecretSession = true,
                containerAllowsCamera = true,
                containerAllowsMic = true,
                containerAllowsLocation = true
            )
        )

        // Strictly grant only requested ∩ approved ∩ androidGranted ∩ containerAllowed
        val granted = SitePermissionManager.buildGrantableResources(
            requestedResources = arrayOf(
                PermissionRequest.RESOURCE_VIDEO_CAPTURE,
                PermissionRequest.RESOURCE_AUDIO_CAPTURE,
                PermissionRequest.RESOURCE_MIDI_SYSEX
            ),
            originApproved = setOf(WebSitePermission.CAMERA, WebSitePermission.MICROPHONE),
            androidGranted = setOf(WebSitePermission.CAMERA),
            containerAllowed = setOf(WebSitePermission.CAMERA, WebSitePermission.MICROPHONE)
        )
        assertArrayEquals(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE), granted)

        // Per-container, per-origin grant isolation and revocation
        val store = OriginPermissionStore()
        store.grant("container_1", "https://a.example", listOf(WebSitePermission.CAMERA))
        assertTrue(store.isGranted("container_1", "https://a.example:443/chat", WebSitePermission.CAMERA))
        assertFalse(store.isGranted("container_1", "https://b.example", WebSitePermission.CAMERA))
        assertFalse(store.isGranted("container_2", "https://a.example", WebSitePermission.CAMERA))

        store.revoke("container_1", "https://a.example", WebSitePermission.CAMERA)
        assertFalse(store.isGranted("container_1", "https://a.example", WebSitePermission.CAMERA))

        store.grant("container_1", "https://a.example", listOf(WebSitePermission.MICROPHONE))
        store.revokeAllForContainer("container_1")
        assertTrue(store.getGrantedForContainer("container_1").isEmpty())
    }

    @Test
    fun `network privacy manager separates DoH reachability from enforcement and reports unverified VPN routing`() {
        val cloudflare = NetworkPrivacyManager.getResolverById("cloudflare")

        // Reachable DoH endpoint does NOT prove browser DNS enforcement when OS Private DNS is off
        val probeOk = DohProbeResult(
            resolverLabel = cloudflare.label,
            success = true,
            latencyMs = 42,
            message = "Endpoint reachable in 42 ms (probe only)"
        )
        val defaultSummary = NetworkPrivacyManager.buildPrivacyDiagnosticSummary(
            selectedResolver = cloudflare,
            dohProbeResult = probeOk,
            privateDnsStatus = PrivateDnsStatus(isActive = false, hostname = null, statusKnown = true),
            vpnStatus = VpnStatus(
                isSystemVpnConnected = true,
                isAppRoutedVerified = false,
                statusKnown = true,
                summary = "System VPN detected (per-app split-tunnel routing cannot be verified)"
            )
        )
        assertEquals(true, defaultSummary.dohEndpointReachable)
        assertEquals(DnsEnforcementStatus.OS_DEFAULT_UNVERIFIED, defaultSummary.dnsEnforcementStatus)
        assertTrue(defaultSummary.vpnStatus.isSystemVpnConnected)
        assertFalse(defaultSummary.vpnStatus.isAppRoutedVerified)

        // Matching Private DNS hostname vs different hostname vs unavailable
        assertEquals(
            DnsEnforcementStatus.OS_PRIVATE_DNS_MATCHES_SELECTED,
            NetworkPrivacyManager.resolveDnsEnforcementStatus(
                cloudflare,
                PrivateDnsStatus(isActive = true, hostname = cloudflare.privateDnsHostname, statusKnown = true)
            )
        )
        assertEquals(
            DnsEnforcementStatus.OS_PRIVATE_DNS_OTHER,
            NetworkPrivacyManager.resolveDnsEnforcementStatus(
                cloudflare,
                PrivateDnsStatus(isActive = true, hostname = "dns.quad9.net", statusKnown = true)
            )
        )
        assertEquals(
            DnsEnforcementStatus.UNKNOWN_UNAVAILABLE,
            NetworkPrivacyManager.resolveDnsEnforcementStatus(
                cloudflare,
                PrivateDnsStatus(isActive = false, hostname = null, statusKnown = false)
            )
        )

        // Monitoring callback lifecycle is idempotent and safe to start/stop repeatedly
        val context = ApplicationProvider.getApplicationContext<Application>()
        val manager = NetworkPrivacyManager(context)
        manager.startMonitoring()
        manager.startMonitoring()
        manager.refreshVpnStatus()
        manager.stopMonitoring()
        manager.stopMonitoring()
        assertFalse(manager.isCallbackRegistered)
    }
}
