package com.example.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.DocumentParser
import com.example.core.FolderEntry
import com.example.core.ParsedDocument
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Zero-permission local document & folder reader powered by Storage Access Framework (SAF).
 * Handles TXT/MD/JSON/XML/HTML/LOG, CSV/TSV, DOCX, XLSX, PPTX, PDF (via PdfRenderer),
 * folder browsing, and graceful external handoff for legacy binary .doc/.xls/.ppt files.
 */
@Composable
fun DocumentViewerDialog(
    onBeforeLaunchPicker: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeDoc by remember { mutableStateOf<ParsedDocument?>(null) }
    var activeTreeUri by remember { mutableStateOf<Uri?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isLoading = true
                activeDoc = withContext(Dispatchers.IO) { DocumentParser.parseUri(context, uri) }
                isLoading = false
            }
        }
    }

    val openFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            activeTreeUri = treeUri
            scope.launch {
                isLoading = true
                activeDoc = withContext(Dispatchers.IO) {
                    runCatching { DocumentParser.listFolder(context, treeUri) }
                        .getOrElse {
                            ParsedDocument.ErrorDoc(
                                title = "Folder",
                                subtitle = "Access error",
                                uri = treeUri,
                                message = it.localizedMessage ?: "Could not read folder contents."
                            )
                        }
                }
                isLoading = false
            }
        }
    }

    fun pickFile() {
        onBeforeLaunchPicker()
        openFileLauncher.launch(arrayOf("*/*"))
    }

    fun pickFolder() {
        onBeforeLaunchPicker()
        openFolderLauncher.launch(null)
    }

    fun openExternal(uri: Uri, mimeType: String) {
        onBeforeLaunchPicker()
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Open with"))
        } catch (_: Exception) {
            Toast.makeText(context, "No compatible viewer installed", Toast.LENGTH_SHORT).show()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        val tree = activeTreeUri
                        val current = activeDoc
                        if (current != null && current !is ParsedDocument.FolderListing && tree != null) {
                            scope.launch {
                                isLoading = true
                                activeDoc = withContext(Dispatchers.IO) { DocumentParser.listFolder(context, tree) }
                                isLoading = false
                            }
                        } else {
                            onDismiss()
                        }
                    }, modifier = Modifier.testTag("doc_viewer_close")) {
                        Icon(
                            if (activeDoc != null && activeDoc !is ParsedDocument.FolderListing && activeTreeUri != null)
                                Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Close,
                            contentDescription = "Back or close"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeDoc?.title ?: "Files & document reader",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeDoc?.subtitle ?: "txt, pdf, docx, xlsx, pptx, csv, folders",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = { pickFile() }, modifier = Modifier.testTag("doc_pick_file")) {
                        Icon(Icons.Default.Description, contentDescription = "Open file")
                    }
                    IconButton(onClick = { pickFolder() }, modifier = Modifier.testTag("doc_pick_folder")) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Open folder")
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        isLoading -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }

                        activeDoc == null -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(28.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "Read local files & folders privately",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Opens TXT, MD, CSV, JSON, XML, PDF, DOCX, XLSX, PPTX, and folders using Android's zero-permission file picker.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Button(
                                        onClick = { pickFile() },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.testTag("doc_empty_open_file")
                                    ) {
                                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Open file")
                                    }
                                    OutlinedButton(
                                        onClick = { pickFolder() },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.testTag("doc_empty_open_folder")
                                    ) {
                                        Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Open folder")
                                    }
                                }
                            }
                        }

                        activeDoc is ParsedDocument.TextDoc -> {
                            val doc = activeDoc as ParsedDocument.TextDoc
                            SelectionContainer {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (doc.truncated) {
                                        Text(
                                            text = "Preview capped at 512 KB for speed.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = doc.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }

                        activeDoc is ParsedDocument.TableDoc -> {
                            val doc = activeDoc as ParsedDocument.TableDoc
                            val hScroll = rememberScrollState()
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .horizontalScroll(hScroll)
                                    .padding(12.dp)
                            ) {
                                itemsIndexed(doc.rows) { rowIdx, cells ->
                                    Row(
                                        modifier = Modifier
                                            .background(
                                                if (rowIdx == 0) MaterialTheme.colorScheme.surfaceContainerHigh
                                                else if (rowIdx % 2 == 0) MaterialTheme.colorScheme.surfaceContainerLow
                                                else Color.Transparent
                                            )
                                            .padding(vertical = 8.dp)
                                    ) {
                                        cells.forEach { cell ->
                                            Text(
                                                text = cell,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontWeight = if (rowIdx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                                    fontFamily = JetBrainsMonoFontFamily
                                                ),
                                                modifier = Modifier
                                                    .width(140.dp)
                                                    .padding(horizontal = 8.dp),
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }

                        activeDoc is ParsedDocument.SlidesDoc -> {
                            val doc = activeDoc as ParsedDocument.SlidesDoc
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                items(doc.slides, key = { it.first }) { (slideNum, text) ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "SLIDE ${slideNum.toString().padStart(2, '0')}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            SelectionContainer {
                                                Text(
                                                    text = text,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        activeDoc is ParsedDocument.PdfDoc -> {
                            PdfPageViewer(uri = (activeDoc as ParsedDocument.PdfDoc).uri)
                        }

                        activeDoc is ParsedDocument.LegacyOfficeDoc -> {
                            val doc = activeDoc as ParsedDocument.LegacyOfficeDoc
                            Column(
                                modifier = Modifier.fillMaxSize().padding(28.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.AutoMirrored.Filled.InsertDriveFile, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(doc.formatLabel, style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Older binary Office files can't be parsed inline without heavy libraries. Modern .docx, .xlsx, and .pptx open directly here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Button(onClick = { openExternal(doc.uri, doc.mimeType) }) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open with another app")
                                }
                            }
                        }

                        activeDoc is ParsedDocument.FolderListing -> {
                            val listing = activeDoc as ParsedDocument.FolderListing
                            if (listing.entries.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Empty folder", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    items(listing.entries, key = { it.uri.toString() }) { entry: FolderEntry ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    val tree = activeTreeUri
                                                    scope.launch {
                                                        isLoading = true
                                                        activeDoc = withContext(Dispatchers.IO) {
                                                            if (entry.isDirectory && tree != null) {
                                                                DocumentParser.listSubfolder(context, tree, entry.uri, entry.name)
                                                            } else {
                                                                DocumentParser.parseUri(context, entry.uri)
                                                            }
                                                        }
                                                        isLoading = false
                                                    }
                                                }
                                                .padding(horizontal = 20.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = when {
                                                    entry.isDirectory -> Icons.Default.Folder
                                                    entry.name.endsWith(".csv", true) || entry.name.endsWith(".xlsx", true) -> Icons.Default.TableChart
                                                    else -> Icons.Default.Description
                                                },
                                                contentDescription = null,
                                                tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(14.dp))
                                            Text(
                                                text = entry.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            val sizeText = DocumentParser.formatFileSize(entry.sizeBytes)
                                            if (sizeText.isNotEmpty() && !entry.isDirectory) {
                                                Text(
                                                    text = sizeText,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    }
                                }
                            }
                        }

                        activeDoc is ParsedDocument.ErrorDoc -> {
                            val err = activeDoc as ParsedDocument.ErrorDoc
                            Column(
                                modifier = Modifier.fillMaxSize().padding(28.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("Couldn't preview file", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(err.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(14.dp))
                                OutlinedButton(onClick = { openExternal(err.uri, "*/*") }) {
                                    Text("Open externally")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPageViewer(uri: Uri) {
    val context = LocalContext.current
    var pageIndex by remember(uri) { mutableIntStateOf(0) }
    var pageCount by remember(uri) { mutableIntStateOf(0) }
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var errorMsg by remember(uri) { mutableStateOf<String?>(null) }
    var holder by remember(uri) { mutableStateOf<Pair<ParcelFileDescriptor, PdfRenderer>?>(null) }

    DisposableEffect(uri) {
        onDispose {
            val current = holder
            holder = null
            runCatching { current?.second?.close() }
            runCatching { current?.first?.close() }
        }
    }

    LaunchedEffect(uri, pageIndex) {
        val activeHolder = holder ?: withContext(Dispatchers.IO) {
            val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
                ?: return@withContext null
            try {
                pfd to PdfRenderer(pfd)
            } catch (_: Exception) {
                runCatching { pfd.close() }
                null
            }
        }?.also { holder = it }

        if (activeHolder == null) {
            errorMsg = "Could not open PDF renderer for this file."
            return@LaunchedEffect
        }

        val renderer = activeHolder.second
        val count = runCatching { renderer.pageCount }.getOrDefault(0)
        pageCount = count
        if (count == 0) {
            errorMsg = "PDF has no readable pages."
            return@LaunchedEffect
        }
        val rendered = withContext(Dispatchers.IO) {
            runCatching {
                renderer.openPage(pageIndex.coerceIn(0, count - 1)).use { page ->
                    val scale = 2
                    val bmp = Bitmap.createBitmap(
                        (page.width * scale).coerceAtMost(2200),
                        (page.height * scale).coerceAtMost(3000),
                        Bitmap.Config.ARGB_8888
                    )
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }.getOrNull()
        }
        if (rendered == null) {
            errorMsg = "Unable to render page ${pageIndex + 1}."
        } else {
            errorMsg = null
            bitmap = rendered
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (errorMsg != null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.TopCenter
            ) {
                bitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "PDF page ${pageIndex + 1}",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    )
                } ?: CircularProgressIndicator(modifier = Modifier.padding(top = 48.dp))
            }
            if (pageCount > 1) {
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { if (pageIndex > 0) pageIndex-- }, enabled = pageIndex > 0) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous page")
                    }
                    Text(
                        text = "Page ${pageIndex + 1} / $pageCount",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                    )
                    IconButton(onClick = { if (pageIndex < pageCount - 1) pageIndex++ }, enabled = pageIndex < pageCount - 1) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next page")
                    }
                }
            }
        }
    }
}
