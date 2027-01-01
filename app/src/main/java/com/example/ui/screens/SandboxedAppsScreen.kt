package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ProcessSlotAllocator
import com.example.core.PwaMetadata
import com.example.core.ShortcutIconRenderer
import com.example.data.SandboxedAppEntity
import com.example.ui.components.InstallSandboxDialog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ShieldGreen

private enum class AppFilter(val label: String) {
    ALL("All"),
    DEDICATED("Dedicated PID"),
    OVERFLOW("Overflow"),
    NEEDS_WIPE("Wipe Queued")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SandboxedAppsScreen(
    sandboxedApps: List<SandboxedAppEntity>,
    onFetchMetadata: suspend (String, String) -> PwaMetadata,
    onLaunchApp: (SandboxedAppEntity) -> Unit,
    onInstallOrUpdate: (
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
    ) -> Unit,
    onPinApp: (SandboxedAppEntity) -> Unit,
    onPromoteSlot: (SandboxedAppEntity) -> Unit,
    onWipeApp: (SandboxedAppEntity) -> Unit,
    onWipeAllOverflow: () -> Unit,
    onDeleteApp: (SandboxedAppEntity) -> Unit,
    onBack: () -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editingApp by remember { mutableStateOf<SandboxedAppEntity?>(null) }
    var actionSheetApp by remember { mutableStateOf<SandboxedAppEntity?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(AppFilter.ALL) }
    var listMode by remember { mutableStateOf(true) } // Default to rich Manager List view

    val usedDedicatedSlots = remember(sandboxedApps) {
        sandboxedApps.count { it.isDedicatedProcess }
    }
    val overflowCount = remember(sandboxedApps) {
        sandboxedApps.count { !it.isDedicatedProcess }
    }

    val filteredApps = remember(sandboxedApps, searchQuery, activeFilter) {
        sandboxedApps.filter { app ->
            val matchesQuery = searchQuery.isBlank() ||
                app.name.contains(searchQuery, ignoreCase = true) ||
                app.originHost.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (activeFilter) {
                AppFilter.ALL -> true
                AppFilter.DEDICATED -> app.isDedicatedProcess
                AppFilter.OVERFLOW -> !app.isDedicatedProcess
                AppFilter.NEEDS_WIPE -> app.needsWipe
            }
            matchesQuery && matchesFilter
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Apps Manager", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "${sandboxedApps.size} installed · $usedDedicatedSlots/${SandboxedAppEntity.DEDICATED_SLOT_COUNT} dedicated PIDs",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("drawer_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { listMode = !listMode },
                        modifier = Modifier.testTag("apps_view_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (listMode) Icons.Default.GridView else Icons.AutoMirrored.Filled.FormatListBulleted,
                            contentDescription = if (listMode) "Switch to Grid View" else "Switch to Manager List"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("drawer_fab_add")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Install Sandboxed App")
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (sandboxedApps.isEmpty()) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.size(80.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = "No Sandboxed Apps Yet",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Turn any website or PWA into a full-screen isolated app with its own OS process, memory heap, cookies, storage, and permission wall.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.testTag("empty_install_app_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Install First App")
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp)
                ) {
                    // Live PID Isolation Capacity Meter
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Process Isolation Capacity",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "$usedDedicatedSlots / ${SandboxedAppEntity.DEDICATED_SLOT_COUNT} PIDs",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = ShieldGreen
                                )
                            }
                            LinearProgressIndicator(
                                progress = { usedDedicatedSlots / SandboxedAppEntity.DEDICATED_SLOT_COUNT.toFloat() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                            if (overflowCount > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$overflowCount app(s) using isolated overflow profiles",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(onClick = onWipeAllOverflow) {
                                        Text("Wipe Overflow", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }

                    // Search Bar
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .height(48.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth().testTag("apps_search_input"),
                                    decorationBox = { inner ->
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                "Filter apps by name or domain",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        inner()
                                    }
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    // Filter Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = activeFilter == filter,
                                onClick = { activeFilter = filter },
                                label = { Text(filter.label) },
                                modifier = Modifier.testTag("apps_filter_${filter.name.lowercase()}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    if (filteredApps.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No apps match your filter.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (listMode) {
                        // Rich Manager List View
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredApps, key = { it.id }) { app ->
                                AppManagerCard(
                                    app = app,
                                    onLaunch = { onLaunchApp(app) },
                                    onManage = { actionSheetApp = app },
                                    onEdit = { editingApp = app },
                                    onPin = { onPinApp(app) }
                                )
                            }
                        }
                    } else {
                        // Compact 3-Column App Drawer Grid View
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp, top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredApps, key = { it.id }) { app ->
                                val iconBitmap = remember(app.id, app.name, app.iconEmoji, app.iconColorHex, app.iconPath) {
                                    ShortcutIconRenderer.renderAppIconBitmap(
                                        label = app.name,
                                        emoji = app.iconEmoji,
                                        bgColorHex = app.iconColorHex,
                                        cachedIconPath = app.iconPath,
                                        sizePx = 160
                                    )
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .combinedClickable(
                                            onClick = { onLaunchApp(app) },
                                            onLongClick = { actionSheetApp = app }
                                        )
                                        .padding(vertical = 8.dp, horizontal = 4.dp)
                                        .testTag("drawer_app_${app.id}")
                                ) {
                                    Box(modifier = Modifier.size(68.dp)) {
                                        Image(
                                            bitmap = iconBitmap.asImageBitmap(),
                                            contentDescription = app.name,
                                            modifier = Modifier
                                                .size(64.dp)
                                                .align(Alignment.Center)
                                                .clip(RoundedCornerShape(16.dp))
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = if (app.isDedicatedProcess) ShieldGreen else MaterialTheme.colorScheme.tertiary,
                                            border = BorderStroke(2.dp, MaterialTheme.colorScheme.background),
                                            modifier = Modifier
                                                .size(20.dp)
                                                .align(Alignment.BottomEnd)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.Lock,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = app.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = if (app.isDedicatedProcess) "PID #${app.processSlot}" else "Overflow",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = if (app.isDedicatedProcess) ShieldGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    actionSheetApp?.let { app ->
        ModalBottomSheet(
            onDismissRequest = { actionSheetApp = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(text = app.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${ProcessSlotAllocator.slotLabel(app.processSlot)} · ${app.originHost}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))

                SheetActionItem(Icons.Default.Edit, "Edit Rules & Permissions") {
                    actionSheetApp = null
                    editingApp = app
                }
                SheetActionItem(Icons.Default.PushPin, "Pin to Home Screen") {
                    actionSheetApp = null
                    onPinApp(app)
                }
                if (!app.isDedicatedProcess) {
                    SheetActionItem(Icons.Default.Memory, "Promote to Dedicated PID Slot") {
                        actionSheetApp = null
                        onPromoteSlot(app)
                    }
                }
                SheetActionItem(Icons.Default.DeleteSweep, "Wipe App Data on Next Launch") {
                    actionSheetApp = null
                    onWipeApp(app)
                }
                SheetActionItem(
                    icon = Icons.Default.Delete,
                    label = "Uninstall & Free Sandbox Slot",
                    destructive = true
                ) {
                    actionSheetApp = null
                    onDeleteApp(app)
                }
            }
        }
    }

    if (showAddDialog) {
        InstallSandboxDialog(
            initialUrl = "https://",
            initialTitle = "",
            onFetchMetadata = onFetchMetadata,
            onDismiss = { showAddDialog = false },
            onConfirm = { name, url, emoji, colorHex, iconPath, adBlock, desktop, originLock, cam, mic, loc, pin ->
                showAddDialog = false
                onInstallOrUpdate(name, url, emoji, colorHex, iconPath, adBlock, desktop, originLock, cam, mic, loc, pin)
            }
        )
    }

    editingApp?.let { app ->
        InstallSandboxDialog(
            initialUrl = app.url,
            initialTitle = app.name,
            existingApp = app,
            onFetchMetadata = onFetchMetadata,
            onDismiss = { editingApp = null },
            onConfirm = { name, url, emoji, colorHex, iconPath, adBlock, desktop, originLock, cam, mic, loc, _ ->
                editingApp = null
                onInstallOrUpdate(name, url, emoji, colorHex, iconPath, adBlock, desktop, originLock, cam, mic, loc, false)
            }
        )
    }
}

@Composable
private fun AppManagerCard(
    app: SandboxedAppEntity,
    onLaunch: () -> Unit,
    onManage: () -> Unit,
    onEdit: () -> Unit,
    onPin: () -> Unit
) {
    val iconBitmap = remember(app.id, app.name, app.iconEmoji, app.iconColorHex, app.iconPath) {
        ShortcutIconRenderer.renderAppIconBitmap(
            label = app.name,
            emoji = app.iconEmoji,
            bgColorHex = app.iconColorHex,
            cachedIconPath = app.iconPath,
            sizePx = 144
        )
    }

    Surface(
        onClick = onLaunch,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth().testTag("manager_app_${app.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    bitmap = iconBitmap.asImageBitmap(),
                    contentDescription = app.name,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = app.originHost,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onPin) {
                    Icon(Icons.Default.PushPin, contentDescription = "Pin to Home", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit Rules", modifier = Modifier.size(18.dp))
                }
            }

            // Compact live security badges row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(
                    label = if (app.isDedicatedProcess) "PID #${app.processSlot}" else "Overflow",
                    highlighted = app.isDedicatedProcess
                )
                if (app.originLockEnabled) StatusPill("Origin Lock", true)
                if (app.adBlock) StatusPill("Ad-Block", true)
                if (app.desktopModeDefault) StatusPill("Desktop", false)
                if (app.needsWipe) StatusPill("Wipe Queued", false)
                if (app.allowCamera || app.allowMicrophone || app.allowLocation) {
                    StatusPill("HW Access", false)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onManage,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("More Actions")
                }
                Button(
                    onClick = onLaunch,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Launch")
                }
            }
        }
    }
}

@Composable
private fun StatusPill(label: String, highlighted: Boolean) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        else MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SheetActionItem(
    icon: ImageVector,
    label: String,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(14.dp))
            Text(text = label, style = MaterialTheme.typography.bodyLarge, color = tint)
        }
    }
}
