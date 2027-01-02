package com.example.core

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.SandboxOverflowActivity
import com.example.SandboxSecretActivity
import com.example.SandboxSlot0Activity
import com.example.SandboxSlot1Activity
import com.example.SandboxSlot2Activity
import com.example.SandboxSlot3Activity
import com.example.SandboxSlot4Activity
import com.example.SandboxSlot5Activity
import com.example.SandboxSlot6Activity
import com.example.SandboxSlot7Activity
import com.example.SandboxSlot8Activity
import com.example.SandboxSlot9Activity
import com.example.data.SandboxedAppEntity

object SandboxLauncher {
    const val EXTRA_APP_ID = "sandbox_app_id"
    const val EXTRA_APP_NAME = "sandbox_app_name"
    const val EXTRA_URL = "sandboxed_url"
    const val EXTRA_ORIGIN_HOST = "sandbox_origin_host"
    const val EXTRA_SLOT = "sandbox_slot"
    const val EXTRA_PROFILE_KEY = "sandbox_profile_key"
    const val EXTRA_AD_BLOCK = "sandbox_ad_block"
    const val EXTRA_DESKTOP_MODE = "sandbox_desktop_mode"
    const val EXTRA_ORIGIN_LOCK = "sandbox_origin_lock"
    const val EXTRA_ALLOW_CAMERA = "sandbox_allow_camera"
    const val EXTRA_ALLOW_MIC = "sandbox_allow_mic"
    const val EXTRA_ALLOW_LOCATION = "sandbox_allow_location"
    const val EXTRA_ALLOW_FILE_UPLOADS = "sandbox_allow_file_uploads"
    const val EXTRA_ALLOW_JS = "sandbox_allow_js"
    const val EXTRA_ALLOW_POPUPS = "sandbox_allow_popups"
    const val EXTRA_ALLOW_3P_COOKIES = "sandbox_allow_3p_cookies"
    const val EXTRA_LOAD_IMAGES = "sandbox_load_images"
    const val EXTRA_AUTOPLAY_MEDIA = "sandbox_autoplay_media"
    const val EXTRA_TEXT_ZOOM = "sandbox_text_zoom"
    const val EXTRA_FORCE_SOFTWARE = "sandbox_force_software"
    const val EXTRA_NEEDS_WIPE = "sandbox_needs_wipe"
    const val EXTRA_SECRET_EPHEMERAL = "sandbox_secret_ephemeral"
    const val EXTRA_SECURITY_LEVEL = "sandbox_security_level"
    const val EXTRA_THEME_OVERRIDE = "sandbox_theme_override"
    const val EXTRA_BLOCK_SCREENSHOTS = "sandbox_block_screenshots"
    const val EXTRA_IMMERSIVE_FULLSCREEN = "sandbox_immersive_fullscreen"
    const val EXTRA_BIOMETRIC_LOCK = "sandbox_biometric_lock"
    const val EXTRA_AUTO_WIPE_CLOSE = "sandbox_auto_wipe_close"
    const val EXTRA_CUSTOM_UA = "sandbox_custom_ua"
    const val EXTRA_USER_SCRIPT = "sandbox_user_script"
    const val EXTRA_USER_CSS = "sandbox_user_css"
    const val EXTRA_USER_SCRIPT_ENABLED = "sandbox_user_script_enabled"
    const val EXTRA_DNS_OVERRIDE = "sandbox_dns_override"
    const val EXTRA_VPN_POLICY = "sandbox_vpn_policy"
    const val EXTRA_MAIN_DNS_ENABLED = "sandbox_main_dns_enabled"
    const val EXTRA_MAIN_VPN_ENABLED = "sandbox_main_vpn_enabled"
    const val EXTRA_SEED_COOKIES = "sandbox_seed_cookies"
    const val EXTRA_SECRET_SESSION_ID = "sandbox_secret_session_id"

    fun activityClassForSlot(slot: Int): Class<*> = when (slot) {
        0 -> SandboxSlot0Activity::class.java
        1 -> SandboxSlot1Activity::class.java
        2 -> SandboxSlot2Activity::class.java
        3 -> SandboxSlot3Activity::class.java
        4 -> SandboxSlot4Activity::class.java
        5 -> SandboxSlot5Activity::class.java
        6 -> SandboxSlot6Activity::class.java
        7 -> SandboxSlot7Activity::class.java
        8 -> SandboxSlot8Activity::class.java
        9 -> SandboxSlot9Activity::class.java
        SandboxedAppEntity.SECRET_SLOT -> SandboxSecretActivity::class.java
        else -> SandboxOverflowActivity::class.java
    }

