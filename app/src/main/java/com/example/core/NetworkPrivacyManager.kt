package com.example.core

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class DohResolver(
    val id: String,
    val label: String,
    val privateDnsHostname: String,
    val dohJsonEndpoint: String,
    val description: String
)

data class DohProbeResult(
    val resolverLabel: String,
    val success: Boolean,
    val latencyMs: Long,
    val message: String
)

data class KnownVpnApp(
    val displayName: String,
    val packageName: String,
    val installed: Boolean
)

/**
 * Monitors real Android OS VPN connectivity via [ConnectivityManager] and provides
 * DNS-over-HTTPS verification plus safe handoff to installed VPN apps and system settings.
 */
class NetworkPrivacyManager(private val context: Context) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _isVpnActive = MutableStateFlow(checkVpnActiveNow())
    val isVpnActive: StateFlow<Boolean> = _isVpnActive.asStateFlow()

    private var callbackRegistered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isVpnActive.value = checkVpnActiveNow()
        }

        override fun onLost(network: Network) {
            _isVpnActive.value = checkVpnActiveNow()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            _isVpnActive.value = checkVpnActiveNow()
        }
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    fun startMonitoring() {
        if (callbackRegistered) return
        try {
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            connectivityManager.registerNetworkCallback(request, networkCallback)
            callbackRegistered = true
        } catch (_: Exception) {
            // Fall back to one-shot state check
        }
        _isVpnActive.value = checkVpnActiveNow()
    }

    fun stopMonitoring() {
        if (!callbackRegistered) return
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {
            // Already unregistered
        }
        callbackRegistered = false
    }

    fun refreshVpnStatus() {
        _isVpnActive.value = checkVpnActiveNow()
    }

    fun checkVpnActiveNow(): Boolean {
        return try {
            @Suppress("DEPRECATION")
            connectivityManager.allNetworks.any { network ->
                val caps = connectivityManager.getNetworkCapabilities(network)
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
        } catch (_: Exception) {
            false
        }
    }

    data class PrivateDnsStatus(
        val isActive: Boolean,
        val hostname: String?
    )

    fun checkPrivateDnsStatusNow(): PrivateDnsStatus {
        return try {
            val activeNetwork = connectivityManager.activeNetwork ?: return PrivateDnsStatus(false, null)
            val lp = connectivityManager.getLinkProperties(activeNetwork) ?: return PrivateDnsStatus(false, null)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PrivateDnsStatus(
                    isActive = lp.isPrivateDnsActive,
                    hostname = lp.privateDnsServerName
                )
            } else {
                PrivateDnsStatus(false, null)
            }
        } catch (_: Exception) {
            PrivateDnsStatus(false, null)
        }
    }

    suspend fun testDohResolver(resolver: DohResolver): DohProbeResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        return@withContext try {
            val req = Request.Builder()
                .url("${resolver.dohJsonEndpoint}?name=example.com&type=A")
                .header("Accept", "application/dns-json")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val elapsed = System.currentTimeMillis() - startMs
                if (resp.isSuccessful) {
                    DohProbeResult(
                        resolverLabel = resolver.label,
                        success = true,
                        latencyMs = elapsed,
                        message = "Reachable in ${elapsed} ms (HTTPS encrypted)"
                    )
                } else {
                    DohProbeResult(
                        resolverLabel = resolver.label,
                        success = false,
                        latencyMs = elapsed,
                        message = "HTTP ${resp.code} from ${resolver.label}"
                    )
                }
            }
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - startMs
            DohProbeResult(
                resolverLabel = resolver.label,
                success = false,
                latencyMs = elapsed,
                message = "Could not reach ${resolver.label}: ${e.localizedMessage ?: "Network error"}"
            )
        }
    }

    fun getKnownVpnApps(): List<KnownVpnApp> {
        val candidates = listOf(
            "WireGuard" to "com.wireguard.android",
            "Proton VPN" to "ch.protonvpn.android",
            "Mullvad VPN" to "net.mullvad.mullvadvpn",
            "Orbot (Tor)" to "org.torproject.android",
            "1.1.1.1 WARP" to "com.cloudflare.onedotonedotonedotone"
        )
        val pm = context.packageManager
        return candidates.map { (name, pkg) ->
            val installed = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                true
            } catch (_: Exception) {
                false
            }
            KnownVpnApp(displayName = name, packageName = pkg, installed = installed)
        }
    }

    fun launchVpnApp(packageName: String): Boolean {
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openSystemVpnSettings(): Boolean {
        val candidates = listOf(
            Intent(Settings.ACTION_VPN_SETTINGS),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        return tryStartFirst(candidates)
    }

    fun openPrivateDnsSettings(): Boolean {
        val candidates = listOf(
            Intent("android.settings.NETWORK_OPERATOR_SETTINGS"),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        // Android 9+ Private DNS lives inside Network & Internet / More connection settings
        return tryStartFirst(
            listOf(Intent("android.settings.WIRELESS_SETTINGS")) + candidates
        )
    }

    private fun tryStartFirst(intents: List<Intent>): Boolean {
        for (intent in intents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
                // try next fallback
            } catch (_: Exception) {
                // try next fallback
            }
        }
        return false
    }

    companion object {
        val resolvers: List<DohResolver> = listOf(
            DohResolver(
                id = "cloudflare",
                label = "Cloudflare",
                privateDnsHostname = "1dot1dot1dot1.cloudflare-dns.com",
                dohJsonEndpoint = "https://cloudflare-dns.com/dns-query",
                description = "Fast, zero-logging encrypted DNS"
            ),
            DohResolver(
                id = "quad9",
                label = "Quad9",
                privateDnsHostname = "dns.quad9.net",
                dohJsonEndpoint = "https://dns.quad9.net:5053/dns-query",
                description = "Security-focused with malware blocking"
            ),
            DohResolver(
                id = "adguard",
                label = "AdGuard DNS",
                privateDnsHostname = "dns.adguard-dns.com",
                dohJsonEndpoint = "https://dns.adguard-dns.com/dns-query",
                description = "System-wide ad & tracker blocking"
            )
        )

        const val POLICY_INHERIT = "INHERIT"
        const val DNS_DISABLED = "DISABLED"
        const val VPN_ENABLED = "ENABLED"
        const val VPN_DISABLED = "DISABLED"

        fun resolveEffectiveDns(
            perAppOverride: String?,
            mainDnsEnabled: Boolean,
            mainResolverId: String
        ): String {
            val raw = perAppOverride?.trim().orEmpty()
            return when {
                raw.equals(DNS_DISABLED, ignoreCase = true) -> DNS_DISABLED
                raw.isBlank() || raw.equals(POLICY_INHERIT, ignoreCase = true) ->
                    if (mainDnsEnabled) mainResolverId else DNS_DISABLED
                resolvers.any { it.id == raw } -> raw
                else -> if (mainDnsEnabled) mainResolverId else DNS_DISABLED
            }
        }

        fun isEffectiveVpnEnabled(
            perAppPolicy: String?,
            mainVpnEnabled: Boolean
        ): Boolean {
            val raw = perAppPolicy?.trim().orEmpty()
            return when {
                raw.equals(VPN_DISABLED, ignoreCase = true) -> false
                raw.equals(VPN_ENABLED, ignoreCase = true) -> true
                else -> mainVpnEnabled
            }
        }

        fun getResolverById(id: String?): DohResolver {
            return resolvers.firstOrNull { it.id == id } ?: resolvers.first()
        }
    }
}
