package com.example.core

import android.content.Context
import android.content.Intent
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class UserScriptPreset(
    val id: String,
    val label: String,
    val css: String = "",
    val js: String = ""
)

data class UserAgentPreset(
    val id: String,
    val label: String,
    val value: String
)

data class ReaderArticle(
    val title: String,
    val byline: String,
    val sourceUrl: String,
    val paragraphs: List<String>
)

object UserScriptPresets {
    val presets = listOf(
        UserScriptPreset(
            id = "hide_banners",
            label = "Hide cookie banners",
            css = """
                [id*="cookie" i], [class*="cookie" i], [id*="consent" i], [class*="consent" i],
                [id*="gdpr" i], [class*="gdpr" i], .onetrust-pc-dark-filter, #onetrust-consent-sdk,
                .qc-cmp2-container { display: none !important; visibility: hidden !important; }
                body, html { overflow: auto !important; }
            """.trimIndent()
        ),
        UserScriptPreset(
            id = "clean_reading",
            label = "Readable width",
            css = """
                article, main { max-width: 72ch !important; margin-left: auto !important; margin-right: auto !important; line-height: 1.65 !important; }
                p { font-size: 1.05em !important; }
            """.trimIndent()
        ),
        UserScriptPreset(
            id = "no_sticky",
            label = "Hide sticky bars",
            css = """
                header[style*="fixed"], .sticky-banner, .promo-banner, .smart-banner, [class*="app-banner" i] {
                    position: static !important;
                }
            """.trimIndent()
        ),
        UserScriptPreset(
            id = "dark_dim",
            label = "Soft dark dim",
            css = """
                html { filter: brightness(0.88) contrast(1.04) !important; }
            """.trimIndent()
        ),
        UserScriptPreset(
            id = "auto_top_btn",
            label = "Stop autoplay video",
            js = """
                document.querySelectorAll('video, audio').forEach(function(m) {
                    try { m.autoplay = false; m.pause(); } catch(e) {}
                });
            """.trimIndent()
        )
    )

    fun buildInjectionScript(css: String, js: String): String {
        val parts = mutableListOf<String>()
        if (css.isNotBlank()) {
            val escapedCss = JSONObject.quote(css)
            parts.add(
                """
                (function() {
                    try {
                        var id = 'weblite-user-css';
                        var existing = document.getElementById(id);
                        if (!existing) {
                            existing = document.createElement('style');
                            existing.id = id;
                            (document.head || document.documentElement).appendChild(existing);
                        }
                        existing.textContent = $escapedCss;
                    } catch (e) {}
                })();
                """.trimIndent()
            )
        }
        if (js.isNotBlank()) {
            parts.add(
                """
                (function() {
                    try {
                        $js
                    } catch (e) { console.warn('WebLite userscript error', e); }
                })();
                """.trimIndent()
            )
        }
        return parts.joinToString("\n")
    }
}

object UserAgentPresets {
    const val MOBILE_CHROME = "Mozilla/5.0 (Linux; Android 13; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    const val DESKTOP_LINUX = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    const val FIREFOX_MOBILE = "Mozilla/5.0 (Android 14; Mobile; rv:128.0) Gecko/128.0 Firefox/128.0"
    const val MINIMAL_PRIVACY = "Mozilla/5.0 (X11; Linux x86_64; rv:128.0) Gecko/20100101 Firefox/128.0"

    val presets = listOf(
        UserAgentPreset("default", "Default", ""),
        UserAgentPreset("mobile", "Mobile", MOBILE_CHROME),
        UserAgentPreset("desktop", "Desktop", DESKTOP_LINUX),
        UserAgentPreset("firefox", "Firefox", FIREFOX_MOBILE),
        UserAgentPreset("minimal", "Minimal", MINIMAL_PRIVACY)
    )

    fun labelFor(ua: String): String {
        if (ua.isBlank()) return "Default"
        return presets.firstOrNull { it.value == ua }?.label ?: "Custom"
    }
}

