package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.util.concurrent.TimeUnit

data class PwaMetadata(
    val name: String,
    val startUrl: String,
    val themeColorHex: String?,
    val iconPath: String?,
    val isPwaManifestFound: Boolean
)

/**
 * Lightweight manifest-aware metadata & icon fetcher for installing websites as sandboxed apps.
 * Reads <link rel="manifest"> when available and falls back gracefully to page title + favicon.
 */
object ManifestMetadataFetcher {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    suspend fun fetchMetadata(
        context: Context,
        pageUrl: String,
        fallbackTitle: String
    ): PwaMetadata = withContext(Dispatchers.IO) {
        val normalizedUrl = UrlFormatter.normalizeAppUrl(pageUrl)
        val host = UrlFormatter.displayHost(normalizedUrl)
        var resolvedName = fallbackTitle.trim().takeIf { it.isNotEmpty() && !it.startsWith("http") } ?: host.ifBlank { "Web App" }
        var resolvedStartUrl = if (SecurityGuard.isSafeHttpUrl(normalizedUrl)) normalizedUrl else "https://www.google.com"
        var resolvedColor: String? = null
        var bestIconUrl: String? = null
        var manifestFound = false

        if (!SecurityGuard.isPublicHttpUrl(normalizedUrl)) {
            return@withContext PwaMetadata(
                name = resolvedName.take(30),
                startUrl = resolvedStartUrl,
                themeColorHex = null,
                iconPath = null,
                isPwaManifestFound = false
            )
        }

        // 1. Inspect page HTML for manifest / apple-touch-icon / theme-color
        val html = fetchText(normalizedUrl)
        if (html != null) {
            val manifestHref = extractLinkHref(html, "manifest")
            if (manifestHref != null) {
                val manifestUrl = resolveUrl(normalizedUrl, manifestHref)
                val manifestJson = manifestUrl?.takeIf { SecurityGuard.isPublicHttpUrl(it) }?.let { fetchText(it) }
                if (manifestJson != null) {
                    try {
                        val json = JSONObject(manifestJson)
                        manifestFound = true
                        val shortName = json.optString("short_name").trim()
                        val fullName = json.optString("name").trim()
                        if (shortName.isNotEmpty()) resolvedName = shortName
                        else if (fullName.isNotEmpty()) resolvedName = fullName

                        val start = json.optString("start_url").trim()
                        if (start.isNotEmpty()) {
                            resolveUrl(manifestUrl, start)?.let { candidate ->
                                val clean = candidate.removeSuffix("/")
                                if (SecurityGuard.isSafeHttpUrl(clean) &&
                                    UrlFormatter.isSameOriginOrSubdomain(UrlFormatter.extractHost(normalizedUrl), clean)
                                ) {
                                    resolvedStartUrl = clean
                                }
                            }
                        }

                        val color = json.optString("theme_color").trim()
                        if (color.startsWith("#") && (color.length == 7 || color.length == 4)) {
                            resolvedColor = normalizeHex(color)
                        }

                        val icons = json.optJSONArray("icons")
                        if (icons != null && icons.length() > 0) {
                            var largest = -1
                            for (i in 0 until icons.length()) {
                                val iconObj = icons.optJSONObject(i) ?: continue
                                val src = iconObj.optString("src").trim()
                                val type = iconObj.optString("type").lowercase()
                                if (src.isEmpty() || type.contains("svg")) continue
                                val sizes = iconObj.optString("sizes")
                                val sizeVal = sizes.substringBefore('x').substringBefore(' ').toIntOrNull() ?: 64
                                if (sizeVal >= largest) {
                                    largest = sizeVal
                                    bestIconUrl = resolveUrl(manifestUrl, src)
                                }
                            }
                        }
                    } catch (_: Exception) {
                        // Ignore malformed manifests cleanly
                    }
                }
            }

            if (bestIconUrl == null) {
                extractLinkHref(html, "apple-touch-icon")?.let {
                    bestIconUrl = resolveUrl(normalizedUrl, it)
                }
            }
            if (bestIconUrl == null) {
                extractLinkHref(html, "icon")?.let {
                    bestIconUrl = resolveUrl(normalizedUrl, it)
                }
            }
            if (resolvedColor == null) {
                extractMetaContent(html, "theme-color")?.let {
                    if (it.startsWith("#")) resolvedColor = normalizeHex(it)
                }
            }
        }

        // 2. Fallback to /favicon.ico if still missing
        if (bestIconUrl == null) {
            val baseOrigin = runCatching {
                val uri = URI(normalizedUrl)
                "${uri.scheme}://${uri.authority}"
            }.getOrNull()
            if (baseOrigin != null) {
                bestIconUrl = "$baseOrigin/favicon.ico"
            }
        }

        val savedIconPath = bestIconUrl
            ?.takeIf { SecurityGuard.isPublicHttpUrl(it) }
            ?.let { downloadAndSaveIcon(context, it, host) }

        PwaMetadata(
            name = resolvedName.take(30),
            startUrl = resolvedStartUrl,
            themeColorHex = resolvedColor,
            iconPath = savedIconPath,
            isPwaManifestFound = manifestFound
        )
    }

