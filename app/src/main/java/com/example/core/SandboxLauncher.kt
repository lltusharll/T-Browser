package com.example.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.SandboxOverflowActivity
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
    const val EXTRA_FORCE_SOFTWARE = "sandbox_force_software"
    const val EXTRA_NEEDS_WIPE = "sandbox_needs_wipe"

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
        else -> SandboxOverflowActivity::class.java
    }

    fun buildLaunchIntent(
        context: Context,
        app: SandboxedAppEntity,
        forceSoftwareRendering: Boolean = false
    ): Intent {
        return Intent(context, activityClassForSlot(app.processSlot)).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(app.url)
            addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            putExtra(EXTRA_APP_ID, app.id)
            putExtra(EXTRA_APP_NAME, app.name)
            putExtra(EXTRA_URL, app.url)
            putExtra(EXTRA_ORIGIN_HOST, app.originHost)
            putExtra(EXTRA_SLOT, app.processSlot)
            putExtra(EXTRA_PROFILE_KEY, app.profileKey)
            putExtra(EXTRA_AD_BLOCK, app.adBlock)
            putExtra(EXTRA_DESKTOP_MODE, app.desktopModeDefault)
            putExtra(EXTRA_ORIGIN_LOCK, app.originLockEnabled)
            putExtra(EXTRA_ALLOW_CAMERA, app.allowCamera)
            putExtra(EXTRA_ALLOW_MIC, app.allowMicrophone)
            putExtra(EXTRA_ALLOW_LOCATION, app.allowLocation)
            putExtra(EXTRA_FORCE_SOFTWARE, forceSoftwareRendering)
            putExtra(EXTRA_NEEDS_WIPE, app.needsWipe)
        }
    }

    fun launch(
        context: Context,
        app: SandboxedAppEntity,
        forceSoftwareRendering: Boolean = false
    ) {
        val intent = buildLaunchIntent(context, app, forceSoftwareRendering)
        context.startActivity(intent)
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