    fun buildLaunchIntent(
        context: Context,
        app: SandboxedAppEntity,
        forceSoftwareRendering: Boolean = false,
        seedCookies: String? = null,
        overrideUrl: String? = null,
        mainDnsEnabled: Boolean = true,
        mainVpnEnabled: Boolean = true
    ): Intent {
        val launchUrl = if (!overrideUrl.isNullOrBlank() && SecurityGuard.isSafeHttpUrl(overrideUrl)) {
            overrideUrl
        } else {
            app.url
        }
        return Intent(context, activityClassForSlot(app.processSlot)).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(launchUrl)
            // Always include FLAG_ACTIVITY_NEW_TASK so launching works reliably from Application or Activity contexts
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_NEW_DOCUMENT or
                    Intent.FLAG_ACTIVITY_MULTIPLE_TASK
            )
            putExtra(EXTRA_APP_ID, app.id)
            putExtra(EXTRA_APP_NAME, app.name)
            putExtra(EXTRA_URL, launchUrl)
            putExtra(EXTRA_ORIGIN_HOST, app.originHost)
            putExtra(EXTRA_SLOT, app.processSlot)
            putExtra(EXTRA_PROFILE_KEY, app.profileKey)
            putExtra(EXTRA_AD_BLOCK, app.adBlock)
            putExtra(EXTRA_DESKTOP_MODE, app.desktopModeDefault)
            putExtra(EXTRA_ORIGIN_LOCK, app.originLockEnabled)
            putExtra(EXTRA_ALLOW_CAMERA, app.allowCamera)
            putExtra(EXTRA_ALLOW_MIC, app.allowMicrophone)
            putExtra(EXTRA_ALLOW_LOCATION, app.allowLocation)
            putExtra(EXTRA_ALLOW_FILE_UPLOADS, app.allowFileUploads)
            putExtra(EXTRA_ALLOW_JS, app.allowJs)
            putExtra(EXTRA_ALLOW_POPUPS, app.allowPopups)
            putExtra(EXTRA_ALLOW_3P_COOKIES, app.allowThirdPartyCookies)
            putExtra(EXTRA_LOAD_IMAGES, app.loadImages)
            putExtra(EXTRA_AUTOPLAY_MEDIA, app.autoPlayMedia)
            putExtra(EXTRA_TEXT_ZOOM, app.textZoomPercent)
            putExtra(EXTRA_SECURITY_LEVEL, app.securityLevel)
            putExtra(EXTRA_THEME_OVERRIDE, app.themeModeOverride)
            putExtra(EXTRA_BLOCK_SCREENSHOTS, app.blockScreenshots)
            putExtra(EXTRA_IMMERSIVE_FULLSCREEN, app.immersiveFullscreen)
            putExtra(EXTRA_BIOMETRIC_LOCK, app.biometricLockEnabled)
            putExtra(EXTRA_AUTO_WIPE_CLOSE, app.autoWipeOnClose)
            putExtra(EXTRA_CUSTOM_UA, app.customUserAgent)
            putExtra(EXTRA_USER_SCRIPT, app.userScript)
            putExtra(EXTRA_USER_CSS, app.userCss)
            putExtra(EXTRA_USER_SCRIPT_ENABLED, app.userScriptEnabled)
            putExtra(EXTRA_DNS_OVERRIDE, app.dnsOverride)
            putExtra(EXTRA_VPN_POLICY, app.vpnPolicy)
            putExtra(EXTRA_MAIN_DNS_ENABLED, mainDnsEnabled)
            putExtra(EXTRA_MAIN_VPN_ENABLED, mainVpnEnabled)
            putExtra(EXTRA_FORCE_SOFTWARE, forceSoftwareRendering)
            putExtra(EXTRA_NEEDS_WIPE, app.needsWipe)
            putExtra(EXTRA_SECRET_EPHEMERAL, false)
            if (!seedCookies.isNullOrBlank()) {
                putExtra(EXTRA_SEED_COOKIES, seedCookies)
            }
        }
    }

    fun buildSecretLaunchIntent(
        context: Context,
        url: String,
        title: String = "Secret Session",
        forceSoftwareRendering: Boolean = false
    ): Intent {
        val safeUrl = if (SecurityGuard.isSafeHttpUrl(url)) url else "https://duckduckgo.com"
        val host = UrlFormatter.extractHost(safeUrl)
        val sessionId = java.util.UUID.randomUUID().toString()
        val ephemeralKey = SecretSessionCleaner.secretProfileNameForSession(sessionId)
        return Intent(context, SandboxSecretActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(safeUrl)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_NEW_DOCUMENT or
                    Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
            putExtra(EXTRA_APP_ID, -1L)
            putExtra(EXTRA_APP_NAME, title.ifBlank { "Secret Session" })
            putExtra(EXTRA_URL, safeUrl)
            putExtra(EXTRA_ORIGIN_HOST, host)
            putExtra(EXTRA_SLOT, SandboxedAppEntity.SECRET_SLOT)
            putExtra(EXTRA_PROFILE_KEY, ephemeralKey)
            putExtra(EXTRA_AD_BLOCK, true)
            putExtra(EXTRA_DESKTOP_MODE, false)
            putExtra(EXTRA_ORIGIN_LOCK, false)
            putExtra(EXTRA_ALLOW_CAMERA, false)
            putExtra(EXTRA_ALLOW_MIC, false)
            putExtra(EXTRA_ALLOW_LOCATION, false)
            putExtra(EXTRA_ALLOW_FILE_UPLOADS, false)
            putExtra(EXTRA_ALLOW_JS, true)
            putExtra(EXTRA_ALLOW_POPUPS, false)
            putExtra(EXTRA_ALLOW_3P_COOKIES, false)
            putExtra(EXTRA_LOAD_IMAGES, true)
            putExtra(EXTRA_AUTOPLAY_MEDIA, false)
            putExtra(EXTRA_TEXT_ZOOM, 100)
            putExtra(EXTRA_SECURITY_LEVEL, SecurityLevel.STRICT.id)
            putExtra(EXTRA_THEME_OVERRIDE, "INHERIT")
            putExtra(EXTRA_BLOCK_SCREENSHOTS, false)
            putExtra(EXTRA_IMMERSIVE_FULLSCREEN, false)
            putExtra(EXTRA_BIOMETRIC_LOCK, false)
            putExtra(EXTRA_AUTO_WIPE_CLOSE, true)
            putExtra(EXTRA_CUSTOM_UA, "")
            putExtra(EXTRA_USER_SCRIPT, "")
            putExtra(EXTRA_USER_CSS, "")
            putExtra(EXTRA_USER_SCRIPT_ENABLED, false)
            putExtra(EXTRA_DNS_OVERRIDE, NetworkPrivacyManager.POLICY_INHERIT)
            putExtra(EXTRA_VPN_POLICY, NetworkPrivacyManager.POLICY_INHERIT)
            putExtra(EXTRA_FORCE_SOFTWARE, forceSoftwareRendering)
            putExtra(EXTRA_NEEDS_WIPE, true)
            putExtra(EXTRA_SECRET_EPHEMERAL, true)
            putExtra(EXTRA_SECRET_SESSION_ID, sessionId)
        }
    }

    fun launch(
        context: Context,
        app: SandboxedAppEntity,
        forceSoftwareRendering: Boolean = false,
        seedCookies: String? = null,
        overrideUrl: String? = null,
        mainDnsEnabled: Boolean = true,
        mainVpnEnabled: Boolean = true
    ): Boolean {
        return try {
            val intent = buildLaunchIntent(
                context = context,
                app = app,
                forceSoftwareRendering = forceSoftwareRendering,
                seedCookies = seedCookies,
                overrideUrl = overrideUrl,
                mainDnsEnabled = mainDnsEnabled,
                mainVpnEnabled = mainVpnEnabled
            )
            if (context is Activity) {
                intent.flags = intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK.inv()
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Toast.makeText(context, "Could not launch ${app.name}: ${e.localizedMessage ?: "error"}", Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun launchSecret(
        context: Context,
        url: String,
        title: String = "Secret Session",
        forceSoftwareRendering: Boolean = false
    ): Boolean {
        return try {
            val intent = buildSecretLaunchIntent(context, url, title, forceSoftwareRendering)
            if (context is Activity) {
                intent.flags = intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK.inv()
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Toast.makeText(context, "Could not launch secret session: ${e.localizedMessage ?: "error"}", Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun shortcutIdForApp(app: SandboxedAppEntity): String = "sandbox_app_${app.id}"

    fun buildShortcut(
        context: Context,
        app: SandboxedAppEntity,
        forceSoftwareRendering: Boolean = false
    ): ShortcutInfoCompat {
        val iconBitmap = ShortcutIconRenderer.renderAppIconBitmap(
            label = app.name,
            emoji = app.iconEmoji,
            bgColorHex = app.iconColorHex,
            cachedIconPath = app.iconPath
        )
        return ShortcutInfoCompat.Builder(context, shortcutIdForApp(app))
            .setShortLabel(app.name.take(15).ifBlank { "Web App" })
            .setLongLabel(app.name.take(30).ifBlank { "Sandboxed App" })
            .setIcon(IconCompat.createWithBitmap(iconBitmap))
            .setIntent(buildLaunchIntent(context, app, forceSoftwareRendering))
            .build()
    }

    fun syncDynamicShortcuts(
        context: Context,
        apps: List<SandboxedAppEntity>,
        forceSoftwareRendering: Boolean = false
    ) {
        try {
            val maxAllowed = ShortcutManagerCompat.getMaxShortcutCountPerActivity(context).coerceAtMost(4)
            val topApps = apps.sortedByDescending { it.lastUsedTimestamp }.take(maxAllowed)
            val shortcuts = topApps.map { buildShortcut(context, it, forceSoftwareRendering) }
            ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
        } catch (_: Exception) {
            // Ignore launcher shortcut sync errors on restricted OEM launchers
        }
    }

    fun requestPinShortcut(
        context: Context,
        app: SandboxedAppEntity,
        forceSoftwareRendering: Boolean = false
    ): Boolean {
        return try {
            val info = buildShortcut(context, app, forceSoftwareRendering)
            ShortcutManagerCompat.pushDynamicShortcut(context, info)
            if (ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
                ShortcutManagerCompat.requestPinShortcut(context, info, null)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun removeDynamicShortcut(context: Context, app: SandboxedAppEntity) {
        try {
            ShortcutManagerCompat.removeDynamicShortcuts(context, listOf(shortcutIdForApp(app)))
        } catch (_: Exception) {
            // Ignore
        }
    }
}
