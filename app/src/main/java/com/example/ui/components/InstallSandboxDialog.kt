package com.example.ui.components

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
import com.example.core.PwaMetadata
import com.example.core.ShortcutIconRenderer
import com.example.data.SandboxedAppEntity
import com.example.ui.theme.ShieldGreen

@Composable
fun InstallSandboxDialog(
    initialUrl: String,
    initialTitle: String,
    existingApp: SandboxedAppEntity? = null,
    onFetchMetadata: suspend (String, String) -> PwaMetadata,
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        url: String,
        emoji: String,
        colorHex: String,
        iconPath: String?,
        adBlock: Boolean,
        desktopDefault: Boolean,
        originLock: Boolean,
        allowCam: Boolean,
        allowMic: Boolean,
        allowLoc: Boolean,
        pinToHome: Boolean
    ) -> Unit
) {
    var name by remember { mutableStateOf(existingApp?.name ?: initialTitle.ifBlank { "" }) }
    var url by remember { mutableStateOf(existingApp?.url ?: initialUrl.ifBlank { "https://" }) }
    var emoji by remember { mutableStateOf(existingApp?.iconEmoji ?: "") }
    var colorHex by remember { mutableStateOf(existingApp?.iconColorHex ?: ShortcutIconRenderer.paletteHexOptions.first()) }
    var iconPath by remember { mutableStateOf(existingApp?.iconPath) }
    var adBlock by remember { mutableStateOf(existingApp?.adBlock ?: true) }
    var desktopDefault by remember { mutableStateOf(existingApp?.desktopModeDefault ?: false) }
    var originLock by remember { mutableStateOf(existingApp?.originLockEnabled ?: true) }
    var allowCam by remember { mutableStateOf(existingApp?.allowCamera ?: false) }
    var allowMic by remember { mutableStateOf(existingApp?.allowMicrophone ?: false) }
    var allowLoc by remember { mutableStateOf(existingApp?.allowLocation ?: false) }
    var pinToHome by remember { mutableStateOf(existingApp == null) }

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
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = if (existingApp == null) "Install Sandboxed App" else "Edit Sandbox Rules",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (isCheckingManifest) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                strokeWidth = 1.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Checking PWA manifest...",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (pwaFound) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = null,
                                tint = ShieldGreen,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "PWA manifest detected",
                                style = MaterialTheme.typography.labelSmall,
                                color = ShieldGreen
                            )
                        }
                    } else {
                        Text(
                            text = "Isolated container · Own PID & storage",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("App Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("install_app_name_input")
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Start URL") },
                    singleLine = true,
                    enabled = existingApp == null,
                    modifier = Modifier.fillMaxWidth().testTag("install_app_url_input")
                )
                OutlinedTextField(
                    value = emoji,
                    onValueChange = { emoji = it.take(2) },
                    label = { Text("Optional Emoji (blank = site icon/letter)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Color tint selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShortcutIconRenderer.paletteHexOptions.forEach { hex ->
                        val selected = colorHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(ShortcutIconRenderer.parseColorSafe(hex)))
                                .clickable {
                                    colorHex = hex
                                    if (existingApp == null && emoji.isNotBlank()) iconPath = null
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected color",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                DialogSwitchRow("Ad & Tracker Blocker", adBlock) { adBlock = it }
                DialogSwitchRow("Strict Origin Lock", originLock) { originLock = it }
                DialogSwitchRow("Desktop Mode Default", desktopDefault) { desktopDefault = it }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "HARDWARE ACCESS (OFF BY DEFAULT)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                DialogSwitchRow("Allow Camera", allowCam) { allowCam = it }
                DialogSwitchRow("Allow Microphone", allowMic) { allowMic = it }
                DialogSwitchRow("Allow Location", allowLoc) { allowLoc = it }

                if (existingApp == null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { pinToHome = !pinToHome }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = pinToHome, onCheckedChange = { pinToHome = it })
                            Column {
                                Text("Pin shortcut to Home Screen", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text(
                                    "Also added to long-press menu & App Drawer",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && url.isNotBlank()) {
                        onConfirm(
                            name.trim(),
                            url.trim(),
                            emoji.trim(),
                            colorHex,
                            iconPath,
                            adBlock,
                            desktopDefault,
                            originLock,
                            allowCam,
                            allowMic,
                            allowLoc,
                            pinToHome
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
