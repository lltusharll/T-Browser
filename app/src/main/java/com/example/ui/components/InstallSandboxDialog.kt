package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.NetworkPrivacyManager
import com.example.core.PwaMetadata
import com.example.core.SecurityLevel
import com.example.core.ShortcutIconRenderer
import com.example.core.SiteSecurityConfig
import com.example.data.SandboxedAppEntity
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ShieldGreen
import com.example.ui.theme.ThemeMode

data class InstallSandboxRequest(
    val name: String,
    val url: String,
    val emoji: String,
    val colorHex: String,
    val iconPath: String?,
    val securityLevel: String,
    val themeModeOverride: String,
    val immersiveFullscreen: Boolean,
    val adBlock: Boolean,
    val desktopDefault: Boolean,
    val originLock: Boolean,
    val allowCam: Boolean,
    val allowMic: Boolean,
    val allowLoc: Boolean,
    val allowFiles: Boolean,
    val blockScreenshots: Boolean,
    val biometricLockEnabled: Boolean = false,
    val autoWipeOnClose: Boolean = false,
    val dnsOverride: String = NetworkPrivacyManager.POLICY_INHERIT,
    val vpnPolicy: String = NetworkPrivacyManager.POLICY_INHERIT,
    val copyCurrentCookiesOnce: Boolean,
    val pinToHome: Boolean
)

