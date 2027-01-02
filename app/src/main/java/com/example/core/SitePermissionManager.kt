package com.example.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.webkit.PermissionRequest
import androidx.core.content.ContextCompat

enum class WebSitePermission(
    val id: String,
    val label: String,
    val webResource: String?,
    val androidPermissions: List<String>
) {
    CAMERA(
        id = "camera",
        label = "Camera",
        webResource = PermissionRequest.RESOURCE_VIDEO_CAPTURE,
        androidPermissions = listOf(Manifest.permission.CAMERA)
    ),
    MICROPHONE(
        id = "microphone",
        label = "Microphone",
        webResource = PermissionRequest.RESOURCE_AUDIO_CAPTURE,
        androidPermissions = listOf(Manifest.permission.RECORD_AUDIO)
    ),
    LOCATION(
        id = "location",
        label = "Location",
        webResource = null,
        androidPermissions = listOf(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
    );

    companion object {
        fun fromWebResource(resource: String): WebSitePermission? =
            entries.firstOrNull { it.webResource == resource }
    }
}

data class MappedPermissionRequest(
    val supported: List<WebSitePermission>,
    val unsupportedResources: List<String>
)

/**
 * Pure, container- and origin-scoped permission coordinator enforcing strict separation between:
 *  1) Container site-setting toggles (and Secret mode default-deny)
 *  2) Explicit per-origin user approvals
 *  3) Actual Android OS runtime permission state
 */
object SitePermissionManager {

    fun normalizeOrigin(rawOrigin: String?): String {
        val trimmed = rawOrigin?.trim().orEmpty()
        if (trimmed.isBlank()) return ""
        return try {
            val uri = Uri.parse(trimmed)
            val scheme = uri.scheme?.lowercase() ?: return ""
            val host = uri.host?.lowercase() ?: return ""
            val port = uri.port
            val isDefaultPort = (scheme == "https" && port == 443) || (scheme == "http" && port == 80) || port == -1
            if (isDefaultPort) "$scheme://$host" else "$scheme://$host:$port"
        } catch (_: Exception) {
            ""
        }
    }

    fun mapRequestedResources(resources: Array<String>?): MappedPermissionRequest {
        if (resources.isNullOrEmpty()) return MappedPermissionRequest(emptyList(), emptyList())
        val supported = LinkedHashSet<WebSitePermission>()
        val unsupported = mutableListOf<String>()
        resources.forEach { res ->
            val mapped = WebSitePermission.fromWebResource(res)
            if (mapped != null) {
                supported.add(mapped)
            } else {
                unsupported.add(res)
            }
        }
        return MappedPermissionRequest(supported.toList(), unsupported)
    }

    fun isPermissionAllowedInContainer(
        permission: WebSitePermission,
        isSecretSession: Boolean,
        containerAllowsCamera: Boolean,
        containerAllowsMic: Boolean,
        containerAllowsLocation: Boolean
    ): Boolean {
        if (isSecretSession) return false
        return when (permission) {
            WebSitePermission.CAMERA -> containerAllowsCamera
            WebSitePermission.MICROPHONE -> containerAllowsMic
            WebSitePermission.LOCATION -> containerAllowsLocation
        }
    }

    fun requiredAndroidPermissions(permissions: Collection<WebSitePermission>): Array<String> {
        return permissions.flatMap { it.androidPermissions }.distinct().toTypedArray()
    }

    fun hasAndroidPermission(
        context: Context,
        permission: WebSitePermission
    ): Boolean {
        return when (permission) {
            WebSitePermission.LOCATION -> {
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            }
            else -> permission.androidPermissions.all { androidPerm ->
                ContextCompat.checkSelfPermission(context, androidPerm) == PackageManager.PERMISSION_GRANTED
            }
        }
    }

    /**
     * Strictly computes which WebView resource strings may be granted.
     * Never grants unknown resources, never grants unrequested permissions, and requires
     * container toggle + per-origin approval + Android runtime authorization.
     */
    fun buildGrantableResources(
        requestedResources: Array<String>,
        originApproved: Set<WebSitePermission>,
        androidGranted: Set<WebSitePermission>,
        containerAllowed: Set<WebSitePermission>
    ): Array<String> {
        return requestedResources.filter { res ->
            val mapped = WebSitePermission.fromWebResource(res) ?: return@filter false
            mapped in originApproved && mapped in androidGranted && mapped in containerAllowed
        }.distinct().toTypedArray()
    }
}

/**
 * Thread-safe, per-container, per-origin in-memory website permission grant store.
 * Grants are never shared across unrelated origins or containers.
 */
class OriginPermissionStore {
    private val lock = Any()
    private val grants = HashMap<String, MutableMap<String, MutableSet<WebSitePermission>>>()

    fun grant(containerKey: String, rawOrigin: String?, permissions: Collection<WebSitePermission>) {
        val origin = SitePermissionManager.normalizeOrigin(rawOrigin)
        if (containerKey.isBlank() || origin.isBlank() || permissions.isEmpty()) return
        synchronized(lock) {
            val containerMap = grants.getOrPut(containerKey) { LinkedHashMap() }
            val originSet = containerMap.getOrPut(origin) { LinkedHashSet() }
            originSet.addAll(permissions)
        }
    }

    fun isGranted(containerKey: String, rawOrigin: String?, permission: WebSitePermission): Boolean {
        val origin = SitePermissionManager.normalizeOrigin(rawOrigin)
        if (containerKey.isBlank() || origin.isBlank()) return false
        return synchronized(lock) {
            grants[containerKey]?.get(origin)?.contains(permission) == true
        }
    }

    fun revoke(containerKey: String, rawOrigin: String?, permission: WebSitePermission? = null) {
        val origin = SitePermissionManager.normalizeOrigin(rawOrigin)
        if (containerKey.isBlank() || origin.isBlank()) return
        synchronized(lock) {
            val containerMap = grants[containerKey] ?: return
            if (permission == null) {
                containerMap.remove(origin)
            } else {
                containerMap[origin]?.let { set ->
                    set.remove(permission)
                    if (set.isEmpty()) containerMap.remove(origin)
                }
            }
            if (containerMap.isEmpty()) grants.remove(containerKey)
        }
    }

    fun revokeAllForContainer(containerKey: String) {
        if (containerKey.isBlank()) return
        synchronized(lock) {
            grants.remove(containerKey)
        }
    }

    fun getGrantedForContainer(containerKey: String): Map<String, Set<WebSitePermission>> {
        if (containerKey.isBlank()) return emptyMap()
        return synchronized(lock) {
            grants[containerKey]?.mapValues { it.value.toSet() }.orEmpty()
        }
    }

    companion object {
        val shared = OriginPermissionStore()
    }
}
