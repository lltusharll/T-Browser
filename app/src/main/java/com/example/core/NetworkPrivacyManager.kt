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
    val message: String,
    val isReachabilityProbeOnly: Boolean = true
)

data class KnownVpnApp(
    val displayName: String,
    val packageName: String,
    val installed: Boolean
)

enum class DnsEnforcementStatus {
    OS_PRIVATE_DNS_MATCHES_SELECTED,
    OS_PRIVATE_DNS_OTHER,
    OS_DEFAULT_UNVERIFIED,
    UNKNOWN_UNAVAILABLE
}

data class PrivateDnsStatus(
    val isActive: Boolean,
    val hostname: String?,
    val statusKnown: Boolean = true
)

data class VpnStatus(
    val isSystemVpnConnected: Boolean,
    val isAppRoutedVerified: Boolean = false,
    val statusKnown: Boolean = true,
    val summary: String
)

data class PrivacyDiagnosticSummary(
    val configuredResolverLabel: String,
    val dohEndpointReachable: Boolean?,
    val privateDnsStatus: PrivateDnsStatus,
    val dnsEnforcementStatus: DnsEnforcementStatus,
    val dnsSummary: String,
    val vpnStatus: VpnStatus
)

/**
 * Monitors real Android OS VPN connectivity via [ConnectivityManager] and reports
 * DNS-over-HTTPS endpoint reachability strictly separately from OS Private DNS status
 * and actual WebView traffic enforcement.
 */
class NetworkPrivacyManager(private val context: Context) {
    private val connectivityManager: ConnectivityManager? =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _vpnStatus = MutableStateFlow(checkVpnStatusNow())
    val vpnStatus: StateFlow<VpnStatus> = _vpnStatus.asStateFlow()

    private val _isVpnActive = MutableStateFlow(_vpnStatus.value.isSystemVpnConnected)
    val isVpnActive: StateFlow<Boolean> = _isVpnActive.asStateFlow()

    private var callbackRegistered = false