object ReaderModeExtractor {
    val extractionJs: String = """
        (function() {
            try {
                var root = document.querySelector('article') || document.querySelector('main') || document.querySelector('[role="main"]') || document.body;
                var titleEl = document.querySelector('h1') || document.querySelector('meta[property="og:title"]');
                var title = titleEl ? (titleEl.content || titleEl.innerText || document.title) : document.title;
                var bylineEl = document.querySelector('[rel="author"], .byline, .author, meta[name="author"]');
                var byline = bylineEl ? (bylineEl.content || bylineEl.innerText || '') : '';
                var blocks = root.querySelectorAll('h1, h2, h3, p, li, blockquote, pre');
                var out = [];
                for (var i = 0; i < blocks.length && out.length < 300; i++) {
                    var el = blocks[i];
                    var style = window.getComputedStyle(el);
                    if (style && (style.display === 'none' || style.visibility === 'hidden')) continue;
                    var text = (el.innerText || '').replace(/\s+/g, ' ').trim();
                    if (text.length >= 20 || /^H[1-3]$/.test(el.tagName)) {
                        var prefix = '';
                        if (el.tagName === 'H2') prefix = '## ';
                        else if (el.tagName === 'H3') prefix = '### ';
                        else if (el.tagName === 'LI') prefix = '• ';
                        else if (el.tagName === 'BLOCKQUOTE') prefix = '> ';
                        if (out.indexOf(prefix + text) === -1) {
                            out.push(prefix + text);
                        }
                    }
                }
                if (out.length === 0) {
                    var raw = (root.innerText || '').split('\n').map(function(s) { return s.trim(); }).filter(function(s) { return s.length > 25; });
                    out = raw.slice(0, 150);
                }
                return JSON.stringify({ title: (title || '').trim(), byline: (byline || '').trim(), paragraphs: out });
            } catch (e) {
                return JSON.stringify({ title: document.title || 'Reader', byline: '', paragraphs: [] });
            }
        })();
    """.trimIndent()

