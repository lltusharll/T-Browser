package com.example.core

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

sealed class ParsedDocument {
    abstract val title: String
    abstract val subtitle: String
    abstract val uri: Uri

    data class TextDoc(
        override val title: String,
        override val subtitle: String,
        override val uri: Uri,
        val text: String,
        val truncated: Boolean = false
    ) : ParsedDocument()

    data class TableDoc(
        override val title: String,
        override val subtitle: String,
        override val uri: Uri,
        val rows: List<List<String>>,
        val truncated: Boolean = false
    ) : ParsedDocument()

    data class SlidesDoc(
        override val title: String,
        override val subtitle: String,
        override val uri: Uri,
        val slides: List<Pair<Int, String>>
    ) : ParsedDocument()

    data class PdfDoc(
        override val title: String,
        override val subtitle: String,
        override val uri: Uri
    ) : ParsedDocument()

    data class LegacyOfficeDoc(
        override val title: String,
        override val subtitle: String,
        override val uri: Uri,
        val formatLabel: String,
        val mimeType: String
    ) : ParsedDocument()

    data class FolderListing(
        override val title: String,
        override val subtitle: String,
        override val uri: Uri,
        val entries: List<FolderEntry>
    ) : ParsedDocument()

    data class ErrorDoc(
        override val title: String,
        override val subtitle: String,
        override val uri: Uri,
        val message: String
    ) : ParsedDocument()
}

data class FolderEntry(
    val name: String,
    val uri: Uri,
    val mimeType: String,
    val sizeBytes: Long,
    val isDirectory: Boolean
)

/**
 * Zero-permission Storage Access Framework (SAF) parser for local files and folders.
 * Supports plain text/code/markdown, CSV/TSV tables, DOCX, XLSX, PPTX, PDF, and folder browsing.
 * Legacy binary Office 97-2003 (.doc/.xls/.ppt) files hand off gracefully to external viewers.
 */
object DocumentParser {
    private const val MAX_TEXT_BYTES = 512 * 1024 // 512 KB preview cap
    private const val MAX_ZIP_ENTRY_BYTES = 8 * 1024 * 1024 // 8 MB zip-bomb safety cap
    private const val MAX_TABLE_ROWS = 250

    fun parseUri(context: Context, uri: Uri): ParsedDocument {
        val displayName = queryDisplayName(context, uri)
        val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
        val ext = displayName.substringAfterLast('.', "").lowercase()

        return try {
            when {
                ext == "pdf" || mime == "application/pdf" -> ParsedDocument.PdfDoc(
                    title = displayName,
                    subtitle = "PDF document",
                    uri = uri
                )
                ext == "docx" || mime.contains("wordprocessingml") -> parseDocx(context, uri, displayName)
                ext == "xlsx" || mime.contains("spreadsheetml") -> parseXlsx(context, uri, displayName)
                ext == "pptx" || mime.contains("presentationml") -> parsePptx(context, uri, displayName)
                ext == "doc" || mime == "application/msword" -> ParsedDocument.LegacyOfficeDoc(
                    title = displayName,
                    subtitle = "Legacy Word (.doc)",
                    uri = uri,
                    formatLabel = "Word 97–2003 (.doc)",
                    mimeType = "application/msword"
                )
                ext == "xls" || mime == "application/vnd.ms-excel" -> ParsedDocument.LegacyOfficeDoc(
                    title = displayName,
                    subtitle = "Legacy Excel (.xls)",
                    uri = uri,
                    formatLabel = "Excel 97–2003 (.xls)",
                    mimeType = "application/vnd.ms-excel"
                )
                ext == "ppt" || mime == "application/vnd.ms-powerpoint" -> ParsedDocument.LegacyOfficeDoc(
                    title = displayName,
                    subtitle = "Legacy PowerPoint (.ppt)",
                    uri = uri,
                    formatLabel = "PowerPoint 97–2003 (.ppt)",
                    mimeType = "application/vnd.ms-powerpoint"
                )
                ext in setOf("csv", "tsv") || mime == "text/csv" -> parseDelimitedTable(
                    context = context,
                    uri = uri,
                    title = displayName,
                    delimiter = if (ext == "tsv") '\t' else ','
                )
                else -> parsePlainText(context, uri, displayName, ext.ifBlank { mime.ifBlank { "text" } })
            }
        } catch (e: Exception) {
            ParsedDocument.ErrorDoc(
                title = displayName,
                subtitle = "Could not open",
                uri = uri,
                message = e.localizedMessage ?: "Unsupported or corrupted file."
            )
        }
    }

