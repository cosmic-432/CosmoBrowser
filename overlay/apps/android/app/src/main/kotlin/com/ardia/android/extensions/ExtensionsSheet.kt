package com.ardia.android.extensions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ardia.android.browse.Browser
import com.ardia.android.theme.MaterialType
import com.ardia.android.ui.BarIconButton
import com.ardia.android.ui.Symbol
import com.ardia.android.ui.sheetInsets
import com.ardia.android.ui.solidNavigationStrip
import com.ardia.design.ArdiaSymbols

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CosmoExtensionsSheet(browser: Browser) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extensions by CosmoExtensionStore.extensions.collectAsState()
    var showPasteDialog by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        CosmoExtensionStore.installFromUri(context, uri)
            .onSuccess { statusMessage = "Installed ${it.name}" }
            .onFailure { statusMessage = it.message ?: "Failed to install extension" }
    }

    ModalBottomSheet(
        onDismissRequest = browser::closeExtensions,
        sheetState = sheetState,
        modifier = Modifier.statusBarsPadding(),
        containerColor = scheme.surfaceContainerLow,
        contentWindowInsets = { sheetInsets() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .solidNavigationStrip(scheme.surfaceContainerLow)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Symbol(ArdiaSymbols.chevronLeftForwardslashChevronRight, size = 22.dp, tint = scheme.primary)
                    Text("Extensions", style = MaterialType.headlineSmall, color = scheme.onSurface)
                }
                TextButton(onClick = browser::closeExtensions) { Text("Done") }
            }

            if (statusMessage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.primaryContainer)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(statusMessage.orEmpty(), style = MaterialType.bodySmall, color = scheme.onPrimaryContainer)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = { picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "text/javascript", "application/javascript", "*/*")) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Install .zip / .js", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalButton(
                    onClick = { showPasteDialog = true },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Paste Script", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            TextButton(
                onClick = {
                    val count = CosmoExtensionStore.installBuiltInPresets()
                    statusMessage = if (count > 0) "Added $count starter extensions" else "All starter extensions already added"
                },
            ) {
                Text("Add Cosmo Starter Extensions")
            }

            if (extensions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(scheme.surfaceContainerHighest)
                        .padding(20.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("No extensions installed", style = MaterialType.titleSmall, color = scheme.onSurface)
                        Text(
                            "Install unpacked Chrome extensions (.zip with manifest.json) or userscripts (.user.js) to customize sites.",
                            style = MaterialType.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                extensions.forEach { ext ->
                    ExtensionCard(
                        ext = ext,
                        onToggle = { enabled ->
                            CosmoExtensionStore.setEnabled(ext.id, enabled)
                            statusMessage = "${ext.name} ${if (enabled) "enabled" else "disabled"} (reload page to apply)"
                        },
                        onRemove = {
                            CosmoExtensionStore.remove(ext.id)
                            statusMessage = "Removed ${ext.name}"
                        },
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surfaceContainerHigh)
                    .padding(12.dp),
            ) {
                Text(
                    "Engine compatibility: Content scripts, CSS injection, userscripts, GM_* APIs, and chrome.storage.local run directly in CosmoBrowser's WebView engine. Full desktop .crx extensions requiring MV3 background service workers or webRequest/declarativeNetRequest need a custom Chromium build with enable_extensions=true.",
                    style = MaterialType.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("Paste Userscript") },
            text = {
                OutlinedTextField(
                    value = pasteText,
                    onValueChange = { pasteText = it },
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    placeholder = { Text("// ==UserScript==\n// @name My Script\n// @match *://*/*\n// ==/UserScript==") },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        CosmoExtensionStore.installUserscript(pasteText)
                            .onSuccess {
                                statusMessage = "Installed ${it.name}"
                                pasteText = ""
                                showPasteDialog = false
                            }
                            .onFailure { statusMessage = it.message ?: "Invalid script" }
                    },
                ) { Text("Install") }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ExtensionCard(
    ext: CosmoExtension,
    onToggle: (Boolean) -> Unit,
    onRemove: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(scheme.surfaceContainerHighest)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        ext.name,
                        style = MaterialType.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        ext.kind.badge,
                        style = MaterialType.labelSmall,
                        color = scheme.primary,
                    )
                }
                Text(
                    "v${ext.version} · ${ext.patternCount} site rule${if (ext.patternCount == 1) "" else "s"}",
                    style = MaterialType.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Switch(checked = ext.enabled, onCheckedChange = onToggle)
        }
        if (ext.description.isNotBlank()) {
            Text(ext.description, style = MaterialType.bodySmall, color = scheme.onSurfaceVariant)
        }
        if (ext.hasBackgroundServiceWorker) {
            Text(
                "Note: Background service worker APIs are ignored on WebView; content scripts remain active.",
                style = MaterialType.labelSmall,
                color = scheme.tertiary,
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            BarIconButton(ArdiaSymbols.trash, "Remove ${ext.name}", onRemove, tint = scheme.error, size = 18.dp, width = 38.dp)
        }
    }
}
