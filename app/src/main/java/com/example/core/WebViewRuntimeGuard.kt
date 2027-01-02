package com.example.core

import android.os.Build
import android.view.View
import java.io.File

/**
 * Prevents Chromium GPU/renderer process crashes in virtualized emulators lacking DRM render nodes
 * while preserving full hardware compositing (View.LAYER_TYPE_NONE, without extra offscreen FBOs)
 * on physical devices.
 */
object WebViewRuntimeGuard {
    private val emulatorHardwareMarkers = setOf(
        "goldfish", "ranchu", "cutf_cvm", "vsoc_x86_64", "vsoc_arm64", "vbox86"
    )

    fun isEmulatorEnvironment(
        fingerprint: String = Build.FINGERPRINT,
        hardware: String = Build.HARDWARE,
        model: String = Build.MODEL,
        product: String = Build.PRODUCT
    ): Boolean {
        val fp = fingerprint.lowercase()
        val hw = hardware.lowercase()
        val mdl = model.lowercase()
        val prd = product.lowercase()
        return fp.startsWith("generic") ||
            fp.startsWith("unknown") ||
            fp.contains("emulator") ||
            fp.contains("sdk_gphone") ||
            hw in emulatorHardwareMarkers ||
            mdl.contains("emulator") ||
            mdl.contains("android sdk built for") ||
            mdl.contains("sdk_gphone") ||
            prd.contains("sdk") ||
            prd.contains("emulator")
    }

    fun hasAccessibleRenderNode(
        renderNode: File = File("/dev/dri/renderD128"),
        cardNode: File = File("/dev/dri/card0")
    ): Boolean {
        return renderNode.canRead() || cardNode.canRead()
    }

    fun shouldUseSoftwareLayer(
        explicitSoftwarePreference: Boolean,
        crashFallbackActive: Boolean,
        isEmulator: Boolean = isEmulatorEnvironment(),
        hasRenderNode: Boolean = hasAccessibleRenderNode()
    ): Boolean {
        if (explicitSoftwarePreference || crashFallbackActive) return true
        return isEmulator && !hasRenderNode
    }

    fun resolveLayerType(
        explicitSoftwarePreference: Boolean,
        crashFallbackActive: Boolean,
        isEmulator: Boolean = isEmulatorEnvironment(),
        hasRenderNode: Boolean = hasAccessibleRenderNode()
    ): Int {
        return if (
            shouldUseSoftwareLayer(
                explicitSoftwarePreference = explicitSoftwarePreference,
                crashFallbackActive = crashFallbackActive,
                isEmulator = isEmulator,
                hasRenderNode = hasRenderNode
            )
        ) {
            View.LAYER_TYPE_SOFTWARE
        } else {
            // LAYER_TYPE_NONE avoids allocating a redundant full-screen HW layer FBO over Chromium's DrawGL
            View.LAYER_TYPE_NONE
        }
    }

    /**
     * Builds an idempotent JS snippet that disables CSS backdrop-filter where Android WebView's
     * compositor is prone to rendering solid/blank boxes over fixed modals and drawers.
     */
    fun buildBackdropCompatJs(useSoftwareLayer: Boolean): String {
        val css = if (useSoftwareLayer) {
            "*, *::before, *::after { -webkit-backdrop-filter: none !important; backdrop-filter: none !important; }"
        } else {
            "dialog, dialog::backdrop, [role=dialog], [role=alertdialog], [aria-modal=true], [class*=backdrop-blur], .app-modal, .app-drawer { -webkit-backdrop-filter: none !important; backdrop-filter: none !important; }"
        }
        return """
            (function() {
                try {
                    var id = 'weblite-backdrop-compat';
                    var css = '$css';
                    var existing = document.getElementById(id);
                    if (!existing) {
                        var style = document.createElement('style');
                        style.id = id;
                        style.type = 'text/css';
                        style.appendChild(document.createTextNode(css));
                        (document.head || document.documentElement).appendChild(style);
                    } else if (existing.textContent !== css) {
                        existing.textContent = css;
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }
}
