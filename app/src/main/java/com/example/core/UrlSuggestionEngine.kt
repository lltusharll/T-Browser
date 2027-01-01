package com.example.core

import com.example.data.HistoryEntity

data class UrlSuggestion(
    val title: String,
    val url: String,
    val subtitle: String
)

object UrlSuggestionEngine {
    fun filterSuggestions(query: String, historyItems: List<HistoryEntity>, maxResults: Int = 6): List<UrlSuggestion> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()

        val uniqueMap = LinkedHashMap<String, UrlSuggestion>()
        for (item in historyItems) {
            val title = item.title.trim()
            val url = item.url.trim()
            if (url.isEmpty() || SecurityGuard.isStartPage(url)) continue

            val host = UrlFormatter.displayHost(url).lowercase()
            val matchTitle = title.lowercase().contains(q)
            val matchUrl = url.lowercase().contains(q)
            val matchHost = host.contains(q)

            if (matchTitle || matchUrl || matchHost) {
                val displayTitle = if (title.isNotBlank() && !title.startsWith("http")) title else host
                val suggestion = UrlSuggestion(
                    title = displayTitle,
                    url = url,
                    subtitle = host
                )
                // Deduplicate by clean url, prioritizing most recent history
                uniqueMap.getOrPut(url) { suggestion }
                if (uniqueMap.size >= maxResults * 2) break
            }
        }

        return uniqueMap.values.take(maxResults)
    }
}
