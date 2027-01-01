package com.example.core

import com.example.data.SandboxedAppEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * Matches incoming HTTP(S) links against installed isolated apps (App Links behavior)
 * so links tapped in chat/email can open straight inside their dedicated container.
 */
object AppLinkRouter {
    fun findMatchingApp(
        url: String,
        apps: List<SandboxedAppEntity>,
        excludedAppIds: Set<Long> = emptySet()
    ): SandboxedAppEntity? {
        if (!SecurityGuard.isSafeHttpUrl(url) || apps.isEmpty()) return null
        val targetHost = UrlFormatter.extractHost(url)
        if (targetHost.isBlank()) return null

        val eligible = apps.filterNot { it.id in excludedAppIds }
        if (eligible.isEmpty()) return null

        // 1. Exact host match wins first
        eligible.firstOrNull { candidate ->
            val host = normalizedDomain(candidate.originHost.ifBlank { UrlFormatter.extractHost(candidate.url) })
            host.isNotBlank() && normalizedDomain(targetHost) == host
        }?.let { return it }

        // 2. Subdomain match (e.g. docs.github.com -> github.com, mobile.x.com -> x.com)
        return eligible.firstOrNull { candidate ->
            val domain = baseRegistrableDomain(candidate.originHost.ifBlank { UrlFormatter.extractHost(candidate.url) })
            val incomingDomain = baseRegistrableDomain(targetHost)
            domain.isNotBlank() && (
                incomingDomain == domain ||
                    targetHost.endsWith(".$domain")
                )
        }
    }

    private fun normalizedDomain(host: String): String {
        val clean = host.trim().lowercase()
        return when {
            clean.startsWith("www.") -> clean.removePrefix("www.")
            clean.startsWith("m.") -> clean.removePrefix("m.")
            clean.startsWith("mobile.") -> clean.removePrefix("mobile.")
            else -> clean
        }
    }

    private fun baseRegistrableDomain(host: String): String = normalizedDomain(host)
}

data class SandboxedAppBackupItem(
    val name: String,
    val url: String,
    val emoji: String,
    val colorHex: String,
    val adBlock: Boolean,
    val desktopModeDefault: Boolean,
    val originLockEnabled: Boolean,
    val allowCamera: Boolean,
    val allowMicrophone: Boolean,
    val allowLocation: Boolean,
    val allowFileUploads: Boolean,
    val allowJs: Boolean,
    val allowPopups: Boolean,
    val allowThirdPartyCookies: Boolean,
    val loadImages: Boolean,
    val autoPlayMedia: Boolean,
    val textZoomPercent: Int,
    val securityLevel: String,
    val themeModeOverride: String,
    val blockScreenshots: Boolean,
    val immersiveFullscreen: Boolean,
    val biometricLockEnabled: Boolean,
    val autoWipeOnClose: Boolean,
    val customUserAgent: String,
    val userScript: String,
    val userCss: String,
    val userScriptEnabled: Boolean,
    val dnsOverride: String = "INHERIT",
    val vpnPolicy: String = "INHERIT"
)

/**
 * Exports and restores isolated app container definitions, site security profiles,
 * and userscripts/CSS as portable JSON via Android's zero-permission Storage Access Framework.
 * Private cookies, history, and passwords are never included.
 */
object AppBackupManager {
    private const val FORMAT_ID = "weblite_apps_backup"
    private const val FORMAT_VERSION = 1

