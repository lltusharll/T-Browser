package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.unit.sp
import com.example.core.ProcessSlotAllocator
import com.example.core.PwaMetadata
import com.example.core.SecurityLevel
import com.example.core.ShortcutIconRenderer
import com.example.data.SandboxedAppEntity
import com.example.ui.components.InstallSandboxDialog
import com.example.ui.components.InstallSandboxRequest
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ShieldGreen
import com.example.ui.theme.SpaceGroteskFontFamily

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
    defaultSecurityLevel: SecurityLevel = SecurityLevel.BALANCED,
    onFetchMetadata: suspend (String, String) -> PwaMetadata,
    onLaunchApp: (SandboxedAppEntity) -> Unit,
    onLaunchSecret: (SandboxedAppEntity) -> Unit,
    onInstallOrUpdate: (InstallSandboxRequest) -> Unit,
    onPinApp: (SandboxedAppEntity) -> Unit,
    onPromoteSlot: (SandboxedAppEntity) -> Unit,
    onWipeApp: (SandboxedAppEntity) -> Unit,
    onWipeAllOverflow: () -> Unit,
    onDeleteApp: (SandboxedAppEntity) -> Unit,
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onBack: () -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editingApp by remember { mutableStateOf<SandboxedAppEntity?>(null) }
    var actionSheetApp by remember { mutableStateOf<SandboxedAppEntity?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(AppFilter.ALL) }
    var listMode by remember { mutableStateOf(true) }

    val slotMap = remember(sandboxedApps) {
        sandboxedApps.filter { it.isDedicatedProcess }.associateBy { it.processSlot }
    }
    val usedDedicatedSlots = slotMap.size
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
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "isolated",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 22.sp,
                            letterSpacing = (-0.6).sp
                        )
                        Text(
                            text = "$usedDedicatedSlots/10",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("drawer_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (sandboxedApps.isNotEmpty()) {
                        IconButton(
                            onClick = onExportBackup,
                            modifier = Modifier.testTag("apps_export_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FileUpload,
                                contentDescription = "Export backup",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onImportBackup,
                        modifier = Modifier.testTag("apps_import_backup_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.FileDownload,
                            contentDescription = "Restore backup",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { listMode = !listMode },
                        modifier = Modifier.testTag("apps_view_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (listMode) Icons.Default.GridView else Icons.AutoMirrored.Filled.FormatListBulleted,
                            contentDescription = if (listMode) "Grid view" else "List view",
                            modifier = Modifier.size(20.dp)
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
                shape = RoundedCornerShape(18.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("drawer_fab_add")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Isolate new web app")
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
                    Text(
                        text = "00 — 09",
                        style = MaterialTheme.typography.displaySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Ten empty process slots",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Isolate any website into its own OS process with separate cookies, storage, and permissions.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = { showAddDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("empty_install_app_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Isolate first app")
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 580.dp)
                ) {
                    // Interactive hardware-style 10-slot PID Matrix (00..09)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            for (slot in 0 until SandboxedAppEntity.DEDICATED_SLOT_COUNT) {
                                val occupant = slotMap[slot]
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1.15f)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(
                                            if (occupant != null) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceContainerHigh
                                        )
                                        .clickable(enabled = occupant != null) {
                                            if (occupant != null) onLaunchApp(occupant)
                                        }
                                        .testTag("pid_slot_$slot"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = slot.toString().padStart(2, '0'),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.sp
                                        ),
                                        color = if (occupant != null) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "tap an occupied slot to launch · secret uses :sandbox_secret",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (overflowCount > 0) {
                                Text(
                                    text = "wipe overflow",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(onClick = onWipeAllOverflow)
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Minimal borderless filter input
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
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
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onBackground,
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth().testTag("apps_search_input"),
                                decorationBox = { inner ->
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            "filter by name or host",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                        )
                                    }
                                    inner()
                                }
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )

                    // Underline text filter tabs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        AppFilter.entries.forEach { filter ->
                            val selected = activeFilter == filter
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { activeFilter = filter }
                                    .padding(vertical = 6.dp)
                                    .testTag("apps_filter_${filter.name.lowercase()}"),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .width(if (selected) 20.dp else 0.dp)
                                        .height(2.dp)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }

                    if (filteredApps.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No apps match that filter.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (listMode) {
                        // Clean hairline ledger rows
                        LazyColumn(
                            contentPadding = PaddingValues(start = 20.dp, end = 12.dp, bottom = 96.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredApps, key = { it.id }) { app ->
                                AppLedgerRow(
                                    app = app,
                                    onLaunch = { onLaunchApp(app) },
                                    onLaunchSecret = { onLaunchSecret(app) },
                                    onManage = { actionSheetApp = app }
                                )
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                )
                            }
                        }
                    } else {
                        // Minimal squircle drawer grid
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 96.dp, top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp),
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
                                        .clip(RoundedCornerShape(14.dp))
                                        .combinedClickable(
                                            onClick = { onLaunchApp(app) },
                                            onLongClick = { actionSheetApp = app }
                                        )
                                        .padding(vertical = 6.dp, horizontal = 4.dp)
                                        .testTag("drawer_app_${app.id}")
                                ) {
                                    Image(
                                        bitmap = iconBitmap.asImageBitmap(),
                                        contentDescription = app.name,
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = app.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = if (app.isDedicatedProcess) "pid ${app.processSlot.toString().padStart(2, '0')}" else "overflow",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp
                                        ),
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
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(text = app.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${ProcessSlotAllocator.slotLabel(app.processSlot)} · ${app.originHost}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                SheetActionItem(Icons.Default.VisibilityOff, "Open secretly (zero-trace PID)") {
                    actionSheetApp = null
                    onLaunchSecret(app)
                }
                SheetActionItem(Icons.Default.Edit, "Edit rules & permissions") {
                    actionSheetApp = null
                    editingApp = app
                }
                SheetActionItem(Icons.Default.PushPin, "Pin to home screen") {
                    actionSheetApp = null
                    onPinApp(app)
                }
                if (!app.isDedicatedProcess) {
                    SheetActionItem(Icons.Default.Memory, "Promote to dedicated PID slot") {
                        actionSheetApp = null
                        onPromoteSlot(app)
                    }
                }
                SheetActionItem(Icons.Default.DeleteSweep, "Wipe data on next launch") {
                    actionSheetApp = null
                    onWipeApp(app)
                }
                SheetActionItem(
                    icon = Icons.Default.Delete,
                    label = "Uninstall & free slot",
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
            defaultSecurityLevel = defaultSecurityLevel,
            onFetchMetadata = onFetchMetadata,
            onDismiss = { showAddDialog = false },
            onConfirm = { req ->
                showAddDialog = false
                onInstallOrUpdate(req)
            }
        )
    }

    editingApp?.let { app ->
        InstallSandboxDialog(
            initialUrl = app.url,
            initialTitle = app.name,
            defaultSecurityLevel = defaultSecurityLevel,
            existingApp = app,
            onFetchMetadata = onFetchMetadata,
            onDismiss = { editingApp = null },
            onConfirm = { req ->
                editingApp = null
                onInstallOrUpdate(req.copy(pinToHome = false))
            }
        )
    }
}

@Composable
private fun AppLedgerRow(
    app: SandboxedAppEntity,
    onLaunch: () -> Unit,
    onLaunchSecret: () -> Unit,
    onManage: () -> Unit
) {
    val iconBitmap = remember(app.id, app.name, app.iconEmoji, app.iconColorHex, app.iconPath) {
        ShortcutIconRenderer.renderAppIconBitmap(
            label = app.name,
            emoji = app.iconEmoji,
            bgColorHex = app.iconColorHex,
            cachedIconPath = app.iconPath,
            sizePx = 128
        )
    }

    val metaSummary = buildList {
        add(if (app.isDedicatedProcess) "pid ${app.processSlot.toString().padStart(2, '0')}" else "overflow")
        if (app.originLockEnabled) add("locked")
        if (app.desktopModeDefault) add("desktop")
        add(if (app.allowFileUploads) "files" else "no files")
        if (!app.allowJs) add("no js")
        if (app.needsWipe) add("wipe queued")
    }.joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onLaunch)
            .padding(vertical = 12.dp)
            .testTag("manager_app_${app.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            bitmap = iconBitmap.asImageBitmap(),
            contentDescription = app.name,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
            Text(
                text = metaSummary,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp
                ),
                color = if (app.isDedicatedProcess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onLaunchSecret, modifier = Modifier.testTag("manager_secret_${app.id}")) {
            Icon(
                Icons.Default.VisibilityOff,
                contentDescription = "Open ${app.name} secretly",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(onClick = onManage) {
            Icon(
                Icons.Default.MoreHoriz,
                contentDescription = "Manage ${app.name}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}
