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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DesktopMac
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Https
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.DohProbeResult
import com.example.core.DohResolver
import com.example.core.KnownVpnApp
import com.example.core.NetworkPrivacyManager
import com.example.core.SearchEngine
import com.example.ui.theme.AccentPalette
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ShieldGreen
import com.example.ui.theme.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    adBlockEnabled: Boolean,
    httpsOnlyMode: Boolean,
    blockedCount: Int,
    isVpnActive: Boolean,
    knownVpnApps: List<KnownVpnApp>,
    selectedDohResolverId: String,
    dohProbeResult: DohProbeResult?,
    isProbingDoh: Boolean,
    themeMode: ThemeMode,
    accentPalette: AccentPalette,
    forceDarkWeb: Boolean,
    desktopModeEnabled: Boolean,
    softwareRendering: Boolean,
    defaultSearchEngine: SearchEngine,
    onToggleAdBlock: (Boolean) -> Unit,
    onToggleHttpsOnly: (Boolean) -> Unit,
    onSelectDohResolver: (DohResolver) -> Unit,
    onRunDohProbe: () -> Unit,
    onLaunchVpnApp: (String) -> Boolean,
    onOpenVpnSettings: () -> Unit,
    onOpenPrivateDnsSettings: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectAccentPalette: (AccentPalette) -> Unit,
    onToggleForceDarkWeb: (Boolean) -> Unit,
    onToggleDesktopMode: (Boolean) -> Unit,
    onToggleSoftwareRendering: (Boolean) -> Unit,
    onSelectSearchEngine: (SearchEngine) -> Unit,
    onClearAllData: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var showClearDataDialog by remember { mutableStateOf(false) }
    val selectedResolver = NetworkPrivacyManager.getResolverById(selectedDohResolverId)
    val isDarkPreview = themeMode != ThemeMode.LIGHT

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings & Themes", style = MaterialTheme.typography.titleLarge) },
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
                    .widthIn(max = 600.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // === SECTION: THEMES & COLOR PALETTE ===
                item { SectionHeader("Color Palette & Surface") }

                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("Accent Color", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        accentPalette.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AccentPalette.entries.forEach { palette ->
                                    val selected = accentPalette == palette
                                    val swatchColor = if (isDarkPreview) palette.swatchDark else palette.swatchLight
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { onSelectAccentPalette(palette) }
                                            .padding(horizontal = 6.dp, vertical = 6.dp)
                                            .testTag("palette_${palette.name.lowercase()}")
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.Transparent,
                                            border = BorderStroke(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) swatchColor else MaterialTheme.colorScheme.outlineVariant
                                            ),
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(4.dp)
                                                    .clip(CircleShape)
                                                    .background(swatchColor),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (selected) {
                                                    Icon(
                                                        Icons.Default.Check,
                                                        contentDescription = "Selected",
                                                        tint = if (isDarkPreview) Color(0xFF121612) else Color.White,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = palette.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ThemeMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = themeMode == mode,
                                        onClick = { onSelectThemeMode(mode) },
                                        label = { Text(mode.label) },
                                        modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }

                // === SECTION: PRIVACY & SECURITY ===
                item { SectionHeader("Privacy & Security") }
                item {
                    SettingCardSwitch(
                        icon = Icons.Default.Https,
                        title = "HTTPS-Only Mode",
                        subtitle = "Automatically upgrade plain HTTP links to encrypted HTTPS",
                        checked = httpsOnlyMode,
                        tag = "setting_https_only",
                        onCheckedChange = onToggleHttpsOnly
                    )
                }
                item {
                    SettingCardSwitch(
                        icon = Icons.Default.Block,
                        title = "Ad & Tracker Blocker",
                        subtitle = if (adBlockEnabled) "Domain-level blocking active ($blockedCount blocked this session)" else "Disabled",
                        checked = adBlockEnabled,
                        tag = "setting_adblock",
                        onCheckedChange = onToggleAdBlock
                    )
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = ShieldGreen, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Always-On Safeguards", style = MaterialTheme.typography.titleSmall)
                            }
                            Text(
                                text = "• 3rd-party cookies & mixed HTTP/HTTPS content blocked\n" +
                                    "• Invalid TLS certificates rejected strictly\n" +
                                    "• Local file/content URIs & WebView telemetry disabled\n" +
                                    "• External intent links sanitized before opening\n" +
                                    "• Ephemeral incognito profiles & cloud backup disabled",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // === SECTION: REAL VPN & ENCRYPTED DNS (DoH) ===
                item { SectionHeader("VPN & Encrypted DNS (DoH)") }

                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (isVpnActive) ShieldGreen.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Shield,
                                    contentDescription = null,
                                    tint = if (isVpnActive) ShieldGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(26.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isVpnActive) "OS VPN Connected" else "No VPN Active",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isVpnActive) ShieldGreen else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (isVpnActive) "Live Android TRANSPORT_VPN detected across all containers."
                                        else "Launch an installed VPN app or open system VPN settings.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            val installedVpns = knownVpnApps.filter { it.installed }
                            if (installedVpns.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    installedVpns.forEach { vpn ->
                                        OutlinedButton(
                                            onClick = {
                                                if (!onLaunchVpnApp(vpn.packageName)) {
                                                    Toast.makeText(context, "Could not launch ${vpn.displayName}", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(vpn.displayName)
                                        }
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = onOpenVpnSettings,
                                modifier = Modifier.fillMaxWidth().testTag("open_vpn_settings_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Open Android VPN Settings")
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("DNS-over-HTTPS & Private DNS", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "Verify encrypted resolver reachability or copy a hostname into Android Private DNS.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                NetworkPrivacyManager.resolvers.forEach { resolver ->
                                    FilterChip(
                                        selected = resolver.id == selectedDohResolverId,
                                        onClick = { onSelectDohResolver(resolver) },
                                        label = { Text(resolver.label) }
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = selectedResolver.privateDnsHostname,
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = selectedResolver.description,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = {
                                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cb.setPrimaryClip(ClipData.newPlainText("Private DNS", selectedResolver.privateDnsHostname))
                                        Toast.makeText(context, "Copied DNS hostname", Toast.LENGTH_SHORT).show()
                                    }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy DNS hostname", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }

                            dohProbeResult?.let { res ->
                                Text(
                                    text = "${if (res.success) "✓" else "✕"} ${res.message}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (res.success) ShieldGreen else MaterialTheme.colorScheme.error
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onRunDohProbe,
                                    enabled = !isProbingDoh,
                                    modifier = Modifier.weight(1f).testTag("test_doh_button")
                                ) {
                                    if (isProbingDoh) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text(if (isProbingDoh) "Testing..." else "Test DoH")
                                }
                                OutlinedButton(
                                    onClick = onOpenPrivateDnsSettings,
                                    modifier = Modifier.weight(1f).testTag("open_private_dns_button")
                                ) {
                                    Text("DNS Settings")
                                }
                            }
                        }
                    }
                }

                // === SECTION: BROWSING ===
                item { SectionHeader("Browsing Preferences") }
                item {
                    SettingCardSwitch(
                        icon = Icons.Default.DarkMode,
                        title = "Force Dark Web Pages",
                        subtitle = "Apply algorithmic dark mode inside websites",
                        checked = forceDarkWeb,
                        tag = "setting_force_dark_web",
                        onCheckedChange = onToggleForceDarkWeb
                    )
                }
                item {
                    SettingCardSwitch(
                        icon = Icons.Default.DesktopMac,
                        title = "Desktop Site Mode",
                        subtitle = "Request desktop pages in main browser tabs",
                        checked = desktopModeEnabled,
                        tag = "setting_desktop_mode",
                        onCheckedChange = onToggleDesktopMode
                    )
                }
                item {
                    SettingCardSwitch(
                        icon = Icons.Default.Memory,
                        title = "Software Rendering (Compatibility)",
                        subtitle = "Off = smooth GPU acceleration. Turn on only if an emulator hangs.",
                        checked = softwareRendering,
                        tag = "setting_software_render",
                        onCheckedChange = onToggleSoftwareRendering
                    )
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Default Search Engine", style = MaterialTheme.typography.titleMedium)
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SearchEngine.entries.forEach { engine ->
                                    FilterChip(
                                        selected = defaultSearchEngine == engine,
                                        onClick = { onSelectSearchEngine(engine) },
                                        label = { Text(engine.displayName) }
                                    )
                                }
                            }
                        }
                    }
                }

                // === SECTION: DATA ===
                item { SectionHeader("Data & Storage") }
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showClearDataDialog = true }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Clear Main Browser Data", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Text(
                                    "Clears history, cookies, and web storage. Sandboxed apps stay isolated. Cloud backup is OFF.",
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
            title = { Text("Clear Main Browser Data?") },
            text = {
                Text("Deletes browsing history, main-browser cookies, and cached web storage. Isolated sandboxed app containers are unaffected.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDataDialog = false
                        onClearAllData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Clear Data")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDataDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 6.dp, start = 4.dp)
    )
}

@Composable
private fun SettingCardSwitch(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onCheckedChange(!checked) }
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
