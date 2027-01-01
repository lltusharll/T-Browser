package com.example

import com.example.core.AdBlocker
import com.example.core.ProcessSlotAllocator
import com.example.core.SearchEngine
import com.example.core.UrlFormatter
import com.example.data.SandboxedAppEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CoreLogicUnitTest {

    @Before
    fun setUp() {
        AdBlocker.resetBlockedCount()
    }

    @Test
    fun `adblocker blocks exact hosts and subdomains`() {
        assertTrue(AdBlocker.shouldBlock("https://ads.doubleclick.net/pixel.js", isMainFrame = false))
        assertTrue(AdBlocker.shouldBlock("https://sub.taboola.com/lib.js", isMainFrame = false))
        assertTrue(AdBlocker.shouldBlock("https://www.facebook.com/tr?id=12345", isMainFrame = false))
        assertTrue(AdBlocker.shouldBlock("https://facebook.com/privacy_sandbox/topics", isMainFrame = false))
        assertTrue(AdBlocker.isBlockedHost("DOUBLECLICK.NET."))
        assertEquals(4, AdBlocker.getBlockedCount())
    }

    @Test
    fun `adblocker avoids false positives and main frame blocks`() {
        assertFalse(AdBlocker.shouldBlock("https://example.com/analytics-guide", isMainFrame = false))
        assertFalse(AdBlocker.shouldBlock("https://mydoubleclick.net/script.js", isMainFrame = false))
        assertFalse(AdBlocker.shouldBlock("https://ads.doubleclick.net/landing", isMainFrame = true))
        assertFalse(AdBlocker.shouldBlock("", isMainFrame = false))
        assertFalse(AdBlocker.shouldBlock(null, isMainFrame = false))
        assertEquals(0, AdBlocker.getBlockedCount())
    }

    @Test
    fun `url formatter routes searches and normalizes domains`() {
        assertEquals("https://www.google.com", UrlFormatter.formatUrlOrSearch("   "))
        assertEquals(
            "https://www.google.com/search?q=privacy+browser",
            UrlFormatter.formatUrlOrSearch("privacy browser")
        )
        assertEquals(
            "https://duckduckgo.com/?q=kotlin+compose",
            UrlFormatter.formatUrlOrSearch("kotlin compose", SearchEngine.DUCKDUCKGO)
        )
        assertEquals(
            "https://www.bing.com/search?q=android",
            UrlFormatter.formatUrlOrSearch("android", SearchEngine.BING)
        )
        assertEquals("https://example.com", UrlFormatter.formatUrlOrSearch("example.com"))
        assertEquals("https://localhost:8080/app", UrlFormatter.formatUrlOrSearch("localhost:8080/app"))
        assertEquals("http://insecure.local/test", UrlFormatter.formatUrlOrSearch("http://insecure.local/test"))
        assertEquals("https://app.example.com", UrlFormatter.normalizeAppUrl("app.example.com/"))
    }

    @Test
    fun `url formatter checks origin lock and display host`() {
        assertEquals("example.com", UrlFormatter.extractHost("https://example.com:8443/path?a=1#frag"))
        assertEquals("example.com", UrlFormatter.displayHost("https://www.example.com/docs"))
        assertTrue(UrlFormatter.isSameOriginOrSubdomain("example.com", "https://auth.example.com/login"))
        assertTrue(UrlFormatter.isSameOriginOrSubdomain("www.example.com", "https://example.com/home"))
        assertFalse(UrlFormatter.isSameOriginOrSubdomain("example.com", "https://evil-example.com/phish"))
    }

    @Test
    fun `process slot allocator assigns recycles and overflows cleanly`() {
        assertEquals(0, ProcessSlotAllocator.allocateSlot(emptyList()))
        assertEquals(2, ProcessSlotAllocator.allocateSlot(listOf(0, 1, 3, 4)))
        val allDedicated = (0 until SandboxedAppEntity.DEDICATED_SLOT_COUNT).toList()
        assertEquals(SandboxedAppEntity.OVERFLOW_SLOT, ProcessSlotAllocator.allocateSlot(allDedicated))
        assertEquals(5, ProcessSlotAllocator.allocateSlot(allDedicated - 5))

        assertEquals("Isolated PID #3", ProcessSlotAllocator.slotLabel(3))
        assertEquals("Overflow Profile", ProcessSlotAllocator.slotLabel(SandboxedAppEntity.OVERFLOW_SLOT))
        assertEquals("sandbox_slot_7", ProcessSlotAllocator.slotDataSuffix(7))
        assertEquals("sandbox_overflow", ProcessSlotAllocator.slotDataSuffix(SandboxedAppEntity.OVERFLOW_SLOT))
    }

    @Test
    fun `security guard validates safe http urls and upgrades to https`() {
        assertTrue(com.example.core.SecurityGuard.isSafeHttpUrl("https://example.com/path"))
        assertTrue(com.example.core.SecurityGuard.isSafeHttpUrl("http://example.com"))
        assertFalse(com.example.core.SecurityGuard.isSafeHttpUrl("javascript:alert(1)"))
        assertFalse(com.example.core.SecurityGuard.isSafeHttpUrl("file:///etc/passwd"))
        assertFalse(com.example.core.SecurityGuard.isSafeHttpUrl("content://com.example/secret"))
        assertFalse(com.example.core.SecurityGuard.isSafeHttpUrl("https://example.com/\nheader"))

        assertEquals("https://example.com/page", com.example.core.SecurityGuard.upgradeToHttps("http://example.com/page"))
        assertEquals("http://localhost:8080/api", com.example.core.SecurityGuard.upgradeToHttps("http://localhost:8080/api"))
    }

    @Test
    fun `security guard blocks private and loopback addresses for manifest fetches`() {
        assertFalse(com.example.core.SecurityGuard.isPublicHttpUrl("http://127.0.0.1:8080/admin", resolveDns = false))
        assertFalse(com.example.core.SecurityGuard.isPublicHttpUrl("http://169.254.169.254/latest/meta-data/", resolveDns = false))
        assertFalse(com.example.core.SecurityGuard.isPublicHttpUrl("http://10.0.0.5/manifest.json", resolveDns = false))
        assertFalse(com.example.core.SecurityGuard.isPublicHttpUrl("http://192.168.1.1/icon.png", resolveDns = false))
        assertFalse(com.example.core.SecurityGuard.isPublicHttpUrl("http://localhost/manifest.json", resolveDns = false))
        assertFalse(com.example.core.SecurityGuard.isPublicHttpUrl("http://router.local/icon.png", resolveDns = false))
        assertFalse(com.example.core.SecurityGuard.isPublicHttpUrl("http://[::1]/manifest.json", resolveDns = false))
        assertTrue(com.example.core.SecurityGuard.isPublicHttpUrl("https://example.com/manifest.json", resolveDns = false))
    }

    @Test
    fun `security guard sanitizes download filenames against path traversal`() {
        assertEquals("report.pdf", com.example.core.SecurityGuard.sanitizeDownloadFileName("../../report.pdf"))
        assertEquals("passwd", com.example.core.SecurityGuard.sanitizeDownloadFileName("/etc/passwd"))
        assertEquals("evil.apk", com.example.core.SecurityGuard.sanitizeDownloadFileName("..\\..\\evil.apk"))
        assertTrue(com.example.core.SecurityGuard.sanitizeDownloadFileName("...").startsWith("download_"))
    }
}
