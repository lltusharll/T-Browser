package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.UserScriptPresets
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun UserscriptEditorDialog(
    appName: String,
    initialEnabled: Boolean,
    initialCss: String,
    initialJs: String,
    onSave: (enabled: Boolean, css: String, js: String) -> Unit,
    onDismiss: () -> Unit
) {
    var enabled by remember(initialEnabled) { mutableStateOf(initialEnabled) }
    var cssText by remember(initialCss) { mutableStateOf(initialCss) }
    var jsText by remember(initialJs) { mutableStateOf(initialJs) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Userscript & CSS") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Run on $appName", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "Injected inside this isolated container only",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }

                Text("Quick presets", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    UserScriptPresets.presets.forEach { preset ->
                        FilterChip(
                            selected = (preset.css.isNotBlank() && cssText.contains(preset.css.take(24))) ||
                                (preset.js.isNotBlank() && jsText.contains(preset.js.take(24))),
                            onClick = {
                                if (preset.css.isNotBlank() && !cssText.contains(preset.css.take(24))) {
                                    cssText = if (cssText.isBlank()) preset.css else "$cssText\n\n${preset.css}"
                                }
                                if (preset.js.isNotBlank() && !jsText.contains(preset.js.take(24))) {
                                    jsText = if (jsText.isBlank()) preset.js else "$jsText\n\n${preset.js}"
                                }
                                enabled = true
                            },
                            label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedTextField(
                    value = cssText,
                    onValueChange = { cssText = it },
                    label = { Text("Custom CSS") },
                    placeholder = { Text("/* Hide banners or tune layout */") },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 90.dp, max = 160.dp)
                        .testTag("userscript_css_input")
                )

                OutlinedTextField(
                    value = jsText,
                    onValueChange = { jsText = it },
                    label = { Text("Custom JavaScript") },
                    placeholder = { Text("// Runs after page load (requires JS on)") },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 90.dp, max = 160.dp)
                        .testTag("userscript_js_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(enabled, cssText.trim(), jsText.trim()) },
                modifier = Modifier.testTag("userscript_save_button")
            ) {
                Text("Save & reload")
            }
        },
        dismissButton = {
            Row {
                if (cssText.isNotBlank() || jsText.isNotBlank()) {
                    TextButton(onClick = { cssText = ""; jsText = "" }) {
                        Text("Clear")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}
