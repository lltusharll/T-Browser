package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.DohProbeResult
import com.example.core.DohResolver
import com.example.core.KnownVpnApp
import com.example.core.NetworkPrivacyManager
import com.example.core.SearchEngine
import com.example.core.SecurityLevel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ShieldGreen
import com.example.ui.theme.SpaceGroteskFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    adBlockEnabled: Boolean,
    httpsOnlyMode: Boolean,
    defaultSecurityLevel: SecurityLevel,
    blockedCount: Int,
    vpnEnabled: Boolean,
    isVpnActive: Boolean,
    knownVpnApps: List<KnownVpnApp>,
    dnsEnabled: Boolean,
    selectedDohResolverId: String,
    dohProbeResult: DohProbeResult?,
    isProbingDoh: Boolean,
    forceDarkWeb: Boolean,
    desktopModeEnabled: Boolean,
    softwareRendering: Boolean,
    defaultSearchEngine: SearchEngine,
    autoRouteIsolatedLinks: Boolean,
    onToggleAdBlock: (Boolean) -> Unit,
    onToggleHttpsOnly: (Boolean) -> Unit,
    onSelectDefaultSecurityLevel: (SecurityLevel) -> Unit,
    onToggleVpnEnabled: (Boolean) -> Unit,
    onToggleDnsEnabled: (Boolean) -> Unit,
    onSelectDohResolver: (DohResolver) -> Unit,
    onRunDohProbe: () -> Unit,
    onLaunchVpnApp: (String) -> Boolean,
    onOpenVpnSettings: () -> Unit,
    onOpenPrivateDnsSettings: () -> Unit,
    onToggleForceDarkWeb: (Boolean) -> Unit,
    onToggleDesktopMode: (Boolean) -> Unit,
    onToggleSoftwareRendering: (Boolean) -> Unit,
    onSelectSearchEngine: (SearchEngine) -> Unit,
    onToggleAutoRouteIsolatedLinks: (Boolean) -> Unit,
    onExportAppsBackup: () -> Unit,
    onImportAppsBackup: () -> Unit,
    onClearAllData: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var showClearDataDialog by remember { mutableStateOf(false) }
    val selectedResolver = NetworkPrivacyManager.getResolverById(selectedDohResolverId)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "settings",
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 22.sp,
                        letterSpacing = (-0.6).sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 580.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                // === NETWORK & PRIVACY ===
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        GroupTitle(
                            title = "Privacy & network",
                            subtitle = when {
                                !vpnEnabled -> "vpn off · ${if (dnsEnabled) "dns diagnostics on" else "dns off"}"
                                isVpnActive -> "system vpn detected (per-app unverified)"
                                else -> "no system vpn tunnel"
                            }
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlatSwitchRow(
                            title = "HTTPS-Only Mode",
                            subtitle = "Upgrade plain HTTP links before connecting",
                            checked = httpsOnlyMode,
                            tag = "setting_https_only",
                            onCheckedChange = onToggleHttpsOnly
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        FlatSwitchRow(
                            title = "Ad & Tracker Blocker",
                            subtitle = if (adBlockEnabled) "$blockedCount blocked this session" else "Paused",
                            checked = adBlockEnabled,
                            tag = "setting_adblock",
                            onCheckedChange = onToggleAdBlock
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Default isolated app security", style = MaterialTheme.typography.bodyLarge)
                            SegmentedOptionRow(
                                options = SecurityLevel.entries.map { it.label },
                                selectedIndex = SecurityLevel.entries.indexOf(defaultSecurityLevel),
                                tagPrefix = "default_sec_",
                                tagKeys = SecurityLevel.entries.map { it.id.lowercase() },
                                onSelect = { idx -> onSelectDefaultSecurityLevel(SecurityLevel.entries[idx]) }
                            )
                            Text(
                                text = defaultSecurityLevel.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // VPN toggle + quick handoff row
                        val installedVpns = knownVpnApps.filter { it.installed }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FlatSwitchRow(
                                title = "VPN integration",
                                subtitle = when {
                                    !vpnEnabled -> "Disabled — VPN status monitoring & app prompts off"
                                    isVpnActive -> "System VPN detected (per-app routing unverified)"
                                    else -> "Ready — launch external VPN or check status"
                                },
                                checked = vpnEnabled,
                                tag = "setting_vpn_enabled",
                                onCheckedChange = onToggleVpnEnabled
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (vpnEnabled) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .background(
                                                if (isVpnActive) ShieldGreen else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                                CircleShape
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    text = if (vpnEnabled) {
                                        if (isVpnActive) "System tunnel active; split-tunnel routing cannot be verified" else "External VPN handoff"
                                    } else {
                                        "Manage OS VPN in Android Settings"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = onOpenVpnSettings,
                                    modifier = Modifier.testTag("open_vpn_settings_button")
                                ) {
                                    Text("System VPN")
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                }
                            }
                            if (vpnEnabled && installedVpns.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    installedVpns.forEach { vpn ->
                                        OutlinedButton(
                                            shape = RoundedCornerShape(10.dp),
                                            onClick = {
                                                if (!onLaunchVpnApp(vpn.packageName)) {
                                                    Toast.makeText(context, "Could not launch ${vpn.displayName}", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        ) {
                                            Text(vpn.displayName, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // Encrypted DNS / DoH diagnostics & OS Private DNS status
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FlatSwitchRow(
                                title = "Encrypted DNS diagnostics",
                                subtitle = if (dnsEnabled) "DoH probe profiles active (${selectedResolver.label})" else "Disabled",
                                checked = dnsEnabled,
                                tag = "setting_dns_enabled",
                                onCheckedChange = onToggleDnsEnabled
                            )
                            if (dnsEnabled) {
                                SegmentedOptionRow(
                                    options = NetworkPrivacyManager.resolvers.map { it.label },
                                    selectedIndex = NetworkPrivacyManager.resolvers.indexOfFirst { it.id == selectedDohResolverId }.coerceAtLeast(0),
                                    tagPrefix = "doh_",
                                    tagKeys = NetworkPrivacyManager.resolvers.map { it.id },
                                    onSelect = { idx -> onSelectDohResolver(NetworkPrivacyManager.resolvers[idx]) }
                                )
                                val diagnostic = remember(context, selectedResolver, dohProbeResult) {
                                    NetworkPrivacyManager(context).buildDiagnosticSummary(selectedResolver, dohProbeResult)
                                }
                                Text(
                                    text = "Configured resolver: ${diagnostic.configuredResolverLabel}\n" +
                                        "Browser DNS: ${diagnostic.dnsSummary}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (
                                        diagnostic.dnsEnforcementStatus == com.example.core.DnsEnforcementStatus.OS_PRIVATE_DNS_MATCHES_SELECTED
                                    ) {
                                        ShieldGreen
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = selectedResolver.privateDnsHostname,
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = {
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cb.setPrimaryClip(ClipData.newPlainText("Private DNS", selectedResolver.privateDnsHostname))
                                        Toast.makeText(context, "Copied DNS hostname", Toast.LENGTH_SHORT).show()
                                    }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy hostname", modifier = Modifier.size(16.dp))
                                    }
                                }
                                dohProbeResult?.let { res ->
                                    Text(
                                        text = "${if (res.success) "✓" else "✕"} ${res.message}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = if (res.success) ShieldGreen else MaterialTheme.colorScheme.error
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = onRunDohProbe,
                                        enabled = !isProbingDoh,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).testTag("test_doh_button")
                                    ) {
                                        if (isProbingDoh) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }
                                        Text(if (isProbingDoh) "Testing" else "Test DoH Reachability")
                                    }
                                    OutlinedButton(
                                        onClick = onOpenPrivateDnsSettings,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).testTag("open_private_dns_button")
                                    ) {
                                        Text("Private DNS")
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "System Private DNS can be managed in Android settings.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = onOpenPrivateDnsSettings,
                                        modifier = Modifier.testTag("open_private_dns_button")
                                    ) {
                                        Text("Private DNS")
                                    }
                                }
                            }
                        }
                    }
                }

                item { HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant) }

                // === BROWSING ===
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        GroupTitle("Browsing", "defaults for normal tabs")
                        Spacer(modifier = Modifier.height(6.dp))
                        FlatSwitchRow(
                            title = "Force dark web pages",
                            subtitle = "Invert bright pages in dark mode",
                            checked = forceDarkWeb,
                            tag = "setting_force_dark_web",
                            onCheckedChange = onToggleForceDarkWeb
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        FlatSwitchRow(
                            title = "Desktop site mode",
                            subtitle = "Send desktop UA, client hints, and viewport",
                            checked = desktopModeEnabled,
                            tag = "setting_desktop_mode",
                            onCheckedChange = onToggleDesktopMode
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        FlatSwitchRow(
                            title = "Software rendering",
                            subtitle = "Compatibility fallback if GPU glitches occur",
                            checked = softwareRendering,
                            tag = "setting_software_render",
                            onCheckedChange = onToggleSoftwareRendering
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        FlatSwitchRow(
                            title = "Auto-open links in isolated apps",
                            subtitle = "External links matching an isolated domain open in that container",
                            checked = autoRouteIsolatedLinks,
                            tag = "setting_auto_route_links",
                            onCheckedChange = onToggleAutoRouteIsolatedLinks
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Search engine", style = MaterialTheme.typography.bodyLarge)
                            SegmentedOptionRow(
                                options = SearchEngine.entries.map { it.displayName },
                                selectedIndex = SearchEngine.entries.indexOf(defaultSearchEngine),
                                tagPrefix = "engine_",
                                tagKeys = SearchEngine.entries.map { it.name.lowercase() },
                                onSelect = { idx -> onSelectSearchEngine(SearchEngine.entries[idx]) }
                            )
                        }
                    }
                }

                item { HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant) }

                // === STORAGE & HARDENING SUMMARY ===
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        GroupTitle("Safeguards & data", "cloud backup disabled")
                        Text(
                            text = "Strict TLS verification, blocked mixed content, sanitized external links, no WebView metrics, and zero cross-app storage sharing are permanently enforced.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onExportAppsBackup,
                                shape = CircleShape,
                                modifier = Modifier.weight(1f).testTag("setting_export_backup")
                            ) {
                                Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Export apps")
                            }
                            OutlinedButton(
                                onClick = onImportAppsBackup,
                                shape = CircleShape,
                                modifier = Modifier.weight(1f).testTag("setting_import_backup")
                            ) {
                                Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Restore apps")
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showClearDataDialog = true }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Clear main browser data",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = "Leaves isolated apps and bookmarks untouched",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }

    if (showClearDataDialog) {
        AlertDialog(
            onDismissRequest = { showClearDataDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Clear browser data?") },
            text = { Text("Removes history, main-browser cookies, and cached storage. Sandboxed apps stay isolated.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDataDialog = false
                        onClearAllData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDataDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun GroupTitle(title: String, subtitle: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text = title, style = MaterialTheme.typography.titleLarge)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 2.dp)
        )
    }
}

@Composable
private fun FlatSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 10.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SegmentedOptionRow(
    options: List<String>,
    selectedIndex: Int,
    tagPrefix: String,
    tagKeys: List<String>,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Surface(
                onClick = { onSelect(index) },
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.background else Color.Transparent,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .testTag("$tagPrefix${tagKeys.getOrElse(index) { index.toString() }}")
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.onBackground
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
