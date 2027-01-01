package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.DesktopMac
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Https
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ShieldGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuBottomSheet(
    currentTitle: String,
    isStartPage: Boolean,
    canGoForward: Boolean,
    isBookmarked: Boolean,
    isDesktopMode: Boolean,
    httpsOnlyMode: Boolean,
    vpnActive: Boolean,
    adBlockActive: Boolean,
    blockedCount: Int,
    sandboxAppCount: Int,
    onDismiss: () -> Unit,
    onForward: () -> Unit,
    onHome: () -> Unit,
    onReload: () -> Unit,
    onToggleBookmark: () -> Unit,
    onNewTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onOpenSandboxedApps: () -> Unit,
    onOpenBookmarksHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onInstallSandboxApp: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onToggleHttpsOnly: () -> Unit,
    onToggleAdBlock: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row with quick browser actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "WebLite",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                HeaderIconButton(Icons.Default.Home, "Start Page") {
                    onDismiss(); onHome()
                }
                if (!isStartPage) {
                    HeaderIconButton(
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        description = "Forward",
                        enabled = canGoForward
                    ) {
                        onDismiss(); onForward()
                    }
                    HeaderIconButton(
                        icon = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        description = if (isBookmarked) "Remove Bookmark" else "Add Bookmark",
                        tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        tag = "menu_bookmark_button"
                    ) {
                        onDismiss(); onToggleBookmark()
                    }
                    HeaderIconButton(
                        icon = Icons.Default.Refresh,
                        description = "Reload Page",
                        tag = "menu_reload_button"
                    ) {
                        onDismiss(); onReload()
                    }
                }
            }

            // Quick Actions Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MenuQuickAction(Icons.Default.Add, "New Tab", "menu_new_tab") {
                    onDismiss(); onNewTab()
                }
                MenuQuickAction(Icons.Default.VisibilityOff, "Private", "menu_incognito_tab") {
                    onDismiss(); onNewIncognitoTab()
                }
                MenuQuickAction(Icons.Default.Bookmark, "Saved", "menu_saved") {
                    onDismiss(); onOpenBookmarksHistory()
                }
                MenuQuickAction(Icons.Default.Settings, "Themes", "menu_settings") {
                    onDismiss(); onOpenSettings()
                }
            }

            // Primary Install Sandboxed App CTA Card
            Surface(
                onClick = { onDismiss(); onInstallSandboxApp() },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("menu_install_sandbox_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.InstallMobile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isStartPage) "Install a Web App" else "Isolate as Sandboxed App",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (isStartPage) {
                                "Run any website full-screen in its own isolated PID"
                            } else {
                                "Isolate ${currentTitle.take(24).ifBlank { "this site" }} with separate memory & storage"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            MenuItemRow(
                icon = Icons.Default.Apps,
                title = "Apps Manager",
                subtitle = if (sandboxAppCount == 0) "Organize, pin & isolate web apps" else "Manage $sandboxAppCount isolated web apps",
                tag = "menu_open_drawer",
                onClick = { onDismiss(); onOpenSandboxedApps() }
            )

            MenuItemRow(
                icon = Icons.Default.Shield,
                iconTint = if (vpnActive) ShieldGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                title = if (vpnActive) "VPN Connected" else "VPN, DNS & Themes",
                subtitle = if (vpnActive) "OS VPN transport active" else "Sorta Sage palette, DoH & VPN handoff",
                tag = "menu_vpn_row",
                onClick = { onDismiss(); onOpenSettings() }
            )

            MenuItemRow(
                icon = Icons.Default.Https,
                title = "HTTPS-Only Mode",
                subtitle = if (httpsOnlyMode) "Auto-upgrade insecure links to HTTPS" else "Allow plain HTTP connections",
                trailingToggle = httpsOnlyMode,
                tag = "menu_https_toggle",
                onToggle = onToggleHttpsOnly,
                onClick = onToggleHttpsOnly
            )

            MenuItemRow(
                icon = Icons.Default.Block,
                title = "Ad & Tracker Blocker",
                subtitle = if (adBlockActive) "Active · $blockedCount blocked this session" else "Paused",
                trailingToggle = adBlockActive,
                tag = "menu_adblock_toggle",
                onToggle = onToggleAdBlock,
                onClick = onToggleAdBlock
            )

            MenuItemRow(
                icon = Icons.Default.DesktopMac,
                title = "Desktop Site Mode",
                subtitle = if (isDesktopMode) "Desktop layout enabled" else "Mobile layout",
                trailingToggle = isDesktopMode,
                tag = "menu_desktop_toggle",
                onToggle = onToggleDesktopMode,
                onClick = onToggleDesktopMode
            )
        }
    }
}

@Composable
private fun HeaderIconButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean = true,
    tint: Color? = null,
    tag: String = "",
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier
    ) {
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = (tint ?: MaterialTheme.colorScheme.onSurface).copy(alpha = if (enabled) 1f else 0.35f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun MenuQuickAction(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(tag)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MenuItemRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color? = null,
    trailingToggle: Boolean? = null,
    tag: String = "",
    onToggle: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .let { if (tag.isNotEmpty()) it.testTag(tag) else it },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = iconTint ?: MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailingToggle != null && onToggle != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = trailingToggle,
                onCheckedChange = { onToggle() }
            )
        }
    }
}