@Composable
fun InstallSandboxDialog(
    initialUrl: String,
    initialTitle: String,
    defaultSecurityLevel: SecurityLevel = SecurityLevel.BALANCED,
    existingApp: SandboxedAppEntity? = null,
    onFetchMetadata: suspend (String, String) -> PwaMetadata,
    onDismiss: () -> Unit,
    onConfirm: (InstallSandboxRequest) -> Unit
) {
    val startLevel = remember(existingApp, defaultSecurityLevel) {
        val raw = existingApp?.securityLevel
        if (raw.isNullOrBlank() || raw == "INHERIT") defaultSecurityLevel else SecurityLevel.fromId(raw)
    }
    val startPreset = remember(startLevel) { SiteSecurityConfig.forLevel(startLevel) }

    var name by remember { mutableStateOf(existingApp?.name ?: initialTitle.ifBlank { "" }) }
    var url by remember { mutableStateOf(existingApp?.url ?: initialUrl.ifBlank { "https://" }) }
    var emoji by remember { mutableStateOf(existingApp?.iconEmoji ?: "") }
    var colorHex by remember { mutableStateOf(existingApp?.iconColorHex ?: ShortcutIconRenderer.paletteHexOptions.first()) }
    var iconPath by remember { mutableStateOf(existingApp?.iconPath) }

    var selectedLevel by remember { mutableStateOf(startLevel) }
    var themeOverride by remember { mutableStateOf(existingApp?.themeModeOverride ?: "INHERIT") }
    var immersive by remember { mutableStateOf(existingApp?.immersiveFullscreen ?: false) }

    var adBlock by remember { mutableStateOf(existingApp?.adBlock ?: startPreset.adBlock) }
    var desktopDefault by remember { mutableStateOf(existingApp?.desktopModeDefault ?: false) }
    var originLock by remember { mutableStateOf(existingApp?.originLockEnabled ?: startPreset.originLock) }
    var allowCam by remember { mutableStateOf(existingApp?.allowCamera ?: startPreset.allowCamera) }
    var allowMic by remember { mutableStateOf(existingApp?.allowMicrophone ?: startPreset.allowMicrophone) }
    var allowLoc by remember { mutableStateOf(existingApp?.allowLocation ?: startPreset.allowLocation) }
    var allowFiles by remember { mutableStateOf(existingApp?.allowFileUploads ?: startPreset.allowFileUploads) }
    var blockScreenshots by remember { mutableStateOf(existingApp?.blockScreenshots ?: startPreset.blockScreenshots) }
    var biometricLock by remember { mutableStateOf(existingApp?.biometricLockEnabled ?: false) }
    var autoWipeOnClose by remember { mutableStateOf(existingApp?.autoWipeOnClose ?: false) }
    var dnsOverride by remember { mutableStateOf(existingApp?.dnsOverride ?: NetworkPrivacyManager.POLICY_INHERIT) }
    var vpnPolicy by remember { mutableStateOf(existingApp?.vpnPolicy ?: NetworkPrivacyManager.POLICY_INHERIT) }

    var copyCookiesOnce by remember { mutableStateOf(false) }
    var pinToHome by remember { mutableStateOf(existingApp == null) }
    var showCustomRules by remember { mutableStateOf(false) }

    var isCheckingManifest by remember { mutableStateOf(existingApp == null && initialUrl.startsWith("http")) }
    var pwaFound by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (existingApp == null && initialUrl.startsWith("http")) {
            val meta = onFetchMetadata(initialUrl, initialTitle)
            if (name.isBlank() || meta.isPwaManifestFound) name = meta.name
            if (meta.isPwaManifestFound) url = meta.startUrl
            meta.themeColorHex?.let { colorHex = it }
            meta.iconPath?.let { iconPath = it }
            pwaFound = meta.isPwaManifestFound
            isCheckingManifest = false
        }
    }

    fun applyPreset(level: SecurityLevel) {
        selectedLevel = level
        val preset = SiteSecurityConfig.forLevel(level)
        adBlock = preset.adBlock
        originLock = preset.originLock
        allowFiles = preset.allowFileUploads
        allowCam = preset.allowCamera
        allowMic = preset.allowMicrophone
        allowLoc = preset.allowLocation
        blockScreenshots = preset.blockScreenshots
    }

    val previewBitmap = remember(name, emoji, colorHex, iconPath) {
        ShortcutIconRenderer.renderAppIconBitmap(
            label = name.ifBlank { "W" },
            emoji = emoji,
            bgColorHex = colorHex,
            cachedIconPath = iconPath,
            sizePx = 128
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "App icon preview",
                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = if (existingApp == null) "Isolate web app" else "App settings",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (isCheckingManifest) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.5.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Checking manifest", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else if (pwaFound) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Verified, contentDescription = null, tint = ShieldGreen, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PWA detected", style = MaterialTheme.typography.labelSmall, color = ShieldGreen)
                        }
                    } else {
                        Text("Dedicated PID & storage", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("install_app_name_input")
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL") },
                    singleLine = true,
                    enabled = existingApp == null,
                    modifier = Modifier.fillMaxWidth().testTag("install_app_url_input")
                )

                // Color tint swatches
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShortcutIconRenderer.paletteHexOptions.forEach { hex ->
                        val selected = colorHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(ShortcutIconRenderer.parseColorSafe(hex)))
                                .clickable {
                                    colorHex = hex
                                    if (existingApp == null && emoji.isNotBlank()) iconPath = null
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                // Security Profile Preset Selector (minimal by default!)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Security level", style = MaterialTheme.typography.labelMedium)
                    DialogSegmentedRow(
                        options = SecurityLevel.entries.map { it.label },
                        selectedIndex = SecurityLevel.entries.indexOf(selectedLevel),
                        onSelect = { applyPreset(SecurityLevel.entries[it]) }
                    )
                    Text(
                        text = selectedLevel.summary,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Per-App Theme Selector
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Theme", style = MaterialTheme.typography.labelMedium)
                    val themeOptions = listOf(
                        "INHERIT" to "Main",
                        ThemeMode.AMOLED_DARK.name to "AMOLED",
                        ThemeMode.DARK.name to "Dark",
                        ThemeMode.LIGHT.name to "Paper",
                        ThemeMode.SYSTEM.name to "Sys"
                    )
                    DialogSegmentedRow(
                        options = themeOptions.map { it.second },
                        selectedIndex = themeOptions.indexOfFirst { it.first == themeOverride }.coerceAtLeast(0),
                        onSelect = { themeOverride = themeOptions[it].first }
                    )
                }

                DialogSwitchRow("Immersive full-screen", immersive) { immersive = it }
                DialogSwitchRow("Require biometric / PIN lock", biometricLock) { biometricLock = it }
                DialogSwitchRow("Auto-wipe cookies on close", autoWipeOnClose) { autoWipeOnClose = it }

                // Expandable custom permissions (keeps dialog minimal by default)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showCustomRules = !showCustomRules }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Customize permissions",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (showCustomRules) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                AnimatedVisibility(visible = showCustomRules) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = emoji,
                            onValueChange = { emoji = it.take(2) },
                            label = { Text("Optional emoji icon") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        DialogSwitchRow("Ad & tracker blocker", adBlock) { adBlock = it }
                        DialogSwitchRow("Strict origin lock", originLock) { originLock = it }
                        DialogSwitchRow("Desktop mode default", desktopDefault) { desktopDefault = it }
                        DialogSwitchRow("Files & downloads", allowFiles) { allowFiles = it }
                        DialogSwitchRow("Camera", allowCam) { allowCam = it }
                        DialogSwitchRow("Microphone", allowMic) { allowMic = it }
                        DialogSwitchRow("Location", allowLoc) { allowLoc = it }
                        DialogSwitchRow("Block screenshots (FLAG_SECURE)", blockScreenshots) { blockScreenshots = it }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Encrypted DNS (DoH)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val dnsOptions = listOf(
                            NetworkPrivacyManager.POLICY_INHERIT to "Main",
                            NetworkPrivacyManager.DNS_DISABLED to "Disable",
                            "cloudflare" to "1.1.1.1",
                            "quad9" to "Quad9",
                            "adguard" to "AdGuard"
                        )
                        DialogSegmentedRow(
                            options = dnsOptions.map { it.second },
                            selectedIndex = dnsOptions.indexOfFirst { it.first == dnsOverride }.coerceAtLeast(0),
                            onSelect = { dnsOverride = dnsOptions[it].first }
                        )
                        Text("VPN policy", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val vpnOptions = listOf(
                            NetworkPrivacyManager.POLICY_INHERIT to "Main",
                            NetworkPrivacyManager.VPN_ENABLED to "Allow",
                            NetworkPrivacyManager.VPN_DISABLED to "Disable"
                        )
                        DialogSegmentedRow(
                            options = vpnOptions.map { it.second },
                            selectedIndex = vpnOptions.indexOfFirst { it.first == vpnPolicy }.coerceAtLeast(0),
                            onSelect = { vpnPolicy = vpnOptions[it].first }
                        )
                    }
                }

                if (existingApp == null) {
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    if (initialUrl.startsWith("http")) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().clickable { copyCookiesOnce = !copyCookiesOnce }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = copyCookiesOnce, onCheckedChange = { copyCookiesOnce = it })
                                Column {
                                    Text("Copy this site's login once", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text(
                                        "One-time handoff for this domain only. Stays isolated after.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { pinToHome = !pinToHome }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = pinToHome, onCheckedChange = { pinToHome = it })
                        Text("Pin shortcut to home screen", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && url.isNotBlank()) {
                        onConfirm(
                            InstallSandboxRequest(
                                name = name.trim(),
                                url = url.trim(),
                                emoji = emoji.trim(),
                                colorHex = colorHex,
                                iconPath = iconPath,
                                securityLevel = selectedLevel.id,
                                themeModeOverride = themeOverride,
                                immersiveFullscreen = immersive,
                                adBlock = adBlock,
                                desktopDefault = desktopDefault,
                                originLock = originLock,
                                allowCam = allowCam,
                                allowMic = allowMic,
                                allowLoc = allowLoc,
                                allowFiles = allowFiles,
                                blockScreenshots = blockScreenshots,
                                biometricLockEnabled = biometricLock,
                                autoWipeOnClose = autoWipeOnClose,
                                dnsOverride = dnsOverride,
                                vpnPolicy = vpnPolicy,
                                copyCurrentCookiesOnce = copyCookiesOnce,
                                pinToHome = pinToHome
                            )
                        )
                    }
                },
                enabled = name.isNotBlank() && url.isNotBlank(),
                modifier = Modifier.testTag("install_sandbox_confirm_button")
            ) {
                Text(if (existingApp == null) "Install" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun DialogSegmentedRow(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Surface(
                onClick = { onSelect(idx) },
                shape = RoundedCornerShape(8.dp),
                color = if (selected) MaterialTheme.colorScheme.background else Color.Transparent,
                modifier = Modifier.weight(1f).height(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 2.dp)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun DialogSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
