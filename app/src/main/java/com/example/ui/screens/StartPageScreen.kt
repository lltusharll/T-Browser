package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddModerator
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.SearchEngine
import com.example.core.ShortcutIconRenderer
import com.example.core.UrlFormatter
import com.example.data.BookmarkEntity
import com.example.data.SandboxedAppEntity
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalThemeSurfaceStyle
import com.example.ui.theme.ShieldGreen
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.ThemeSurfaceStyle

/**
 * Serene, ultra-minimal Start canvas:
 * - Only a centered rounded URL/search capsule right in the middle of the screen, with no branding or mode labels above it.
 * - Secret / Incognito / Isolate capsule pills smoothly appear only when clicking/focusing the search bar.
 * - Selecting a mode dynamically tints both the search capsule accents and the ambient background canvas.
 * - A quiet floating rounded hub pill at the bottom opens All Apps, Tools, Theme, and Settings.
 */
private enum class StartMode { NORMAL, SECRET, INCOGNITO, ISOLATE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartPageScreen(
    isIncognito: Boolean,
    tabCount: Int,
    defaultSearchEngine: SearchEngine,
    adBlockEnabled: Boolean,
    blockedCount: Int,
    httpsOnlyMode: Boolean,
    isVpnActive: Boolean,
    sandboxedApps: List<SandboxedAppEntity>,
    bookmarks: List<BookmarkEntity>,
    onSubmitQuery: (String) -> Unit,
    onIsolateQuery: (String) -> Unit,
    onLaunchApp: (SandboxedAppEntity) -> Unit,
    onNewIncognitoTab: (String?) -> Unit,
    onLaunchSecret: (urlOrQuery: String, title: String) -> Unit,
    onOpenTabs: () -> Unit,
    onOpenAppsManager: () -> Unit,
    onOpenInstallApp: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenDocumentViewer: () -> Unit,
    onOpenThemeStudio: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchText by remember { mutableStateOf("") }
    var isFocused by remember { mutableStateOf(false) }
    var selectedMode by remember(isIncognito) {
        mutableStateOf(if (isIncognito) StartMode.INCOGNITO else StartMode.NORMAL)
    }
    var showAppsSheet by remember { mutableStateOf(false) }
    var showToolsSheet by remember { mutableStateOf(false) }

    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val isKeyboardVisible = WindowInsets.ime.getBottom(density) > 0
    val isGlass = LocalThemeSurfaceStyle.current == ThemeSurfaceStyle.GLASS

    val targetAccent = when (selectedMode) {
        StartMode.NORMAL -> MaterialTheme.colorScheme.primary
        StartMode.SECRET -> MaterialTheme.colorScheme.tertiary
        StartMode.INCOGNITO -> MaterialTheme.colorScheme.secondary
        StartMode.ISOLATE -> ShieldGreen
    }
    val primaryGlow by animateColorAsState(targetValue = targetAccent, label = "start_mode_accent")
    val secondaryGlow = MaterialTheme.colorScheme.secondary
    val bgColor = MaterialTheme.colorScheme.background
    val isSpecialMode = selectedMode != StartMode.NORMAL

    fun submit(overrideMode: StartMode = selectedMode) {
        val trimmed = searchText.trim()
        if (trimmed.isNotEmpty()) {
            keyboard?.hide()
            focusManager.clearFocus()
            searchText = ""
            when (overrideMode) {
                StartMode.NORMAL -> onSubmitQuery(trimmed)
                StartMode.INCOGNITO -> onNewIncognitoTab(trimmed)
                StartMode.SECRET -> onLaunchSecret(trimmed, "Secret Session")
                StartMode.ISOLATE -> onIsolateQuery(trimmed)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .drawBehind {
                // Soft ambient radial depth tuned to the active Shatranj palette and selected browsing mode
                if (isSpecialMode) {
                    drawRect(color = primaryGlow.copy(alpha = 0.055f))
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryGlow.copy(alpha = if (isSpecialMode) 0.22f else 0.09f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.44f),
                        radius = size.minDimension * 0.92f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            (if (isSpecialMode) primaryGlow else secondaryGlow).copy(alpha = if (isSpecialMode) 0.11f else 0.06f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.82f, size.height * 0.78f),
                        radius = size.minDimension * 0.68f
                    )
                )
            }
            .imePadding()
    ) {
        // Exact vertical center: pure rounded URL/search capsule without branding or mode labels
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Centered hero capsule URL/search bar
            Surface(
                shape = CircleShape,
                color = when {
                    isSpecialMode -> primaryGlow.copy(alpha = if (isGlass) 0.14f else 0.09f)
                    isGlass -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f)
                    else -> MaterialTheme.colorScheme.surfaceContainerLowest
                },
                shadowElevation = if (isFocused || isSpecialMode) 3.dp else 1.5.dp,
                border = BorderStroke(
                    width = if (isFocused || isSpecialMode) 1.5.dp else 0.75.dp,
                    color = when {
                        isFocused -> primaryGlow
                        isSpecialMode -> primaryGlow.copy(alpha = 0.65f)
                        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        focusRequester.requestFocus()
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 10.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(primaryGlow.copy(alpha = if (isSpecialMode) 0.22f else 0.11f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (selectedMode) {
                                StartMode.NORMAL -> Icons.Default.Search
                                StartMode.SECRET -> Icons.Default.Lock
                                StartMode.INCOGNITO -> Icons.Default.VisibilityOff
                                StartMode.ISOLATE -> Icons.Default.AddModerator
                            },
                            contentDescription = null,
                            tint = primaryGlow,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        BasicTextField(
                            value = searchText,
                            onValueChange = { searchText = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onBackground,
                                fontFamily = SpaceGroteskFontFamily
                            ),
                            cursorBrush = SolidColor(primaryGlow),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { submit() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 24.dp)
                                .focusRequester(focusRequester)
                                .onFocusChanged { isFocused = it.isFocused }
                                .testTag("start_search_input"),
                            decorationBox = { inner ->
                                if (searchText.isEmpty()) {
                                    Text(
                                        text = when (selectedMode) {
                                            StartMode.NORMAL -> "Search ${defaultSearchEngine.displayName} or enter URL"
                                            StartMode.SECRET -> "Search zero-trace secret or URL"
                                            StartMode.INCOGNITO -> "Search incognito or enter URL"
                                            StartMode.ISOLATE -> "Enter URL to open as isolated app"
                                        },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                inner()
                            }
                        )
                    }

                    if (searchText.isNotEmpty()) {
                        IconButton(
                            onClick = { searchText = "" },
                            modifier = Modifier.testTag("start_search_clear")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Surface(
                            onClick = { submit() },
                            shape = CircleShape,
                            color = primaryGlow,
                            modifier = Modifier
                                .size(48.dp)
                                .padding(4.dp)
                                .testTag("start_search_go")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = "Go",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Quick privacy & isolation capsule pills appear only when clicking/focusing the search bar
            AnimatedVisibility(
                visible = isFocused || searchText.isNotEmpty(),
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top)
            ) {
                Row(
                    modifier = Modifier.padding(top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StartActionCapsule(
                        icon = Icons.Default.Lock,
                        label = "Secret",
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        isActive = selectedMode == StartMode.SECRET,
                        tag = "start_secret_button",
                        onClick = {
                            if (searchText.isNotBlank()) {
                                submit(StartMode.SECRET)
                            } else {
                                selectedMode = if (selectedMode == StartMode.SECRET) StartMode.NORMAL else StartMode.SECRET
                                focusRequester.requestFocus()
                            }
                        }
                    )
                    StartActionCapsule(
                        icon = Icons.Default.VisibilityOff,
                        label = "Incognito",
                        accentColor = MaterialTheme.colorScheme.secondary,
                        isActive = selectedMode == StartMode.INCOGNITO,
                        tag = "start_incognito_button",
                        onClick = {
                            if (searchText.isNotBlank()) {
                                submit(StartMode.INCOGNITO)
                            } else {
                                selectedMode = if (selectedMode == StartMode.INCOGNITO) StartMode.NORMAL else StartMode.INCOGNITO
                                focusRequester.requestFocus()
                            }
                        }
                    )
                    StartActionCapsule(
                        icon = Icons.Default.AddModerator,
                        label = "Isolate",
                        accentColor = ShieldGreen,
                        isActive = selectedMode == StartMode.ISOLATE,
                        tag = "start_isolate_button",
                        onClick = {
                            if (searchText.isNotBlank()) {
                                submit(StartMode.ISOLATE)
                            } else {
                                selectedMode = if (selectedMode == StartMode.ISOLATE) StartMode.NORMAL else StartMode.ISOLATE
                                focusRequester.requestFocus()
                            }
                        }
                    )
                }
            }
        }

        // Whisper-quiet floating rounded hub capsule at the bottom (NO browser bar here)
        AnimatedVisibility(
            visible = !isKeyboardVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                    alpha = if (isGlass) 0.78f else 0.94f
                ),
                shadowElevation = 2.dp,
                border = BorderStroke(
                    0.75.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isGlass) 0.5f else 0.75f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    StartHubIcon(
                        icon = Icons.Default.GridView,
                        contentDescription = "All isolated apps",
                        showDot = sandboxedApps.isNotEmpty(),
                        tag = "start_manage_apps_button",
                        onClick = { showAppsSheet = true }
                    )
                    StartHubIcon(
                        icon = Icons.Default.Tune,
                        contentDescription = "Tools & files",
                        showDot = false,
                        tag = "start_tools_button",
                        onClick = { showToolsSheet = true }
                    )
                    StartHubIcon(
                        icon = Icons.Default.Palette,
                        contentDescription = "Theme Studio",
                        showDot = false,
                        tint = MaterialTheme.colorScheme.primary,
                        tag = "start_theme_studio_button",
                        onClick = onOpenThemeStudio
                    )
                    StartHubIcon(
                        icon = Icons.Default.Settings,
                        contentDescription = "Settings",
                        showDot = false,
                        tag = "start_settings_button",
                        onClick = onOpenSettings
                    )
                }
            }
        }
    }

    // Rounded All Isolated Apps Sheet
    if (showAppsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAppsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 22.dp, end = 22.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Isolated apps",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${sandboxedApps.count { it.isDedicatedProcess }}/10 dedicated processes active",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        onClick = { showAppsSheet = false; onOpenInstallApp() },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("start_install_app_tile")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Isolate new app",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "New",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                if (sandboxedApps.isEmpty()) {
                    Surface(
                        onClick = { showAppsSheet = false; onOpenInstallApp() },
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("start_apps_empty_row")
                    ) {
                        Row(
                            modifier = Modifier.padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddModerator,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("No isolated apps yet", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Turn any website into its own private sandboxed app",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Column {
                            sandboxedApps.forEachIndexed { idx, app ->
                                val rowIcon = remember(app.id, app.name, app.iconEmoji, app.iconColorHex, app.iconPath) {
                                    ShortcutIconRenderer.renderAppIconBitmap(
                                        label = app.name,
                                        emoji = app.iconEmoji,
                                        bgColorHex = app.iconColorHex,
                                        cachedIconPath = app.iconPath,
                                        sizePx = 112
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            showAppsSheet = false
                                            onLaunchApp(app)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                        .testTag("start_app_list_${app.id}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Image(
                                        bitmap = rowIcon.asImageBitmap(),
                                        contentDescription = app.name,
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = app.name,
                                                style = MaterialTheme.typography.bodyLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (app.biometricLockEnabled) {
                                                Icon(
                                                    imageVector = Icons.Default.Fingerprint,
                                                    contentDescription = "Locked",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${UrlFormatter.displayHost(app.url)} · " +
                                                if (app.isDedicatedProcess) "pid ${app.processSlot.toString().padStart(2, '0')}" else "overflow",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            showAppsSheet = false
                                            onLaunchSecret(app.url, "${app.name} (Secret)")
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.VisibilityOff,
                                            contentDescription = "Open ${app.name} in Secret",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (idx < sandboxedApps.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }
                    }
                }

                Surface(
                    onClick = { showAppsSheet = false; onOpenAppsManager() },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Open full apps manager",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    // Rounded Tools & Privacy Sheet
    if (showToolsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showToolsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 22.dp, end = 22.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tools",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = (if (isVpnActive || adBlockEnabled) ShieldGreen else MaterialTheme.colorScheme.outline)
                            .copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = buildString {
                                if (adBlockEnabled) append("$blockedCount blocked") else append("filter off")
                                if (isVpnActive) append(" · vpn")
                                else if (httpsOnlyMode) append(" · https")
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = if (isVpnActive || adBlockEnabled) ShieldGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Quick rounded action tiles
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ToolTileCard(
                        icon = Icons.Default.VisibilityOff,
                        title = "Private",
                        subtitle = "Incognito tab",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        onClick = { showToolsSheet = false; onNewIncognitoTab(null) }
                    )
                    ToolTileCard(
                        icon = Icons.Default.Lock,
                        title = "Secret",
                        subtitle = "Zero-trace PID",
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f),
                        onClick = { showToolsSheet = false; onLaunchSecret("https://duckduckgo.com", "Secret Session") }
                    )
                }

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Column {
                        ToolListRow(
                            icon = Icons.Default.FolderOpen,
                            label = "Files & docs",
                            trailing = "PDF · Office · CSV",
                            tag = "start_open_files_button",
                            onClick = { showToolsSheet = false; onOpenDocumentViewer() }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                        ToolListRow(
                            icon = Icons.Default.Bookmarks,
                            label = "Bookmarks & history",
                            trailing = if (bookmarks.isNotEmpty()) "${bookmarks.size} saved" else "",
                            tag = "start_bookmarks_button",
                            onClick = { showToolsSheet = false; onOpenBookmarks() }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                        ToolListRow(
                            icon = Icons.Default.Layers,
                            label = "Open tabs",
                            trailing = "$tabCount",
                            tag = "start_tabs_button",
                            onClick = { showToolsSheet = false; onOpenTabs() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StartHubIcon(
    icon: ImageVector,
    contentDescription: String,
    showDot: Boolean,
    tag: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Box(contentAlignment = Alignment.Center) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(48.dp)
                .testTag(tag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
        }
        if (showDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-10).dp, y = 10.dp)
                    .size(6.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
        }
    }
}

@Composable
private fun ToolTileCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(tint.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ToolListRow(
    icon: ImageVector,
    label: String,
    trailing: String,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (trailing.isNotBlank()) {
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun StartActionCapsule(
    icon: ImageVector,
    label: String,
    accentColor: Color,
    isActive: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (isActive) accentColor.copy(alpha = 0.16f)
        else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
        border = BorderStroke(
            width = if (isActive) 1.dp else 0.75.dp,
            color = if (isActive) accentColor.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        ),
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = if (isActive) accentColor else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
