package com.example.core

import android.app.ActivityManager
import android.content.Context
import java.io.File
import java.util.UUID

enum class SecretIsolationMode {
    /** Per-session ProfileStore profile inside the dedicated :sandbox_secret process. */
    PER_SESSION_PROFILE,

    /** Single active fallback session when MULTI_PROFILE is unavailable. */
    SINGLE_SESSION_FALLBACK,

    /** Fail-closed: another Secret session is active and MULTI_PROFILE is unsupported. */
    BLOCKED_CONCURRENT_SESSION
}

/**
 * Manages per-session Secret isolation ownership, reference-counted active session tracking,
 * unique ProfileStore profile keys, and abandoned-directory cleanup for :sandbox_secret,
 * without ever touching regular sandbox slots (:sandbox_slot_0..9) or :sandbox_overflow.
 *
 * Platform note: Android allows WebView.setDataDirectorySuffix() only once per OS process.
 * Simultaneous Secret sessions in :sandbox_secret therefore isolate cookies/storage via
 * unique per-session WebViewCompat ProfileStore profiles when MULTI_PROFILE is supported,
 * and fail closed against concurrent launches when it is not.
 */
object SecretSessionCleaner {
    private const val SECRET_SUFFIX_PREFIX = "sandbox_secret"
    private const val SECRET_PROFILE_PREFIX = "secret_ephemeral"

    private val lock = Any()
    private val activeSessionIds = LinkedHashSet<String>()
    private var activeProcessSuffix: String? = null

    fun generateSessionSuffix(
        sessionId: String = UUID.randomUUID().toString()
    ): String {
        val safeId = sessionId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return "${SECRET_SUFFIX_PREFIX}_$safeId"
    }

    fun secretProfileNameForSession(sessionId: String): String {
        val safeId = sessionId.replace(Regex("[^a-zA-Z0-9_]"), "_")
            .ifBlank { UUID.randomUUID().toString().replace("-", "_") }
        return "${SECRET_PROFILE_PREFIX}_$safeId"
    }

    fun registerActiveSession(sessionId: String): Int = synchronized(lock) {
        activeSessionIds.add(sessionId)
        activeSessionIds.size
    }

    fun unregisterActiveSession(sessionId: String): Int = synchronized(lock) {
        activeSessionIds.remove(sessionId)
        activeSessionIds.size
    }

    fun getActiveSessionCount(): Int = synchronized(lock) { activeSessionIds.size }

    fun getActiveSessionIds(): Set<String> = synchronized(lock) { activeSessionIds.toSet() }

    fun recordProcessDataSuffix(suffix: String): String = synchronized(lock) {
        if (activeProcessSuffix == null) {
            activeProcessSuffix = suffix
        }
        activeProcessSuffix!!
    }

    fun getProcessDataSuffix(): String? = synchronized(lock) { activeProcessSuffix }

    fun resolveIsolationMode(
        isMultiProfileSupported: Boolean,
        activeSessionCount: Int
    ): SecretIsolationMode {
        return when {
            isMultiProfileSupported -> SecretIsolationMode.PER_SESSION_PROFILE
            activeSessionCount <= 1 -> SecretIsolationMode.SINGLE_SESSION_FALLBACK
            else -> SecretIsolationMode.BLOCKED_CONCURRENT_SESSION
        }
    }

    fun clearStateForTest() = synchronized(lock) {
        activeSessionIds.clear()
        activeProcessSuffix = null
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
     * Safe to invoke asynchronously on main browser startup after force-stop or process death.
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