    private fun executeValidatedGet(initialUrl: String, acceptHeader: String? = null): okhttp3.Response? {
        var currentUrl = initialUrl
        repeat(4) {
            if (!SecurityGuard.isPublicHttpUrl(currentUrl)) return null
            val builder = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
            if (acceptHeader != null) builder.header("Accept", acceptHeader)
            val resp = try {
                client.newCall(builder.build()).execute()
            } catch (_: Exception) {
                return null
            }
            if (resp.isRedirect) {
                val location = resp.header("Location")
                resp.close()
                if (location.isNullOrBlank()) return null
                currentUrl = resolveUrl(currentUrl, location) ?: return null
            } else {
                return resp
            }
        }
        return null
    }

    private fun fetchText(url: String): String? {
        return try {
            executeValidatedGet(url)?.use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()?.take(180_000)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun downloadAndSaveIcon(context: Context, url: String, host: String): String? {
        return try {
            executeValidatedGet(url, acceptHeader = "image/*")?.use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                if (bytes.isEmpty() || bytes.size > 2_000_000) return null
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
                val scaled = Bitmap.createScaledBitmap(bitmap, 192, 192, true)
                if (scaled !== bitmap) bitmap.recycle()

                val baseDir = ShortcutIconRenderer.getIconDirectory(context)
                val safeName = host.replace(Regex("[^a-zA-Z0-9_]"), "_").ifBlank { "site" }
                val outFile = File(baseDir, "icon_${safeName}_${url.hashCode()}.png")
                if (!outFile.canonicalPath.startsWith(baseDir.canonicalPath + File.separator)) {
                    scaled.recycle()
                    return null
                }
                FileOutputStream(outFile).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.PNG, 92, fos)
                }
                scaled.recycle()
                outFile.absolutePath
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractLinkHref(html: String, relValue: String): String? {
        val pattern = Regex(
            "<link[^>]*rel\\s*=\\s*[\"'][^\"']*\\b${Regex.escape(relValue)}\\b[^\"']*[\"'][^>]*>",
            RegexOption.IGNORE_CASE
        )
        val match = pattern.find(html)?.value ?: return null
        val hrefPattern = Regex("href\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        return hrefPattern.find(match)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun extractMetaContent(html: String, nameValue: String): String? {
        val pattern = Regex(
            "<meta[^>]*name\\s*=\\s*[\"']${Regex.escape(nameValue)}[\"'][^>]*>",
            RegexOption.IGNORE_CASE
        )
        val match = pattern.find(html)?.value ?: return null
        val contentPattern = Regex("content\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
        return contentPattern.find(match)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun resolveUrl(base: String, relative: String): String? {
        return try {
            URI(base).resolve(relative).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun normalizeHex(raw: String): String? {
        val cleaned = raw.trim()
        return when {
            cleaned.length == 7 && cleaned.startsWith("#") -> cleaned.uppercase()
            cleaned.length == 4 && cleaned.startsWith("#") -> {
                "#${cleaned[1]}${cleaned[1]}${cleaned[2]}${cleaned[2]}${cleaned[3]}${cleaned[3]}".uppercase()
            }
            else -> null
        }
    }
}