    fun parseEvaluateResult(rawJsonResult: String?, sourceUrl: String): ReaderArticle? {
        if (rawJsonResult.isNullOrBlank() || rawJsonResult == "null") return null
        return try {
            // WebView.evaluateJavascript wraps returned strings in JSON quotes
            val unquoted = if (rawJsonResult.startsWith("\"") && rawJsonResult.endsWith("\"")) {
                org.json.JSONTokener(rawJsonResult).nextValue() as? String ?: return null
            } else {
                rawJsonResult
            }
            val obj = JSONObject(unquoted)
            val title = obj.optString("title").ifBlank { UrlFormatter.displayHost(sourceUrl) }
            val byline = obj.optString("byline").trim()
            val arr = obj.optJSONArray("paragraphs")
            val paras = mutableListOf<String>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val p = arr.optString(i).trim()
                    if (p.isNotEmpty()) paras.add(p)
                }
            }
            ReaderArticle(title = title, byline = byline, sourceUrl = sourceUrl, paragraphs = paras)
        } catch (_: Exception) {
            null
        }
    }

    private val readerHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    suspend fun fetchAndExtract(url: String): ReaderArticle? = withContext(Dispatchers.IO) {
        if (!SecurityGuard.isPublicHttpUrl(url)) return@withContext null
        runCatching {
            var currentUrl = url
            var finalResp: okhttp3.Response? = null
            for (hop in 0 until 4) {
                if (!SecurityGuard.isPublicHttpUrl(currentUrl)) return@runCatching null
                val req = Request.Builder()
                    .url(currentUrl)
                    .header("User-Agent", UserAgentPresets.MOBILE_CHROME)
                    .header("Accept", "text/html,application/xhtml+xml")
                    .build()
                val resp = readerHttpClient.newCall(req).execute()
                if (resp.isRedirect) {
                    val location = resp.header("Location")
                    resp.close()
                    if (location.isNullOrBlank()) return@runCatching null
                    currentUrl = java.net.URI(currentUrl).resolve(location).toString()
                } else {
                    finalResp = resp
                    break
                }
            }
            finalResp?.use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val contentType = resp.header("Content-Type") ?: resp.body?.contentType()?.toString()
                if (!ManifestMetadataFetcher.isAllowedHtmlContentType(contentType)) {
                    return@runCatching null
                }
                val body = resp.body ?: return@runCatching null
                val bytes = body.byteStream().use { stream ->
                    ManifestMetadataFetcher.readBoundedStream(
                        stream,
                        maxBytes = 1_500_000,
                        rejectIfExceeded = false
                    )
                } ?: return@runCatching null
                if (bytes.isEmpty()) return@runCatching null
                extractFromHtml(String(bytes, Charsets.UTF_8), resp.request.url.toString())
            }
        }.getOrNull()
    }

    fun extractFromHtml(html: String, sourceUrl: String): ReaderArticle? {
        if (html.isBlank()) return null
        val cleaned = html
            .replace(Regex("(?is)<(script|style|noscript|svg|nav|footer|aside|header)[^>]*>.*?</\\1>"), " ")
        val ogTitle = Regex("""(?is)<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']""")
            .find(html)?.groupValues?.getOrNull(1)
        val h1Title = Regex("""(?is)<h1[^>]*>(.*?)</h1>""").find(cleaned)?.groupValues?.getOrNull(1)
        val docTitle = Regex("""(?is)<title[^>]*>(.*?)</title>""").find(html)?.groupValues?.getOrNull(1)
        val title = decodeHtmlEntities(
            stripTags(ogTitle ?: h1Title ?: docTitle ?: UrlFormatter.displayHost(sourceUrl))
        ).ifBlank { UrlFormatter.displayHost(sourceUrl) }

        val author = Regex("""(?is)<meta[^>]+name=["']author["'][^>]+content=["']([^"']+)["']""")
            .find(html)?.groupValues?.getOrNull(1)?.let { decodeHtmlEntities(it).trim() }.orEmpty()

        val scopeHtml = Regex("""(?is)<article[^>]*>(.*?)</article>""").find(cleaned)?.groupValues?.getOrNull(1)
            ?: Regex("""(?is)<main[^>]*>(.*?)</main>""").find(cleaned)?.groupValues?.getOrNull(1)
            ?: cleaned

        val blockRegex = Regex("""(?is)<(h2|h3|p|blockquote|li)[^>]*>(.*?)</\1>""")
        val paragraphs = mutableListOf<String>()
        val seen = HashSet<String>()
        for (match in blockRegex.findAll(scopeHtml)) {
            if (paragraphs.size >= 250) break
            val tag = match.groupValues[1].lowercase()
            val text = decodeHtmlEntities(stripTags(match.groupValues[2])).replace(Regex("\\s+"), " ").trim()
            val minLen = if (tag == "h2" || tag == "h3") 3 else 24
            if (text.length >= minLen) {
                val formatted = when (tag) {
                    "h2" -> "## $text"
                    "h3" -> "### $text"
                    "blockquote" -> "> $text"
                    "li" -> "• $text"
                    else -> text
                }
                if (seen.add(formatted)) paragraphs.add(formatted)
            }
        }
        return ReaderArticle(title = title, byline = author, sourceUrl = sourceUrl, paragraphs = paragraphs)
    }

    private fun stripTags(raw: String): String =
        raw.replace(Regex("(?is)<[^>]+>"), " ")

    private fun decodeHtmlEntities(raw: String): String {
        var s = raw
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&rsquo;", "’")
            .replace("&lsquo;", "‘")
            .replace("&rdquo;", "”")
            .replace("&ldquo;", "“")
        s = Regex("&#(\\d+);").replace(s) { m ->
            m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: ""
        }
        return s.trim()
    }
}

object ShareUtils {
    fun shareLink(context: Context, title: String, url: String) {
        val safeUrl = url.trim()
        if (safeUrl.isEmpty()) return
        val shareText = if (title.isNotBlank() && !title.equals(safeUrl, ignoreCase = true)) {
            "$title\n$safeUrl"
        } else {
            safeUrl
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title.ifBlank { "Shared link" })
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        try {
            context.startActivity(Intent.createChooser(sendIntent, "Share via"))
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to open share menu", Toast.LENGTH_SHORT).show()
        }
    }

    fun printWebViewAsPdf(context: Context, webView: WebView?, title: String) {
        if (webView == null) {
            Toast.makeText(context, "Nothing loaded to export", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
            val jobName = "WebLite_${SecurityGuard.sanitizeDownloadFileName(title).take(40)}"
            val adapter = webView.createPrintDocumentAdapter(jobName)
            printManager.print(jobName, adapter, PrintAttributes.Builder().build())
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to open Save as PDF", Toast.LENGTH_SHORT).show()
        }
    }

    fun extractFirstHttpUrl(sharedText: String?): String? {
        if (sharedText.isNullOrBlank()) return null
        val regex = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
        val match = regex.find(sharedText)?.value?.trimEnd('.', ',', ')', ';') ?: return null
        return if (SecurityGuard.isSafeHttpUrl(match)) match else null
    }
}