    val isCallbackRegistered: Boolean
        get() = callbackRegistered

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshVpnStatus()
        }

        override fun onLost(network: Network) {
            refreshVpnStatus()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            refreshVpnStatus()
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
        val cm = connectivityManager
        if (cm != null) {
            try {
                val request = NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                    .build()
                cm.registerNetworkCallback(request, networkCallback)
                callbackRegistered = true
            } catch (_: Exception) {
                // Restricted network API or callback limit; keep one-shot polling state
                callbackRegistered = false
            }
        }
        refreshVpnStatus()
    }

    fun stopMonitoring() {
        if (!callbackRegistered) return
        try {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {
            // Already unregistered
        }
        callbackRegistered = false
    }

    fun refreshVpnStatus() {
        val status = checkVpnStatusNow()
        _vpnStatus.value = status
        _isVpnActive.value = status.isSystemVpnConnected
    }

    fun checkVpnActiveNow(): Boolean = checkVpnStatusNow().isSystemVpnConnected

    fun checkVpnStatusNow(): VpnStatus {
        val cm = connectivityManager ?: return VpnStatus(
            isSystemVpnConnected = false,
            isAppRoutedVerified = false,
            statusKnown = false,
            summary = "VPN status unavailable (system network service missing)"
        )
        return try {
            @Suppress("DEPRECATION")
            val hasVpn = cm.allNetworks.any { network ->
                val caps = cm.getNetworkCapabilities(network)
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
            if (hasVpn) {
                VpnStatus(
                    isSystemVpnConnected = true,
                    isAppRoutedVerified = false,
                    statusKnown = true,
                    summary = "System VPN detected (per-app split-tunnel routing cannot be verified)"
                )
            } else {
                VpnStatus(
                    isSystemVpnConnected = false,
                    isAppRoutedVerified = false,
                    statusKnown = true,
                    summary = "No system VPN tunnel detected"
                )
            }
        } catch (_: Exception) {
            VpnStatus(
                isSystemVpnConnected = false,
                isAppRoutedVerified = false,
                statusKnown = false,
                summary = "VPN status unavailable (restricted network access)"
            )
        }
    }

    fun checkPrivateDnsStatusNow(): PrivateDnsStatus {
        val cm = connectivityManager ?: return PrivateDnsStatus(false, null, statusKnown = false)
        return try {
            val activeNetwork = cm.activeNetwork ?: return PrivateDnsStatus(false, null, statusKnown = false)
            val lp = cm.getLinkProperties(activeNetwork) ?: return PrivateDnsStatus(false, null, statusKnown = false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PrivateDnsStatus(
                    isActive = lp.isPrivateDnsActive,
                    hostname = lp.privateDnsServerName,
                    statusKnown = true
                )
            } else {
                PrivateDnsStatus(isActive = false, hostname = null, statusKnown = false)
            }
        } catch (_: Exception) {
            PrivateDnsStatus(isActive = false, hostname = null, statusKnown = false)
        }
    }

    fun buildDiagnosticSummary(
        selectedResolver: DohResolver,
        lastProbeResult: DohProbeResult?
    ): PrivacyDiagnosticSummary {
        val privateDns = checkPrivateDnsStatusNow()
        val vpn = checkVpnStatusNow()
        val matchingProbe = lastProbeResult?.takeIf {
            it.resolverLabel.equals(selectedResolver.label, ignoreCase = true)
        }
        return buildPrivacyDiagnosticSummary(
            selectedResolver = selectedResolver,
            dohProbeResult = matchingProbe,
            privateDnsStatus = privateDns,
            vpnStatus = vpn
        )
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
                        message = "Endpoint reachable in ${elapsed} ms (probe only — does not prove browser DNS enforcement)",
                        isReachabilityProbeOnly = true
                    )
                } else {
                    DohProbeResult(
                        resolverLabel = resolver.label,
                        success = false,
                        latencyMs = elapsed,
                        message = "Endpoint returned HTTP ${resp.code} from ${resolver.label}",
                        isReachabilityProbeOnly = true
                    )
                }
            }
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - startMs
            DohProbeResult(
                resolverLabel = resolver.label,
                success = false,
                latencyMs = elapsed,
                message = "Endpoint unreachable (${resolver.label}): ${e.localizedMessage ?: "Network error"}",
                isReachabilityProbeOnly = true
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

        fun resolveDnsEnforcementStatus(
            selectedResolver: DohResolver,
            privateDnsStatus: PrivateDnsStatus
        ): DnsEnforcementStatus {
            if (!privateDnsStatus.statusKnown) return DnsEnforcementStatus.UNKNOWN_UNAVAILABLE
            if (!privateDnsStatus.isActive) return DnsEnforcementStatus.OS_DEFAULT_UNVERIFIED
            val activeHost = privateDnsStatus.hostname?.trim().orEmpty()
            return if (activeHost.equals(selectedResolver.privateDnsHostname, ignoreCase = true)) {
                DnsEnforcementStatus.OS_PRIVATE_DNS_MATCHES_SELECTED
            } else {
                DnsEnforcementStatus.OS_PRIVATE_DNS_OTHER
            }
        }

        fun buildPrivacyDiagnosticSummary(
            selectedResolver: DohResolver,
            dohProbeResult: DohProbeResult?,
            privateDnsStatus: PrivateDnsStatus,
            vpnStatus: VpnStatus
        ): PrivacyDiagnosticSummary {
            val enforcement = resolveDnsEnforcementStatus(selectedResolver, privateDnsStatus)
            val dnsSummary = when (enforcement) {
                DnsEnforcementStatus.OS_PRIVATE_DNS_MATCHES_SELECTED ->
                    "OS Private DNS active with ${selectedResolver.privateDnsHostname}"
                DnsEnforcementStatus.OS_PRIVATE_DNS_OTHER ->
                    "OS Private DNS active (${privateDnsStatus.hostname ?: "automatic"}), not ${selectedResolver.label}"
                DnsEnforcementStatus.OS_DEFAULT_UNVERIFIED ->
                    "Using OS/network DNS (selected DoH profile is not enforced inside WebView)"
                DnsEnforcementStatus.UNKNOWN_UNAVAILABLE ->
                    "OS Private DNS status unavailable on this Android version or restricted network"
            }
            return PrivacyDiagnosticSummary(
                configuredResolverLabel = selectedResolver.label,
                dohEndpointReachable = dohProbeResult?.success,
                privateDnsStatus = privateDnsStatus,
                dnsEnforcementStatus = enforcement,
                dnsSummary = dnsSummary,
                vpnStatus = vpnStatus
            )
        }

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
