package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.SecurityGuard
import com.example.core.UrlFormatter
import com.example.ui.theme.ShieldGreen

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
    onUrlSubmit: (String) -> Unit,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onOpenAppsManager: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenMenu: () -> Unit
) {
    val isStartPage = SecurityGuard.isStartPage(url)
    var textInput by remember(tabId) { mutableStateOf(if (isStartPage) "" else url) }
    var isFocused by remember(tabId) { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    LaunchedEffect(url, isFocused) {
        if (!isFocused) {
            textInput = if (SecurityGuard.isStartPage(url)) "" else url
        }
    }

    fun submit() {
        val query = textInput.trim()
        isFocused = false
        focusManager.clearFocus()
        keyboardController?.hide()
        if (query.isNotEmpty()) {
            onUrlSubmit(query)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AnimatedVisibility(visible = progress in 1..99 && !isStartPage) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            }

            // Floating rounded pill dock (single bottom bar — zero clutter)
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    // Contextual Back or Home button (48dp target)
                    IconButton(
                        onClick = { if (canGoBack && !isStartPage) onBack() else onHome() },
                        modifier = Modifier.testTag(if (canGoBack && !isStartPage) "bottom_back_button" else "bottom_home_button")
                    ) {
                        Icon(
                            imageVector = if (canGoBack && !isStartPage) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Home,
                            contentDescription = if (canGoBack && !isStartPage) "Back" else "Start Page",
                            modifier = Modifier.size(20.dp),
                            tint = if (isStartPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // Search / URL Pill
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        border = BorderStroke(
                            width = if (isFocused) 1.5.dp else 1.dp,
                            color = if (isFocused) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when {
                                    isIncognito -> Icons.Default.VisibilityOff
                                    vpnActive -> Icons.Default.Shield
                                    isStartPage -> Icons.Default.Search
                                    else -> Icons.Default.Lock
                                },
                                contentDescription = when {
                                    isIncognito -> "Incognito Tab"
                                    vpnActive -> "VPN Connected"
                                    isStartPage -> "Search"
                                    else -> "Connection Status"
                                },
                                modifier = Modifier.size(16.dp),
                                tint = when {
                                    isIncognito -> MaterialTheme.colorScheme.tertiary
                                    vpnActive -> ShieldGreen
                                    else -> MaterialTheme.colorScheme.primary
                                }
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (isFocused) {
                                    BasicTextField(
                                        value = textInput,
                                        onValueChange = { textInput = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = MaterialTheme.colorScheme.onSurface
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                        keyboardActions = KeyboardActions(onGo = { submit() }),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { state ->
                                                isFocused = state.isFocused
                                            }
                                            .testTag("url_input_field"),
                                        decorationBox = { inner ->
                                            if (textInput.isEmpty()) {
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
                                    )
                                } else {
                                    val displayText = if (isStartPage) "Search or URL" else UrlFormatter.displayHost(url)
                                    BasicTextField(
                                        value = displayText,
                                        onValueChange = {},
                                        readOnly = true,
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            color = if (isStartPage) MaterialTheme.colorScheme.onSurfaceVariant
                                            else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (isStartPage) FontWeight.Normal else FontWeight.Medium
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onFocusChanged { state ->
                                                if (state.isFocused) {
                                                    isFocused = true
                                                    textInput = if (isStartPage) "" else url
                                                }
                                            }
                                            .testTag("url_display_field")
                                    )
                                }
                            }

                            if (isFocused) {
                                IconButton(
                                    onClick = {
                                        if (textInput.isNotEmpty()) {
                                            textInput = ""
                                        } else {
                                            isFocused = false
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                        }
                                    },
                                    modifier = Modifier.testTag("url_clear_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = if (textInput.isNotEmpty()) "Clear" else "Cancel",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else if (isIncognito) {
                                Box(
                                    modifier = Modifier
                                        .padding(end = 10.dp)
                                        .size(7.dp)
                                        .background(MaterialTheme.colorScheme.tertiary, CircleShape)
                                )
                            }
                        }
                    }

                    // Dedicated Apps Manager quick button (48dp target)
                    Box(contentAlignment = Alignment.Center) {
                        IconButton(
                            onClick = onOpenAppsManager,
                            modifier = Modifier.testTag("open_apps_manager_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Apps,
                                contentDescription = "Sandboxed Apps Manager",
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (sandboxAppCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-10).dp, y = 10.dp)
                                    .size(7.dp)
                                    .background(ShieldGreen, CircleShape)
                            )
                        }
                    }

                    // Tabs count button (48dp target)
                    Box(contentAlignment = Alignment.Center) {
                        IconButton(
                            onClick = onOpenTabs,
                            modifier = Modifier.testTag("open_tabs_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tab,
                                contentDescription = "Open Tabs",
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (tabCount > 0) {
                            Badge(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-6).dp, y = 6.dp)
                            ) {
                                Text(
                                    text = tabCount.coerceAtMost(99).toString(),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Menu button (48dp target)
                    IconButton(
                        onClick = onOpenMenu,
                        modifier = Modifier.testTag("open_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Menu",
                            modifier = Modifier.size(21.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
