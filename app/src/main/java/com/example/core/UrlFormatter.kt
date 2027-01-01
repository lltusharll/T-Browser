package com.example.core

import java.net.URLEncoder

enum class SearchEngine(val displayName: String, val searchUrlPrefix: String, val homeUrl: String) {
    GOOGLE("Google", "https://www.google.com/search?q=", "https://www.google.com"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=", "https://duckduckgo.com"),
    BING("Bing", "https://www.bing.com/search?q=", "https://www.bing.com");

    companion object {
        fun fromName(name: String?): SearchEngine {
            return entries.firstOrNull { it.displayName.equals(name, ignoreCase = true) } ?: GOOGLE
        }
    }
}

object UrlFormatter {
    fun formatUrlOrSearch(input: String, engine: SearchEngine = SearchEngine.GOOGLE): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return engine.homeUrl

        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }

        val hasNoSpaces = !trimmed.contains(' ') && !trimmed.contains('\n')
        val looksLikeDomainOrIp = hasNoSpaces && (
            trimmed.equals("localhost", ignoreCase = true) ||
                trimmed.startsWith("localhost:", ignoreCase = true) ||
                (trimmed.contains('.') &&
                    !trimmed.startsWith('.') &&
                    !trimmed.endsWith('.') &&
                    !trimmed.startsWith("search?", ignoreCase = true))
            )

        return if (looksLikeDomainOrIp) {
            "https://$trimmed"
        } else {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            "${engine.searchUrlPrefix}$encoded"
        }
    }

    fun normalizeAppUrl(input: String): String {
        val formatted = formatUrlOrSearch(input, SearchEngine.GOOGLE)
        return formatted.trim().removeSuffix("/")
    }

    fun extractHost(url: String?): String {
        if (url.isNullOrBlank()) return ""
        val withoutScheme = url.substringAfter("://", url)
        val authority = withoutScheme
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringAfterLast('@')
        val hostPart = if (authority.startsWith("[")) {
            val endBracket = authority.indexOf(']')
            if (endBracket != -1) authority.substring(0, endBracket + 1) else authority
        } else {
            authority.substringBefore(':')
        }
        return hostPart.lowercase()
    }

    fun isSameOriginOrSubdomain(originHost: String, candidateUrl: String): Boolean {
        val origin = originHost.lowercase().removePrefix("www.")
        val candidate = extractHost(candidateUrl).removePrefix("www.")
        if (origin.isBlank() || candidate.isBlank()) return true
        return candidate == origin || candidate.endsWith(".$origin")
    }

    fun displayHost(url: String?): String {
        return extractHost(url).removePrefix("www.").ifBlank { url.orEmpty() }
    }
}
