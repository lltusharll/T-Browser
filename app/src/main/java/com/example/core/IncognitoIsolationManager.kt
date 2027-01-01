package com.example.core

import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * Abstraction over AndroidX WebView Multi-Profile so strict incognito isolation
 * and failure fallbacks can be verified reliably in tests and at runtime.
 */
interface IncognitoProfileAdapter {
    fun isMultiProfileSupported(): Boolean
    fun bindProfile(webView: WebView, profileName: String): Pair<CookieManager, WebStorage?>
    fun wipeAndDeleteProfile(profileName: String)
}

object AndroidWebKitIncognitoAdapter : IncognitoProfileAdapter {
    override fun isMultiProfileSupported(): Boolean =
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    override fun bindProfile(webView: WebView, profileName: String): Pair<CookieManager, WebStorage?> {
        val profile = ProfileStore.getInstance().getOrCreateProfile(profileName)
        WebViewCompat.setProfile(webView, profile.name)
        return profile.cookieManager to profile.webStorage
    }

    override fun wipeAndDeleteProfile(profileName: String) {
        if (!isMultiProfileSupported()) return
        val store = ProfileStore.getInstance()
        store.getProfile(profileName)?.let { profile ->
            profile.cookieManager.removeAllCookies(null)
            profile.cookieManager.flush()
            profile.webStorage.deleteAllData()
        }
        store.deleteProfile(profileName)
    }
}

sealed class IncognitoBindResult {
    data class Isolated(
        val profileName: String,
        val cookieManager: CookieManager,
        val webStorage: WebStorage?
    ) : IncognitoBindResult()

    data class Unavailable(val reason: String) : IncognitoBindResult()
}

/**
 * Enforces fail-closed incognito cookie & storage isolation.
 * Never silently falls back to the normal global CookieManager.
 */
object IncognitoIsolationManager {
    fun profileNameForTab(tabId: String): String =
        "incognito_${tabId.replace(Regex("[^a-zA-Z0-9_]"), "_").take(24)}"

    fun bindStrictIncognito(
        webView: WebView,
        tabId: String,
        adapter: IncognitoProfileAdapter = AndroidWebKitIncognitoAdapter
    ): IncognitoBindResult {
        if (!adapter.isMultiProfileSupported()) {
            return IncognitoBindResult.Unavailable(
                "Private multi-profile isolation is unsupported by this WebView version."
            )
        }
        val profileName = profileNameForTab(tabId)
        return try {
            val (cookieManager, webStorage) = adapter.bindProfile(webView, profileName)
            webStorage?.deleteAllData()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(webView, false)
            IncognitoBindResult.Isolated(
                profileName = profileName,
                cookieManager = cookieManager,
                webStorage = webStorage
            )
        } catch (e: Exception) {
            runCatching { adapter.wipeAndDeleteProfile(profileName) }
            IncognitoBindResult.Unavailable(
                "Could not create an isolated private profile (${e.localizedMessage ?: "error"})."
            )
        }
    }

    fun wipeProfile(
        profileName: String,
        adapter: IncognitoProfileAdapter = AndroidWebKitIncognitoAdapter
    ) {
        runCatching { adapter.wipeAndDeleteProfile(profileName) }
    }
}