    fun exportToJson(apps: List<SandboxedAppEntity>): String {
        val root = JSONObject().apply {
            put("format", FORMAT_ID)
            put("version", FORMAT_VERSION)
            put("exportedAt", System.currentTimeMillis())
        }
        val array = JSONArray()
        apps.forEach { app ->
            array.put(
                JSONObject().apply {
                    put("name", app.name)
                    put("url", app.url)
                    put("iconEmoji", app.iconEmoji)
                    put("iconColorHex", app.iconColorHex)
                    put("adBlock", app.adBlock)
                    put("desktopModeDefault", app.desktopModeDefault)
                    put("originLockEnabled", app.originLockEnabled)
                    put("allowCamera", app.allowCamera)
                    put("allowMicrophone", app.allowMicrophone)
                    put("allowLocation", app.allowLocation)
                    put("allowFileUploads", app.allowFileUploads)
                    put("allowJs", app.allowJs)
                    put("allowPopups", app.allowPopups)
                    put("allowThirdPartyCookies", app.allowThirdPartyCookies)
                    put("loadImages", app.loadImages)
                    put("autoPlayMedia", app.autoPlayMedia)
                    put("textZoomPercent", app.textZoomPercent)
                    put("securityLevel", app.securityLevel)
                    put("themeModeOverride", app.themeModeOverride)
                    put("blockScreenshots", app.blockScreenshots)
                    put("immersiveFullscreen", app.immersiveFullscreen)
                    put("biometricLockEnabled", app.biometricLockEnabled)
                    put("autoWipeOnClose", app.autoWipeOnClose)
                    put("customUserAgent", app.customUserAgent)
                    put("userScript", app.userScript)
                    put("userCss", app.userCss)
                    put("userScriptEnabled", app.userScriptEnabled)
                    put("dnsOverride", app.dnsOverride)
                    put("vpnPolicy", app.vpnPolicy)
                }
            )
        }
        root.put("apps", array)
        return root.toString(2)
    }

    fun importFromJson(jsonText: String): Result<List<SandboxedAppBackupItem>> {
        return runCatching {
            val root = JSONObject(jsonText)
            val format = root.optString("format")
            if (format.isNotBlank() && format != FORMAT_ID) {
                error("Unrecognized backup format")
            }
            val arr = root.optJSONArray("apps") ?: error("No apps found in backup")
            val result = mutableListOf<SandboxedAppBackupItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val rawUrl = obj.optString("url").trim()
                if (!SecurityGuard.isSafeHttpUrl(rawUrl)) continue
                val safeUrl = UrlFormatter.normalizeAppUrl(rawUrl)
                val safeName = obj.optString("name").trim().ifBlank { UrlFormatter.displayHost(safeUrl) }.take(40)
                val colorHex = obj.optString("iconColorHex", "#4F7A65").let { hex ->
                    if (Regex("^#[0-9A-Fa-f]{6}$").matches(hex)) hex else "#4F7A65"
                }
                result.add(
                    SandboxedAppBackupItem(
                        name = safeName,
                        url = safeUrl,
                        emoji = obj.optString("iconEmoji", "🌐").ifBlank { "🌐" }.take(6),
                        colorHex = colorHex,
                        adBlock = obj.optBoolean("adBlock", true),
                        desktopModeDefault = obj.optBoolean("desktopModeDefault", false),
                        originLockEnabled = obj.optBoolean("originLockEnabled", true),
                        allowCamera = obj.optBoolean("allowCamera", false),
                        allowMicrophone = obj.optBoolean("allowMicrophone", false),
                        allowLocation = obj.optBoolean("allowLocation", false),
                        allowFileUploads = obj.optBoolean("allowFileUploads", true),
                        allowJs = obj.optBoolean("allowJs", true),
                        allowPopups = obj.optBoolean("allowPopups", false),
                        allowThirdPartyCookies = obj.optBoolean("allowThirdPartyCookies", false),
                        loadImages = obj.optBoolean("loadImages", true),
                        autoPlayMedia = obj.optBoolean("autoPlayMedia", false),
                        textZoomPercent = obj.optInt("textZoomPercent", 100).coerceIn(50, 200),
                        securityLevel = obj.optString("securityLevel", "INHERIT"),
                        themeModeOverride = obj.optString("themeModeOverride", "INHERIT"),
                        blockScreenshots = obj.optBoolean("blockScreenshots", false),
                        immersiveFullscreen = obj.optBoolean("immersiveFullscreen", false),
                        biometricLockEnabled = obj.optBoolean("biometricLockEnabled", false),
                        autoWipeOnClose = obj.optBoolean("autoWipeOnClose", false),
                        customUserAgent = obj.optString("customUserAgent", "").take(512),
                        userScript = obj.optString("userScript", "").take(32_000),
                        userCss = obj.optString("userCss", "").take(32_000),
                        userScriptEnabled = obj.optBoolean("userScriptEnabled", true),
                        dnsOverride = obj.optString("dnsOverride", "INHERIT"),
                        vpnPolicy = obj.optString("vpnPolicy", "INHERIT")
                    )
                )
            }
            result
        }
    }
}