    fun listFolder(context: Context, treeUri: Uri): ParsedDocument.FolderListing {
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        return listDocumentChildren(context, childrenUri, treeUri, queryTreeTitle(treeUri, docId))
    }

    fun listSubfolder(context: Context, treeUri: Uri, folderDocUri: Uri, folderName: String): ParsedDocument.FolderListing {
        val docId = DocumentsContract.getDocumentId(folderDocUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        return listDocumentChildren(context, childrenUri, treeUri, folderName)
    }

    private fun listDocumentChildren(
        context: Context,
        childrenUri: Uri,
        treeUri: Uri,
        title: String
    ): ParsedDocument.FolderListing {
        val entries = mutableListOf<FolderEntry>()
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext() && entries.size < 300) {
                val id = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: id
                val mime = cursor.getString(2).orEmpty()
                val size = if (cursor.isNull(3)) 0L else cursor.getLong(3)
                val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                entries.add(FolderEntry(name = name, uri = docUri, mimeType = mime, sizeBytes = size, isDirectory = isDir))
            }
        }
        val sorted = entries.sortedWith(compareByDescending<FolderEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        return ParsedDocument.FolderListing(
            title = title,
            subtitle = "${sorted.size} item(s)",
            uri = treeUri,
            entries = sorted
        )
    }

