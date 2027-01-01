package com.example.core

import android.content.Intent
import android.net.Uri
import java.net.InetAddress
import java.net.URI

/**
 * Centralized security validation utilities for untrusted URLs, external intent links,
 * manifest/icon network fetches, and downloaded filenames.
 */
object SecurityGuard {
    const val START_PAGE_URL = "weblite://start"

    private val allowedExternalSchemes = setOf(
        "http", "https", "mailto", "tel", "sms", "geo", "market"
    )

    fun isStartPage(url: String?): Boolean {
        return url.isNullOrBlank() || url.equals(START_PAGE_URL, ignoreCase = true)
    }

    /**
     * Allows only clean http:// or https:// URLs without embedded control characters.
     */
    fun isSafeHttpUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (url.any { it.code < 0x20 || it.code == 0x7F }) return false
        val trimmed = url.trim()
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase() ?: return false
        if (scheme != "http" && scheme != "https") return false
        return !parsed.host.isNullOrBlank()
    }

    /**
     * Upgrades http:// URLs to https:// for HTTPS-Only browsing, skipping local dev hosts.
     */
    fun upgradeToHttps(url: String): String {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true)) return trimmed
        val host = UrlFormatter.extractHost(trimmed)
        if (isLocalDevHost(host)) return trimmed
        return "https://" + trimmed.substring(7)
    }

    fun isLocalDevHost(host: String?): Boolean {
        val h = host?.trim()?.lowercase()?.removePrefix("[")?.removeSuffix("]") ?: return false
        return h == "localhost" || h == "127.0.0.1" || h == "::1" || h == "10.0.2.2"
    }

    /**
     * Blocks loopback, private-network, link-local metadata, and non-HTTP URLs when fetching
     * untrusted remote resources such as web app manifests or favicons.
     */
    fun isPublicHttpUrl(url: String?, resolveDns: Boolean = true): Boolean {
        if (!isSafeHttpUrl(url)) return false
        val host = UrlFormatter.extractHost(url)
        if (host.isBlank()) return false
        val normalized = host.removePrefix("[").removeSuffix("]")
        if (normalized == "localhost" ||
            normalized.endsWith(".localhost") ||
            normalized.endsWith(".local") ||
            normalized.endsWith(".internal")
        ) {
            return false
        }
        if (isPrivateOrLoopbackLiteral(normalized)) {
            return false
        }
        if (resolveDns) {
            val addresses = runCatching { InetAddress.getAllByName(normalized) }.getOrNull() ?: return false
            if (addresses.isEmpty()) return false
            if (addresses.any { addr -> isRestrictedAddress(addr) }) {
                return false
            }
        }
        return true
    }

    fun isPrivateOrLoopbackLiteral(host: String): Boolean {
        val clean = host.trim().lowercase().removePrefix("[").removeSuffix("]")
        if (clean == "::1" || clean == "0:0:0:0:0:0:0:1" || clean == "::" || clean.startsWith("fe80:") ||
            clean.startsWith("fc") || clean.startsWith("fd")
        ) {
            return true
        }
        val parts = clean.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            val a = parts[0].toInt()
            val b = parts[1].toInt()
            return when {
                a == 0 -> true
                a == 10 -> true
                a == 127 -> true
                a == 169 && b == 254 -> true
                a == 172 && b in 16..31 -> true
                a == 192 && b == 168 -> true
                a == 100 && b in 64..127 -> true
                a >= 224 -> true
                else -> false
            }
        }
        return false
    }

    private fun isRestrictedAddress(addr: InetAddress): Boolean {
        return addr.isLoopbackAddress ||
            addr.isSiteLocalAddress ||
            addr.isLinkLocalAddress ||
            addr.isAnyLocalAddress ||
            addr.isMulticastAddress ||
            isPrivateOrLoopbackLiteral(addr.hostAddress.orEmpty())
    }

    /**
     * Safely parses an untrusted external URL/intent URI from web content, blocking component
     * hijacking, URI permission grants, and unsafe schemes.
     */
    fun sanitizeExternalIntent(rawUri: String, appPackageName: String): Intent? {
        if (rawUri.isBlank() || rawUri.length > 2048) return null
        return try {
            val parsed = if (rawUri.startsWith("intent://", ignoreCase = true)) {
                Intent.parseUri(rawUri, Intent.URI_INTENT_SCHEME)
            } else {
                val uri = Uri.parse(rawUri)
                val scheme = uri.scheme?.lowercase() ?: return null
                if (!allowedExternalSchemes.contains(scheme)) return null
                Intent(Intent.ACTION_VIEW, uri)
            }

            val scheme = parsed.data?.scheme?.lowercase()
            if (scheme == null || !allowedExternalSchemes.contains(scheme)) {
                return null
            }

            // Block explicit component targeting, selector redirection, and URI permission grants
            if (parsed.`package` == appPackageName) {
                return null
            }
            parsed.action = Intent.ACTION_VIEW
            parsed.component = null
            parsed.selector = null
            parsed.`package` = null
            parsed.addCategory(Intent.CATEGORY_BROWSABLE)
            parsed.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            parsed
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Strips path traversal sequences and illegal filesystem characters from download filenames.
     */
    fun sanitizeDownloadFileName(rawName: String?): String {
        val base = rawName.orEmpty()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace("..", "")
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim()
            .trimStart('.')
        return if (base.isBlank()) "download_${System.currentTimeMillis()}" else base.take(120)
    }
}
