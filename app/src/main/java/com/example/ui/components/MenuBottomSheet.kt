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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddModerator
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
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
import com.example.ui.theme.JetBrainsMonoFontFamily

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
    onLaunchSecret: () -> Unit,
    onOpenSandboxedApps: () -> Unit,
    onOpenBookmarksHistory: () -> Unit,
    onOpenThemeStudio: () -> Unit,
    onOpenSettings: () -> Unit,
    onInstallSandboxApp: () -> Unit,
    onFindInPage: () -> Unit,
    onOpenReaderMode: () -> Unit,
    onSaveAsPdf: () -> Unit,
    onSharePage: () -> Unit,
    onOpenDocumentViewer: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onToggleHttpsOnly: () -> Unit,
    onToggleAdBlock: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Compact top navigation bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isStartPage) "weblite" else currentTitle.ifBlank { "page" },
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                SheetIconAction(Icons.Default.Home, "Start") { onDismiss(); onHome() }
                SheetIconAction(
                    icon = Icons.Default.Palette,
                    description = "Theme Studio",
                    tint = MaterialTheme.colorScheme.primary,
                    tag = "menu_theme_studio_button"
                ) { onDismiss(); onOpenThemeStudio() }
                if (!isStartPage) {
                    SheetIconAction(
                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                        description = "Forward",
                        enabled = canGoForward
                    ) { onDismiss(); onForward() }
                    SheetIconAction(
                        icon = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        description = if (isBookmarked) "Remove bookmark" else "Save bookmark",
                        tint = if (isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        tag = "menu_bookmark_button"
                    ) { onDismiss(); onToggleBookmark() }
                    SheetIconAction(
                        icon = Icons.Default.Refresh,
                        description = "Reload",
                        tag = "menu_reload_button"
                    ) { onDismiss(); onReload() }
                }
            }

            // 2x2 architectural action pad
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionTile(Icons.Default.Add, "New tab", "tab", "menu_new_tab", Modifier.weight(1f)) {
                        onDismiss(); onNewTab()
                    }
                    ActionTile(Icons.Default.VisibilityOff, "Private tab", "no history", "menu_incognito_tab", Modifier.weight(1f)) {
                        onDismiss(); onNewIncognitoTab()
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionTile(
                        Icons.Default.Lock,
                        "Secret window",
                        "zero trace pid",
                        "menu_secret_window",
                        Modifier.weight(1f),
                        accent = MaterialTheme.colorScheme.tertiary
                    ) { onDismiss(); onLaunchSecret() }
                    ActionTile(
                        Icons.Default.GridView,
                        "Apps manager",
                        if (sandboxAppCount == 0) "isolate sites" else "$sandboxAppCount isolated",
                        "menu_open_drawer",
                        Modifier.weight(1f)
                    ) { onDismiss(); onOpenSandboxedApps() }
                }
            }

            // Highlighted isolate action row
            Surface(
                onClick = { onDismiss(); onInstallSandboxApp() },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("menu_install_sandbox_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.AddModerator,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = if (isStartPage) "Isolate a web app" else "Isolate this site in its own PID",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Page tools strip (Find, Reader, PDF, Share) when viewing a web page
            if (!isStartPage) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactToolButton(Icons.Default.FindInPage, "Find", "menu_find_button", Modifier.weight(1f)) {
                        onDismiss(); onFindInPage()
                    }
                    CompactToolButton(Icons.AutoMirrored.Filled.Article, "Reader", "menu_reader_button", Modifier.weight(1f)) {
                        onDismiss(); onOpenReaderMode()
                    }
                    CompactToolButton(Icons.Default.PictureAsPdf, "PDF", "menu_pdf_button", Modifier.weight(1f)) {
                        onDismiss(); onSaveAsPdf()
                    }
                    CompactToolButton(Icons.Default.Share, "Share", "menu_share_button", Modifier.weight(1f)) {
                        onDismiss(); onSharePage()
                    }
                }
            }

            // Flat hairline quick toggles
            Column {
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                SheetToggleRow("HTTPS-only", if (httpsOnlyMode) "strict" else "off", httpsOnlyMode, "menu_https_toggle", onToggleHttpsOnly)
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                SheetToggleRow("Ad & tracker filter", if (adBlockActive) "$blockedCount blocked" else "paused", adBlockActive, "menu_adblock_toggle", onToggleAdBlock)
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                SheetToggleRow("Desktop layout", if (isDesktopMode) "on" else "mobile", isDesktopMode, "menu_desktop_toggle", onToggleDesktopMode)
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SheetFooterLink(Icons.Default.FolderOpen, "Files & docs", "menu_files", Modifier.weight(1f)) {
                        onDismiss(); onOpenDocumentViewer()
                    }
                    SheetFooterLink(Icons.Default.Bookmark, "Saved", "menu_saved", Modifier.weight(1f)) {
                        onDismiss(); onOpenBookmarksHistory()
                    }
                    SheetFooterLink(
                        Icons.Default.Settings,
                        if (vpnActive) "VPN on" else "Settings",
                        "menu_settings",
                        Modifier.weight(1f)
                    ) { onDismiss(); onOpenSettings() }
                }
            }
        }
    }
}

@Composable
private fun SheetIconAction(
    icon: ImageVector,
    description: String,
    enabled: Boolean = true,
    tint: Color? = null,
    tag: String = "",
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .let { if (tag.isNotEmpty()) it.testTag(tag) else it },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = (tint ?: MaterialTheme.colorScheme.onSurface).copy(alpha = if (enabled) 1f else 0.3f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ActionTile(
    icon: ImageVector,
    title: String,
    meta: String,
    tag: String,
    modifier: Modifier = Modifier,
    accent: Color? = null,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier.testTag(tag)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent ?: MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = title, style = MaterialTheme.typography.labelLarge)
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SheetToggleRow(
    title: String,
    meta: String,
    checked: Boolean,
    tag: String,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            text = meta,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 10.dp)
        )
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}

@Composable
private fun SheetFooterLink(
    icon: ImageVector,
    label: String,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CompactToolButton(
    icon: ImageVector,
    label: String,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier.height(56.dp).testTag(tag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.height(3.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
    }
}
