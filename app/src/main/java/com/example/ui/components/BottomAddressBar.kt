package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddModerator
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.core.SecurityGuard
import com.example.core.UrlFormatter
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalThemeSurfaceStyle
import com.example.ui.theme.ShieldGreen
import com.example.ui.theme.ThemeSurfaceStyle
import kotlin.math.roundToInt

/**
 * Signature floating Command Dock.
 *
 * Distinct from standard 5-icon browser bars:
 * - Supports horizontal swipe on the dock to flip between tabs with haptic feedback
 * - Expands inline quick-actions (Open / Secret / Isolate) directly above the IME while typing
 * - Uses one persistent BasicTextField so tapping never flashes or drops focus
 */
@Composable
fun BottomAddressBar(
    tabId: String,
    url: String,
    canGoBack: Boolean,
    isIncognito: Boolean,
    vpnActive: Boolean,
    tabCount: Int,
    sandboxAppCount: Int,
    progress: Int,
    searchPlaceholder: String,
    pageTintColor: Color? = null,
    onUrlSubmit: (String) -> Unit,
    onOpenSecretQuery: (String) -> Unit,
    onIsolateQuery: (String) -> Unit,
    onSwipeTab: (delta: Int) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenAppsManager: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenMenu: () -> Unit,
    onHideDock: () -> Unit = {}
) {
    val isStartPage = SecurityGuard.isStartPage(url)
    val initialText = if (isStartPage) "" else url
    var fieldValue by remember(tabId) { mutableStateOf(TextFieldValue(initialText)) }
    var isFocused by remember(tabId) { mutableStateOf(false) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    val animatedDrag by animateFloatAsState(
        targetValue = dragOffset,
        animationSpec = spring(stiffness = 500f),
        label = "dock_swipe_offset"
    )

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(url, isFocused) {
        if (!isFocused) {
            val fresh = if (SecurityGuard.isStartPage(url)) "" else url
            fieldValue = TextFieldValue(fresh, selection = TextRange(fresh.length))
        }
    }

    fun activateEdit() {
        val raw = if (SecurityGuard.isStartPage(url)) "" else url
        fieldValue = TextFieldValue(raw, selection = TextRange(0, raw.length))
        isFocused = true
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    fun dismissEdit() {
        isFocused = false
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    fun submit() {
        val query = fieldValue.text.trim()
        dismissEdit()
        if (query.isNotEmpty()) {
            onUrlSubmit(query)
        }
    }

    val isGlass = LocalThemeSurfaceStyle.current == ThemeSurfaceStyle.GLASS
    val baseDockBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val targetDockBg = if (pageTintColor != null && !isFocused) {
        val alpha = if (isGlass) 0.72f else 0.84f
        lerp(pageTintColor, baseDockBg, 0.34f).copy(alpha = alpha)
    } else {
        baseDockBg.copy(alpha = if (isGlass) 0.78f else 0.94f)
    }
    val targetInk = if (pageTintColor != null && !isFocused) {
        if (targetDockBg.luminance() < 0.44f) Color(0xFFF3F6F4) else Color(0xFF151B18)
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val animatedDockBg by animateColorAsState(targetDockBg, animationSpec = tween(260), label = "dock_bg")
    val animatedDockInk by animateColorAsState(targetInk, animationSpec = tween(260), label = "dock_ink")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Smart inline command strip revealed while typing
        AnimatedVisibility(
            visible = isFocused,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
        ) {
            val currentInput = fieldValue.text.trim()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CommandActionChip(
                    icon = Icons.AutoMirrored.Filled.ArrowForward,
                    label = if (currentInput.isEmpty()) "Go" else "Open",
                    emphasized = true,
                    enabled = currentInput.isNotEmpty(),
                    modifier = Modifier.weight(1f).testTag("omnibox_open_action"),
                    onClick = { submit() }
                )
                CommandActionChip(
                    icon = Icons.Default.VisibilityOff,
                    label = "Secret",
                    enabled = true,
                    modifier = Modifier.weight(1f).testTag("omnibox_secret_action"),
                    onClick = {
                        val target = currentInput
                        dismissEdit()
                        onOpenSecretQuery(target)
                    }
                )
                CommandActionChip(
                    icon = Icons.Default.AddModerator,
                    label = "Isolate",
                    enabled = currentInput.isNotEmpty(),
                    modifier = Modifier.weight(1f).testTag("omnibox_isolate_action"),
                    onClick = {
                        val target = currentInput
                        dismissEdit()
                        onIsolateQuery(target)
                    }
                )
            }
        }

        // Dynamic translucent floating capsule dock with swipe-to-switch-tab gesture
        Surface(
            shape = CircleShape,
            color = animatedDockBg,
            shadowElevation = if (isFocused) 4.dp else 3.dp,
            border = BorderStroke(
                width = if (isFocused) 1.5.dp else 0.85.dp,
                color = if (isFocused) MaterialTheme.colorScheme.primary
                else animatedDockInk.copy(alpha = 0.16f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(animatedDrag.roundToInt(), 0) }
                .pointerInput(tabCount, isFocused) {
                    if (isFocused || tabCount <= 1) return@pointerInput
                    var accumulated = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { accumulated = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            accumulated += dragAmount
                            dragOffset = (accumulated * 0.25f).coerceIn(-36f, 36f)
                        },
                        onDragEnd = {
                            if (accumulated < -120f) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSwipeTab(1)
                            } else if (accumulated > 120f) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSwipeTab(-1)
                            }
                            dragOffset = 0f
                        },
                        onDragCancel = { dragOffset = 0f }
                    )
                }
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left anchor: Back when deep in history, subtle mode indicator dot + Home otherwise
                    IconButton(
                        onClick = { if (canGoBack && !isStartPage) onBack() else onHome() },
                        modifier = Modifier.testTag(if (canGoBack && !isStartPage) "bottom_back_button" else "bottom_home_button")
                    ) {
                        if (canGoBack && !isStartPage) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                modifier = Modifier.size(20.dp),
                                tint = animatedDockInk
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Home,
                                    contentDescription = "Start",
                                    modifier = Modifier.size(19.dp),
                                    tint = if (isStartPage) MaterialTheme.colorScheme.primary else animatedDockInk.copy(alpha = 0.82f)
                                )
                                if (vpnActive || isIncognito) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 3.dp, y = (-2).dp)
                                            .size(6.dp)
                                            .background(
                                                if (isIncognito) MaterialTheme.colorScheme.tertiary else ShieldGreen,
                                                CircleShape
                                            )
                                    )
                                }
                            }
                        }
                    }

                    // Center live command line — single persistent BasicTextField
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clickable(enabled = !isFocused) { activateEdit() }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = fieldValue,
                            onValueChange = { fieldValue = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = if (isFocused) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0f),
                                fontFamily = JetBrainsMonoFontFamily
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { submit() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onFocusChanged { state ->
                                    val becameFocused = state.isFocused && !isFocused
                                    isFocused = state.isFocused
                                    if (becameFocused) {
                                        val raw = if (SecurityGuard.isStartPage(url)) "" else url
                                        fieldValue = TextFieldValue(raw, selection = TextRange(0, raw.length))
                                    }
                                }
                                .testTag("url_input_field"),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (isFocused && fieldValue.text.isEmpty()) {
                                        Text(
                                            text = searchPlaceholder,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    inner()
                                }
                            }
                        )

                        if (!isFocused) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("url_display_field")
                            ) {
                                Text(
                                    text = if (isStartPage) {
                                        if (isIncognito) "private · search or url" else "search or url"
                                    } else {
                                        UrlFormatter.displayHost(url)
                                    },
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isStartPage) FontWeight.Normal else FontWeight.Medium,
                                        fontFamily = if (isStartPage) MaterialTheme.typography.bodyMedium.fontFamily
                                        else JetBrainsMonoFontFamily
                                    ),
                                    color = if (isStartPage) animatedDockInk.copy(alpha = 0.7f)
                                    else animatedDockInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                        }
                    }

                    if (isFocused) {
                        IconButton(
                            onClick = {
                                if (fieldValue.text.isNotEmpty()) {
                                    fieldValue = TextFieldValue("")
                                } else {
                                    dismissEdit()
                                }
                            },
                            modifier = Modifier.testTag("url_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = if (fieldValue.text.isNotEmpty()) "Clear" else "Close",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        // Crisp monospace tab counter chip (keeps 48dp hit target)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(onClick = onOpenTabs)
                                .testTag("open_tabs_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(
                                    1.dp,
                                    if (isIncognito) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)
                                    else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                Text(
                                    text = tabCount.coerceAtMost(99).toString().padStart(1, '0'),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (isIncognito) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        // Isolated Apps shortcut
                        Box(contentAlignment = Alignment.Center) {
                            IconButton(
                                onClick = onOpenAppsManager,
                                modifier = Modifier.testTag("open_apps_manager_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GridView,
                                    contentDescription = "Isolated Apps",
                                    modifier = Modifier.size(19.dp),
                                    tint = animatedDockInk
                                )
                            }
                            if (sandboxAppCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = (-10).dp, y = 11.dp)
                                        .size(5.dp)
                                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                                )
                            }
                        }

                        // Sheet handle button
                        IconButton(
                            onClick = onOpenMenu,
                            modifier = Modifier.testTag("open_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreHoriz,
                                contentDescription = "More controls",
                                modifier = Modifier.size(21.dp),
                                tint = animatedDockInk
                            )
                        }

                        // Manual dock hide cross button
                        IconButton(
                            onClick = onHideDock,
                            modifier = Modifier.testTag("dock_hide_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Hide dock",
                                modifier = Modifier.size(17.dp),
                                tint = animatedDockInk.copy(alpha = 0.72f)
                            )
                        }
                    }
                }

                // Hairline progress rail along the bottom edge of the dock
                if (progress in 1..99 && !isStartPage) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((progress / 100f).coerceIn(0.05f, 1f))
                                .height(2.dp)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandActionChip(
    icon: ImageVector,
    label: String,
    emphasized: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = when {
        !enabled -> MaterialTheme.colorScheme.surfaceContainer
        emphasized -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        emphasized -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = bg,
        border = if (emphasized) null else BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier.height(44.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
        }
    }
}
