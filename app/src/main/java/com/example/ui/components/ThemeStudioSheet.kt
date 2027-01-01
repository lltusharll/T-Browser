package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CuratedPalette
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PrimarySwatchHexes
import com.example.ui.theme.SecondarySwatchHexes
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.ThemeConfig
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemeSurfaceStyle
import com.example.ui.theme.normalizeHex
import com.example.ui.theme.parseHexColor

/**
 * Shatranj-inspired Theme Studio modal sheet.
 * Gives full control over Light/Dark/System mode, Solid/Glass surface finish,
 * 5 curated dual-tone palettes (defaulting to Saga Sage #4F7A65 / #9A8460),
 * independent Primary & Secondary hex pickers, background canvas tinting,
 * and optional true-black AMOLED dark surfaces.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeStudioSheet(
    themeConfig: ThemeConfig,
    onSelectMode: (ThemeMode) -> Unit,
    onSelectSurfaceStyle: (ThemeSurfaceStyle) -> Unit,
    onSelectPalette: (CuratedPalette) -> Unit,
    onSelectPrimaryHex: (String) -> Unit,
    onSelectSecondaryHex: (String) -> Unit,
    onToggleTintBackground: (Boolean) -> Unit,
    onToggleAmoledBlack: (Boolean) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetColor = if (themeConfig.surfaceStyle == ThemeSurfaceStyle.GLASS) {
        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetColor,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header row: Palette icon + Theme Studio + Reset + Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Palette,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Theme Studio",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onReset,
                    modifier = Modifier.testTag("theme_studio_reset")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("theme_studio_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Theme Studio",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Light | Dark | System segmented pill
            val activeMode = if (themeConfig.themeMode == ThemeMode.AMOLED_DARK) ThemeMode.DARK else themeConfig.themeMode
            StudioSegmentedBar(
                items = listOf(
                    SegmentItem("Light", Icons.Default.LightMode, "theme_mode_light") { onSelectMode(ThemeMode.LIGHT) },
                    SegmentItem("Dark", Icons.Default.DarkMode, "theme_mode_dark") { onSelectMode(ThemeMode.DARK) },
                    SegmentItem("System", Icons.Default.DesktopWindows, "theme_mode_system") { onSelectMode(ThemeMode.SYSTEM) }
                ),
                selectedIndex = when (activeMode) {
                    ThemeMode.LIGHT -> 0
                    ThemeMode.DARK -> 1
                    else -> 2
                }
            )

            // Solid | Glass surface style segmented pill
            StudioSegmentedBar(
                items = listOf(
                    SegmentItem("Solid", null, "surface_style_solid") { onSelectSurfaceStyle(ThemeSurfaceStyle.SOLID) },
                    SegmentItem("Glass", Icons.Default.Layers, "surface_style_glass") { onSelectSurfaceStyle(ThemeSurfaceStyle.GLASS) }
                ),
                selectedIndex = if (themeConfig.surfaceStyle == ThemeSurfaceStyle.SOLID) 0 else 1
            )

            // Curated palettes list
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Curated palettes",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, start = 2.dp)
                )

                val matched = themeConfig.matchedPalette
                CuratedPalette.entries.forEach { palette ->
                    val isSelected = matched == palette
                    val pColor = parseHexColor(palette.primaryHex)
                    val sColor = parseHexColor(palette.secondaryHex)
                    Surface(
                        onClick = { onSelectPalette(palette) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.68f)
                        else Color.Transparent,
                        border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                        else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("curated_palette_${palette.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Overlapping dual swatch circles
                            Box(modifier = Modifier.width(42.dp).height(26.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .align(Alignment.CenterStart)
                                        .clip(CircleShape)
                                        .background(pColor)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .offset(x = 16.dp)
                                        .align(Alignment.CenterStart)
                                        .clip(CircleShape)
                                        .background(sColor)
                                        .border(1.5.dp, MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = palette.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = palette.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.75.dp, color = MaterialTheme.colorScheme.outlineVariant)

            // Primary color & Secondary color side-by-side pickers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                HexColorColumn(
                    label = "Primary color",
                    selectedHex = normalizeHex(themeConfig.primaryHex),
                    swatches = PrimarySwatchHexes,
                    tagPrefix = "primary_swatch_",
                    onSelectHex = onSelectPrimaryHex,
                    modifier = Modifier.weight(1f)
                )
                HexColorColumn(
                    label = "Secondary color",
                    selectedHex = normalizeHex(themeConfig.secondaryHex),
                    swatches = SecondarySwatchHexes,
                    tagPrefix = "secondary_swatch_",
                    onSelectHex = onSelectSecondaryHex,
                    modifier = Modifier.weight(1f)
                )
            }

            // Tint app background toggle card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onToggleTintBackground(!themeConfig.tintBackground) }
                    .testTag("theme_tint_background_toggle")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tint app background",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Blend primary & secondary into the canvas",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = themeConfig.tintBackground,
                        onCheckedChange = onToggleTintBackground,
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }

            // Optional True black (AMOLED) toggle for OLED users
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onToggleAmoledBlack(!themeConfig.amoledBlack) }
                    .testTag("theme_amoled_toggle")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "True black in dark mode",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Use pure #000000 canvas on OLED screens",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = themeConfig.amoledBlack,
                        onCheckedChange = onToggleAmoledBlack,
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }
        }
    }
}

private data class SegmentItem(
    val label: String,
    val icon: ImageVector?,
    val tag: String,
    val onClick: () -> Unit
)

@Composable
private fun StudioSegmentedBar(
    items: List<SegmentItem>,
    selectedIndex: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEachIndexed { idx, item ->
            val selected = idx == selectedIndex
            Surface(
                onClick = item.onClick,
                shape = RoundedCornerShape(12.dp),
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag(item.tag)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    if (item.icon != null) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun HexColorColumn(
    label: String,
    selectedHex: String,
    swatches: List<String>,
    tagPrefix: String,
    onSelectHex: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(parseHexColor(selectedHex))
                    .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))
            )
            Text(
                text = selectedHex,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            swatches.chunked(3).forEach { rowHexes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowHexes.forEach { hex ->
                        val isSelected = selectedHex.equals(hex, ignoreCase = true)
                        val color = parseHexColor(hex)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { onSelectHex(hex) }
                                .testTag("$tagPrefix${hex.removePrefix("#").lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(30.dp)
                                    .then(
                                        if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        else Modifier
                                    )
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (isSelected) 22.dp else 26.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
