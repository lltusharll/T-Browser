package com.example.core

import java.util.concurrent.atomic.AtomicInteger

/**
 * Fast O(1)-lookup host and parent-domain suffix ad & tracker blocker.
 * Avoids naive substring matching so legitimate URLs (e.g. example.com/analytics-guide)
 * are never falsely blocked.
 */
object AdBlocker {
    private val blockedCounter = AtomicInteger(0)

    private val blockedHosts: HashSet<String> = hashSetOf(
        // Google Ads & AdSense
        "doubleclick.net",
        "googleadservices.com",
        "googlesyndication.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "admob.com",
        "2mdn.net",
        "google-analytics.com",
        "googletagmanager.com",
        "googletagservices.com",
        // Major Ad Networks & RTB
        "adnxs.com",
        "adsrvr.org",
        "advertising.com",
        "adform.net",
        "adroll.com",
        "amazon-adsystem.com",
        "casalemedia.com",
        "criteo.com",
        "criteo.net",
        "media.net",
        "moatads.com",
        "openx.net",
        "outbrain.com",
        "pubmatic.com",
        "quantserve.com",
        "rubiconproject.com",
        "sharethrough.com",
        "taboola.com",
        "teads.tv",
        "unityads.unity3d.com",
        "yieldmo.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "revcontent.com",
        "mgid.com",
        "exoclick.com",
        // Analytics, Telemetry & Trackers
        "scorecardresearch.com",
        "hotjar.com",
        "mixpanel.com",
        "amplitude.com",
        "segment.io",
        "segment.com",
        "branch.io",
        "adjust.com",
        "appsflyer.com",
        "bugsnag.com",
        "newrelic.com",
        "nr-data.net",
        "clarity.ms",
        "mouseflow.com",
        "fullstory.com",
        "crazyegg.com",
        "chartbeat.com",
        "omtrdc.net",
        "demdex.net",
        "krxd.net",
        "bluekai.com",
        "lotame.com",
        "tapad.com",
        "ads-twitter.com",
        "static.ads-twitter.com",
        "analytics.tiktok.com",
        "pixel.wp.com",
        "sb.scorecardresearch.com",
        "connect.facebook.net",
        "graph.facebook.com"
    )

    private val blockedExactPaths: List<String> = listOf(
        "facebook.com/tr",
        "facebook.com/privacy_sandbox"
    )

    fun isBlockedHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        var candidate = host.trim().lowercase().removeSuffix(".")
        while (candidate.isNotEmpty()) {
            if (blockedHosts.contains(candidate)) {
                return true
            }
            val dotIndex = candidate.indexOf('.')
            if (dotIndex == -1 || dotIndex == candidate.lastIndex) {
                break
            }
            candidate = candidate.substring(dotIndex + 1)
        }
        return false
    }

    fun shouldBlock(requestUrl: String?, isMainFrame: Boolean): Boolean {
        if (isMainFrame || requestUrl.isNullOrBlank()) return false
        val lower = requestUrl.lowercase()
        val host = UrlFormatter.extractHost(lower)
        if (isBlockedHost(host)) {
            blockedCounter.incrementAndGet()
            return true
        }
        if (blockedExactPaths.any { lower.contains("://$it") || lower.contains("://www.$it") || lower.contains(".$it") }) {
            blockedCounter.incrementAndGet()
            return true
        }
        return false
    }

    fun getBlockedCount(): Int = blockedCounter.get()

    fun resetBlockedCount() {
        blockedCounter.set(0)
    }
}
