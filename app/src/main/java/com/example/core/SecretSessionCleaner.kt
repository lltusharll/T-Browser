package com.example.core

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import java.io.File

/**
 * Manages unique per-process WebView data suffixes and abandoned-directory cleanup
 * for zero-persistence Secret sessions (:sandbox_secret), without ever touching regular
 * sandbox slots (:sandbox_slot_0..9) or :sandbox_overflow.
 */
object SecretSessionCleaner {
    private const val SECRET_SUFFIX_PREFIX = "sandbox_secret"

    @Volatile
    private var activeProcessSuffix: String? = null

    fun generateSessionSuffix(
        timestampMs: Long = System.currentTimeMillis(),
        pid: Int = Process.myPid()
    ): String = "${SECRET_SUFFIX_PREFIX}_${timestampMs}_${pid}"

    /**
     * Initializes a unique Secret WebView data suffix once per :sandbox_secret OS process
     * and sweeps any abandoned Secret directories from prior crashed/terminated sessions
     * before Chromium initializes.
     */
    fun getOrInitProcessSecretSuffix(context: Context): String {
        activeProcessSuffix?.let { return it }
        synchronized(this) {
            activeProcessSuffix?.let { return it }
            val fresh = generateSessionSuffix()
            cleanupAbandonedSecretDirectories(context, keepSuffix = fresh)
            activeProcessSuffix = fresh
            return fresh
        }
    }

    /**
     * Strictly matches only Secret WebView data/cache directories.
     * Never matches sandbox_slot_*, sandbox_overflow, default app_webview, databases, or files.
     */
    fun isSecretDirectoryName(name: String): Boolean {
        return name == "app_webview_$SECRET_SUFFIX_PREFIX" ||
            name.startsWith("app_webview_${SECRET_SUFFIX_PREFIX}_") ||
            name == "webview_$SECRET_SUFFIX_PREFIX" ||
            name.startsWith("webview_${SECRET_SUFFIX_PREFIX}_") ||
            name == SECRET_SUFFIX_PREFIX ||
            name.startsWith("${SECRET_SUFFIX_PREFIX}_")
    }

    fun isSecretProcessRunning(context: Context): Boolean {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
            am.runningAppProcesses.orEmpty().any { proc ->
                proc.processName?.endsWith(":sandbox_secret") == true
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Deletes leftover Secret WebView directories if :sandbox_secret is no longer alive.
     * Safe to invoke asynchronously on main browser startup.
     */
    fun sweepIfSecretProcessDead(context: Context): Int {
        if (isSecretProcessRunning(context)) return 0
        return cleanupAbandonedSecretDirectories(context, keepSuffix = null)
    }

    fun cleanupAbandonedSecretDirectories(context: Context, keepSuffix: String? = null): Int {
        var deletedCount = 0
        val dataRoot = context.dataDir ?: context.filesDir?.parentFile
        if (dataRoot != null && dataRoot.exists()) {
            dataRoot.listFiles()?.forEach { child ->
                if (child.isDirectory && isSecretDirectoryName(child.name)) {
                    val isActiveDir = keepSuffix != null && (
                        child.name == "app_webview_$keepSuffix" ||
                            child.name == "webview_$keepSuffix" ||
                            child.name == keepSuffix
                        )
                    if (!isActiveDir && deleteRecursively(child)) {
                        deletedCount++
                    }
                }
            }
        }

        val cacheDirsToScan = listOfNotNull(
            context.cacheDir,
            File(context.cacheDir, "WebView").takeIf { it.exists() }
        )
        cacheDirsToScan.forEach { dir ->
            dir.listFiles()?.forEach { child ->
                if (child.isDirectory && isSecretDirectoryName(child.name)) {
                    val isActiveCache = keepSuffix != null && (
                        child.name == keepSuffix ||
                            child.name == "app_webview_$keepSuffix" ||
                            child.name == "webview_$keepSuffix"
                        )
                    if (!isActiveCache && deleteRecursively(child)) {
                        deletedCount++
                    }
                }
            }
        }
        return deletedCount
    }

    private fun deleteRecursively(target: File): Boolean {
        return try {
            target.deleteRecursively()
        } catch (_: Exception) {
            false
        }
    }
}
