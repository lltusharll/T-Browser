package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.ReaderArticle
import com.example.core.UrlFormatter
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun ReaderModeDialog(
    article: ReaderArticle,
    onSaveAsPdf: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
    onOpenInBrowser: (() -> Unit)? = null
) {
    var fontSizeSp by remember { mutableFloatStateOf(17f) }
    var useSerif by remember { mutableStateOf(true) }
    val bodyFamily = if (useSerif) FontFamily.Serif else FontFamily.SansSerif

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
                // Clean top reader bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("reader_close_button")) {
                        Icon(Icons.Default.Close, contentDescription = "Close reader")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Reader view",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                        Text(
                            text = UrlFormatter.displayHost(article.sourceUrl),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        onClick = { useSerif = !useSerif },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        Text(
                            text = if (useSerif) "Serif" else "Sans",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    IconButton(onClick = { fontSizeSp = (fontSizeSp - 1.5f).coerceAtLeast(13f) }) {
                        Icon(Icons.Default.TextDecrease, contentDescription = "Smaller text", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { fontSizeSp = (fontSizeSp + 1.5f).coerceAtMost(26f) }) {
                        Icon(Icons.Default.TextIncrease, contentDescription = "Larger text", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onSaveAsPdf, modifier = Modifier.testTag("reader_pdf_button")) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Save as PDF", modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = onShare, modifier = Modifier.testTag("reader_share_button")) {
                        Icon(Icons.Default.Share, contentDescription = "Share link", modifier = Modifier.size(19.dp))
                    }
                    if (onOpenInBrowser != null) {
                        IconButton(onClick = onOpenInBrowser, modifier = Modifier.testTag("reader_open_tab_button")) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open full page", modifier = Modifier.size(19.dp))
                        }
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                SelectionContainer {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = article.title,
                            fontFamily = bodyFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = (fontSizeSp + 8f).sp,
                            lineHeight = (fontSizeSp + 14f).sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (article.byline.isNotBlank()) {
                            Text(
                                text = article.byline,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        if (article.paragraphs.isEmpty()) {
                            Text(
                                text = "Could not extract article text from this page. Try Save as PDF to capture the full layout.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            article.paragraphs.forEach { para ->
                                when {
                                    para.startsWith("## ") -> Text(
                                        text = para.removePrefix("## "),
                                        fontFamily = bodyFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = (fontSizeSp + 4f).sp,
                                        lineHeight = (fontSizeSp + 10f).sp,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.padding(top = 8.dp)
                                    )
                                    para.startsWith("### ") -> Text(
                                        text = para.removePrefix("### "),
                                        fontFamily = bodyFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = (fontSizeSp + 2f).sp,
                                        lineHeight = (fontSizeSp + 8f).sp,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.padding(top = 6.dp)
                                    )
                                    para.startsWith("> ") -> Text(
                                        text = para.removePrefix("> "),
                                        fontFamily = bodyFamily,
                                        fontStyle = FontStyle.Italic,
                                        fontSize = fontSizeSp.sp,
                                        lineHeight = (fontSizeSp + 9f).sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(10.dp))
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                    else -> Text(
                                        text = para,
                                        fontFamily = bodyFamily,
                                        fontSize = fontSizeSp.sp,
                                        lineHeight = (fontSizeSp + 10f).sp,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}
