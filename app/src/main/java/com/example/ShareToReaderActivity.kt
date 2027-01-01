package com.example

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.core.ReaderArticle
import com.example.core.ReaderModeExtractor
import com.example.core.SecurityGuard
import com.example.core.ShareUtils
import com.example.data.BrowserDatabase
import com.example.data.BrowserRepository
import com.example.ui.components.ReaderModeDialog
import com.example.ui.theme.AccentPalette
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.SagaSagePrimaryHex
import com.example.ui.theme.SagaSageSecondaryHex
import com.example.ui.theme.ThemeConfig
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.ThemeSurfaceStyle
import com.example.ui.theme.normalizeHex

/**
 * Lightweight Share-to-Reader activity shown as "WebLite Reader" in Android's Share sheet.
 * Fetches & formats shared articles cleanly without creating tabs, cookies, or history entries.
 */
class ShareToReaderActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val sharedText = if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT)
        } else {
            intent?.dataString
        }
        val targetUrl = ShareUtils.extractFirstHttpUrl(sharedText)
        if (targetUrl == null || !SecurityGuard.isSafeHttpUrl(targetUrl)) {
            Toast.makeText(this, "No valid article URL found", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val repo = BrowserRepository(BrowserDatabase.getDatabase(applicationContext).browserDao())

        setContent {
            var themeConfig by remember { mutableStateOf(ThemeConfig()) }
            var article by remember { mutableStateOf<ReaderArticle?>(null) }
            var isLoading by remember { mutableStateOf(true) }

            LaunchedEffect(targetUrl) {
                val loadedMode = ThemeMode.fromValue(repo.getSetting("theme_mode", ThemeMode.SYSTEM.name))
                val defaultCurated = AccentPalette.fromValue(repo.getSetting("accent_palette", AccentPalette.SAGE.name)).toCurated()
                themeConfig = ThemeConfig(
                    themeMode = if (loadedMode == ThemeMode.AMOLED_DARK) ThemeMode.DARK else loadedMode,
                    surfaceStyle = ThemeSurfaceStyle.fromValue(repo.getSetting("theme_surface_style", ThemeSurfaceStyle.SOLID.name)),
                    primaryHex = normalizeHex(repo.getSetting("theme_primary_hex", defaultCurated.primaryHex), SagaSagePrimaryHex),
                    secondaryHex = normalizeHex(repo.getSetting("theme_secondary_hex", defaultCurated.secondaryHex), SagaSageSecondaryHex),
                    tintBackground = repo.getSetting("theme_tint_bg", "true").toBoolean(),
                    amoledBlack = repo.getSetting("theme_amoled_black", (loadedMode == ThemeMode.AMOLED_DARK).toString()).toBoolean()
                )
                val httpsOnly = repo.getSetting("https_only", "true").toBoolean()
                val safeUrl = if (httpsOnly) SecurityGuard.upgradeToHttps(targetUrl) else targetUrl
                article = ReaderModeExtractor.fetchAndExtract(safeUrl)
                isLoading = false
            }

            fun openFullPageInMain() {
                startActivity(
                    Intent(this@ShareToReaderActivity, MainActivity::class.java).apply {
                        putExtra("open_url", targetUrl)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }
                )
                finish()
            }

            MyApplicationTheme(themeConfig = themeConfig) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f)
                ) {
                    when {
                        isLoading -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator()
                                    Text(
                                        text = "Preparing clean Reader view…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        article != null -> {
                            val loaded = article!!
                            ReaderModeDialog(
                                article = loaded,
                                onSaveAsPdf = { openFullPageInMain() },
                                onShare = { ShareUtils.shareLink(this@ShareToReaderActivity, loaded.title, loaded.sourceUrl) },
                                onOpenInBrowser = { openFullPageInMain() },
                                onDismiss = { finish() }
                            )
                        }

                        else -> {
                            Box(
                                modifier = Modifier.fillMaxSize().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text("Couldn't extract clean text", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "This site may require scripts to render content.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Button(onClick = { openFullPageInMain() }, shape = RoundedCornerShape(24.dp)) {
                                        Text("Open in browser")
                                    }
                                    TextButton(onClick = { finish() }) { Text("Close") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