    private fun queryTreeTitle(uri: Uri, fallback: String): String {
        val seg = uri.lastPathSegment ?: fallback
        return seg.substringAfterLast(':').substringAfterLast('/').ifBlank { "Folder" }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = c.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':').orEmpty().ifBlank { "Document" }
    }

    private fun parsePlainText(context: Context, uri: Uri, title: String, label: String): ParsedDocument.TextDoc {
        val bytes = context.contentResolver.openInputStream(uri)?.use { readCapped(it, MAX_TEXT_BYTES) }
            ?: ByteArray(0) to false
        val raw = bytes.first.toString(Charsets.UTF_8)
        return ParsedDocument.TextDoc(
            title = title,
            subtitle = label.uppercase(),
            uri = uri,
            text = raw.ifBlank { "(Empty file)" },
            truncated = bytes.second
        )
    }

    private fun parseDelimitedTable(context: Context, uri: Uri, title: String, delimiter: Char): ParsedDocument.TableDoc {
        val (bytes, wasTruncated) = context.contentResolver.openInputStream(uri)?.use { readCapped(it, MAX_TEXT_BYTES) }
            ?: (ByteArray(0) to false)
        val lines = bytes.toString(Charsets.UTF_8).lineSequence().filter { it.isNotBlank() }.take(MAX_TABLE_ROWS + 1).toList()
        val rows = lines.take(MAX_TABLE_ROWS).map { parseCsvLine(it, delimiter) }
        return ParsedDocument.TableDoc(
            title = title,
            subtitle = "${rows.size} row(s)",
            uri = uri,
            rows = rows,
            truncated = wasTruncated || lines.size > MAX_TABLE_ROWS
        )
    }

    internal fun parseCsvLine(line: String, delimiter: Char): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    out.add(cur.toString().trim())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
            i++
        }
        out.add(cur.toString().trim())
        return out
    }

    private fun parseDocx(context: Context, uri: Uri, title: String): ParsedDocument {
        val xml = readZipEntry(context, uri, "word/document.xml")
            ?: return ParsedDocument.ErrorDoc(title, "DOCX", uri, "Missing word/document.xml inside archive.")
        val paragraphs = extractXmlParagraphs(xml, paragraphTag = "p", textTag = "t")
        val content = paragraphs.joinToString("\n\n").ifBlank { "(No readable text found in document)" }
        return ParsedDocument.TextDoc(
            title = title,
            subtitle = "DOCX · ${paragraphs.size} paragraph(s)",
            uri = uri,
            text = content
        )
    }

    private fun parseXlsx(context: Context, uri: Uri, title: String): ParsedDocument {
        val entries = readMultipleZipEntries(context, uri) { name ->
            name == "xl/sharedStrings.xml" || name == "xl/worksheets/sheet1.xml"
        }
        val sheetXml = entries["xl/worksheets/sheet1.xml"]
            ?: return ParsedDocument.ErrorDoc(title, "XLSX", uri, "Could not locate worksheet data in workbook.")
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { extractXmlParagraphs(it, "si", "t") }.orEmpty()
        val rows = parseXlsxSheet(sheetXml, sharedStrings)
        return ParsedDocument.TableDoc(
            title = title,
            subtitle = "XLSX · ${rows.size} row(s)",
            uri = uri,
            rows = rows,
            truncated = rows.size >= MAX_TABLE_ROWS
        )
    }

    private fun parsePptx(context: Context, uri: Uri, title: String): ParsedDocument {
        val slideRegex = Regex("""^ppt/slides/slide(\d+)\.xml$""")
        val slideXmls = readMultipleZipEntries(context, uri) { slideRegex.matches(it) }
        if (slideXmls.isEmpty()) {
            return ParsedDocument.ErrorDoc(title, "PPTX", uri, "No slides found inside presentation.")
        }
        val slides = slideXmls.entries
            .mapNotNull { (name, xml) ->
                val num = slideRegex.find(name)?.groupValues?.get(1)?.toIntOrNull() ?: return@mapNotNull null
                val lines = extractXmlParagraphs(xml, paragraphTag = "p", textTag = "t")
                num to lines.joinToString("\n").ifBlank { "(Empty slide)" }
            }
            .sortedBy { it.first }
        return ParsedDocument.SlidesDoc(
            title = title,
            subtitle = "PPTX · ${slides.size} slide(s)",
            uri = uri,
            slides = slides
        )
    }

    private fun readZipEntry(context: Context, uri: Uri, targetName: String): ByteArray? {
        return readMultipleZipEntries(context, uri) { it == targetName }[targetName]
    }

    private fun readMultipleZipEntries(
        context: Context,
        uri: Uri,
        predicate: (String) -> Boolean
    ): Map<String, ByteArray> {
        val results = mutableMapOf<String, ByteArray>()
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(BufferedInputStream(stream)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && predicate(entry.name)) {
                        val (data, _) = readCapped(zip, MAX_ZIP_ENTRY_BYTES)
                        results[entry.name] = data
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
        return results
    }

    private fun readCapped(input: InputStream, maxBytes: Int): Pair<ByteArray, Boolean> {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        var truncated = false
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            val remaining = maxBytes - total
            if (remaining <= 0) {
                truncated = true
                break
            }
            val toWrite = read.coerceAtMost(remaining)
            out.write(buf, 0, toWrite)
            total += toWrite
            if (read > remaining) {
                truncated = true
                break
            }
        }
        return out.toByteArray() to truncated
    }

    private fun extractXmlParagraphs(xmlBytes: ByteArray, paragraphTag: String, textTag: String): List<String> {
        val result = mutableListOf<String>()
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(xmlBytes.inputStream(), "UTF-8")

        var event = parser.eventType
        var inParagraph = false
        var inText = false
        val current = StringBuilder()

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val local = parser.name
                    if (local == paragraphTag) {
                        inParagraph = true
                        current.clear()
                    } else if (inParagraph && local == textTag) {
                        inText = true
                    } else if (inParagraph && local == "tab") {
                        current.append('\t')
                    } else if (inParagraph && local == "br") {
                        current.append('\n')
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inParagraph && inText) current.append(parser.text.orEmpty())
                }
                XmlPullParser.END_TAG -> {
                    val local = parser.name
                    if (local == textTag) {
                        inText = false
                    } else if (local == paragraphTag && inParagraph) {
                        val line = current.toString().trim()
                        if (line.isNotEmpty()) result.add(line)
                        inParagraph = false
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun parseXlsxSheet(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(xmlBytes.inputStream(), "UTF-8")

        var event = parser.eventType
        var currentRow: MutableList<String>? = null
        var currentCellType = ""
        var inCellValue = false
        var cellText = StringBuilder()

        while (event != XmlPullParser.END_DOCUMENT && rows.size < MAX_TABLE_ROWS) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> currentRow = mutableListOf()
                    "c" -> {
                        currentCellType = parser.getAttributeValue(null, "t").orEmpty()
                        cellText.clear()
                    }
                    "v", "t" -> inCellValue = true
                }
                XmlPullParser.TEXT -> {
                    if (inCellValue) cellText.append(parser.text.orEmpty())
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v", "t" -> inCellValue = false
                    "c" -> {
                        val raw = cellText.toString().trim()
                        val value = if (currentCellType == "s") {
                            raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                        } else raw
                        currentRow?.add(value)
                    }
                    "row" -> {
                        val r = currentRow
                        if (r != null && r.any { it.isNotBlank() }) rows.add(r)
                        currentRow = null
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${bytes / 1024} KB"
            else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }
}
