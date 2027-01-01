package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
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
 * Enforces bounded streaming byte limits, Content-Type validation, redirect validation,
 * and pre-decode bitmap dimension checks to prevent memory exhaustion.
 */
object ManifestMetadataFetcher {
    internal const val MAX_HTML_BYTES = 180_000
    internal const val MAX_MANIFEST_BYTES = 262_144
    internal const val MAX_ICON_BYTES = 2_000_000
    internal const val MAX_ICON_DIMENSION = 4096
    private const val STREAM_BUFFER_SIZE = 8192

    private val htmlContentTypes = setOf("text/html", "application/xhtml+xml")
    private val manifestContentTypes = setOf(
        "application/manifest+json",
        "application/json",
        "text/json",
        "text/plain"
    )

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .writeTimeout(4, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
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
        val html = fetchHtmlHead(normalizedUrl)
        if (html != null) {
            val manifestHref = extractLinkHref(html, "manifest")
            if (manifestHref != null) {
                val manifestUrl = resolveUrl(normalizedUrl, manifestHref)
                val manifestJson = manifestUrl?.takeIf { SecurityGuard.isPublicHttpUrl(it) }?.let { fetchManifestJson(it) }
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

    internal fun isAllowedHtmlContentType(contentType: String?): Boolean {
        val mime = normalizeMimeType(contentType) ?: return false
        return mime in htmlContentTypes
    }

    internal fun isAllowedManifestContentType(contentType: String?): Boolean {
        val mime = normalizeMimeType(contentType) ?: return false
        return mime in manifestContentTypes
    }

    internal fun isAllowedImageContentType(contentType: String?): Boolean {
        val mime = normalizeMimeType(contentType) ?: return false
        return mime.startsWith("image/") && mime != "image/svg+xml"
    }

    private fun normalizeMimeType(contentType: String?): String? {
        val mime = contentType?.substringBefore(';')?.trim()?.lowercase()
        return mime?.takeIf { it.isNotEmpty() }
    }

    /**
     * Reads at most [maxBytes] from [input] in 8 KB chunks without buffering unbounded responses.
     * When [rejectIfExceeded] is true, returns null immediately as soon as the stream exceeds
     * [maxBytes]. When false, reads cleanly up to [maxBytes] and stops.
     */
    internal fun readBoundedStream(
        input: InputStream,
        maxBytes: Int,
        rejectIfExceeded: Boolean
    ): ByteArray? {
        if (maxBytes <= 0) return null
        val out = ByteArrayOutputStream(minOf(maxBytes, 16_384))
        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        var totalRead = 0
        while (true) {
            val bytesToAttempt = if (rejectIfExceeded) {
                buffer.size
            } else {
                val remaining = maxBytes - totalRead
                if (remaining <= 0) break
                minOf(buffer.size, remaining)
            }
            val n = input.read(buffer, 0, bytesToAttempt)
            if (n < 0) break
            if (n == 0) continue
            if (rejectIfExceeded && totalRead + n > maxBytes) {
                return null
            }
            out.write(buffer, 0, n)
            totalRead += n
        }
        return out.toByteArray()
    }

    private fun readBoundedResponseBody(
        body: ResponseBody,
        maxBytes: Int,
        rejectIfExceeded: Boolean
    ): ByteArray? {
        val declaredLength = body.contentLength()
        if (rejectIfExceeded && declaredLength > maxBytes.toLong()) {
            return null
        }
        return body.byteStream().use { stream ->
            readBoundedStream(stream, maxBytes = maxBytes, rejectIfExceeded = rejectIfExceeded)
        }
    }

    internal fun hasKnownImageSignature(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        return when {
            // PNG: 89 50 4E 47
            b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47 -> true
            // JPEG: FF D8 FF
            b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF -> true
            // GIF: GIF8
            b0 == 0x47 && b1 == 0x49 && b2 == 0x46 && b3 == 0x38 -> true
            // BMP: BM
            b0 == 0x42 && b1 == 0x4D -> true
            // ICO / CUR: 00 00 01 00 or 00 00 02 00
            b0 == 0x00 && b1 == 0x00 && (b2 == 0x01 || b2 == 0x02) && b3 == 0x00 -> true
            // RIFF....WEBP
            bytes.size >= 12 && b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46 &&
                bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte() -> true
            // ISO BMFF (AVIF / HEIC): ....ftyp
            bytes.size >= 12 && bytes[4] == 'f'.code.toByte() && bytes[5] == 't'.code.toByte() &&
                bytes[6] == 'y'.code.toByte() && bytes[7] == 'p'.code.toByte() -> true
            else -> false
        }
    }

    internal fun isValidImageDimensions(width: Int, height: Int): Boolean {
        return width in 1..MAX_ICON_DIMENSION && height in 1..MAX_ICON_DIMENSION
    }

    internal fun decodeBoundedBitmap(bytes: ByteArray, targetSize: Int = 192): Bitmap? {
        if (bytes.isEmpty() || bytes.size > MAX_ICON_BYTES) return null
        if (!hasKnownImageSignature(bytes)) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds) }.getOrNull() ?: return null
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (!isValidImageDimensions(width, height)) {
            return null
        }
        var sampleSize = 1
        val maxTarget = maxOf(targetSize * 2, 192)
        while ((width / (sampleSize * 2)) >= maxTarget && (height / (sampleSize * 2)) >= maxTarget) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) }.getOrNull()
    }

    private fun fetchHtmlHead(url: String): String? {
        return try {
            executeValidatedGet(url, acceptHeader = "text/html,application/xhtml+xml")?.use { resp ->
                if (!resp.isSuccessful) return null
                val contentType = resp.header("Content-Type") ?: resp.body?.contentType()?.toString()
                if (!isAllowedHtmlContentType(contentType)) return null
                val body = resp.body ?: return null
                val bytes = readBoundedResponseBody(body, maxBytes = MAX_HTML_BYTES, rejectIfExceeded = false)
                    ?: return null
                if (bytes.isEmpty()) return null
                String(bytes, Charsets.UTF_8)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchManifestJson(url: String): String? {
        return try {
            executeValidatedGet(url, acceptHeader = "application/manifest+json,application/json")?.use { resp ->
                if (!resp.isSuccessful) return null
                val contentType = resp.header("Content-Type") ?: resp.body?.contentType()?.toString()
                if (!isAllowedManifestContentType(contentType)) return null
                val body = resp.body ?: return null
                val bytes = readBoundedResponseBody(body, maxBytes = MAX_MANIFEST_BYTES, rejectIfExceeded = true)
                    ?: return null
                if (bytes.isEmpty()) return null
                String(bytes, Charsets.UTF_8)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun downloadAndSaveIcon(context: Context, url: String, host: String): String? {
        return try {
            executeValidatedGet(url, acceptHeader = "image/png,image/jpeg,image/webp,image/x-icon,image/*")?.use { resp ->
                if (!resp.isSuccessful) return null
                val contentType = resp.header("Content-Type") ?: resp.body?.contentType()?.toString()
                if (!isAllowedImageContentType(contentType)) return null
                val body = resp.body ?: return null
                val bytes = readBoundedResponseBody(body, maxBytes = MAX_ICON_BYTES, rejectIfExceeded = true)
                    ?: return null
                val bitmap = decodeBoundedBitmap(bytes, targetSize = 192) ?: return null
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
