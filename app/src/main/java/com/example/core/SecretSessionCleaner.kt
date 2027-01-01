package com.example.core

import android.app.ActivityManager
import android.content.Context
import java.io.File
import java.util.UUID

/**
 * Manages unique per-session WebView data suffixes and abandoned-directory cleanup
 * for zero-persistence Secret sessions (:sandbox_secret), without ever touching regular
 * sandbox slots (:sandbox_slot_0..9) or :sandbox_overflow.
 */
object SecretSessionCleaner {
    private const val SECRET_SUFFIX_PREFIX = "sandbox_secret"

    fun generateSessionSuffix(
        sessionId: String = UUID.randomUUID().toString()
    ): String = "${SECRET_SUFFIX_PREFIX}_$sessionId"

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
        return cleanupAbandonedSecretDirectories(context, keepSuffixes = emptySet())
    }

    fun cleanupAbandonedSecretDirectories(
        context: Context,
        keepSuffixes: Set<String> = emptySet(),
        keepSuffix: String? = null
    ): Int {
        val keepSet = buildSet {
            keepSuffix?.let { add(it) }
            addAll(keepSuffixes)
        }
        var deletedCount = 0
        val dataRoot = context.dataDir ?: context.filesDir?.parentFile
        if (dataRoot != null && dataRoot.exists()) {
            dataRoot.listFiles()?.forEach { child ->
                if (child.isDirectory && isSecretDirectoryName(child.name)) {
                    val isActiveDir = keepSet.any { suffix ->
                        child.name == "app_webview_$suffix" ||
                            child.name == "webview_$suffix" ||
                            child.name == suffix
                    }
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
                    val isActiveCache = keepSet.any { suffix ->
                        child.name == suffix ||
                            child.name == "app_webview_$suffix" ||
                            child.name == "webview_$suffix"
                    }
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
