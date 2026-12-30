package com.ardia.android.media

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ardia.android.browse.Browser
import com.ardia.android.theme.MaterialType
import com.ardia.android.ui.Symbol
import com.ardia.android.ui.sheetInsets
import com.ardia.android.ui.solidNavigationStrip
import com.ardia.browser.Page
import com.ardia.design.ArdiaSymbols
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.coroutines.resume

private fun findVideoWebView(view: View?): WebView? {
    if (view == null) return null
    if (view is WebView) return view
    if (view is ViewGroup) {
        for (i in 0 until view.childCount) {
            findVideoWebView(view.getChildAt(i))?.let { return it }
        }
    }
    return null
}

private suspend fun evalJs(page: Page, script: String): String? {
    val web = findVideoWebView(page.view.value) ?: return null
    return suspendCancellableCoroutine { cont ->
        web.evaluateJavascript(script) { value ->
            if (cont.isActive) cont.resume(value)
        }
    }
}

private val SPEED_OPTIONS = listOf(0.5, 0.75, 1.0, 1.25, 1.5, 2.0, 2.5, 3.0)

data class PageVideoSnapshot(
    val found: Boolean,
    val playing: Boolean = false,
    val muted: Boolean = false,
    val rate: Double = 1.0,
    val currentTime: Double = 0.0,
    val duration: Double = 0.0,
    val directUrl: String? = null,
)

private const val DETECT_VIDEO_JS = """
(function() {
  const vids = Array.from(document.querySelectorAll('video'));
  if (!vids.length) return JSON.stringify({found:false});
  const v = vids.find(x => !x.paused) || vids.sort((a,b) => (b.clientWidth*b.clientHeight)-(a.clientWidth*a.clientHeight))[0];
  const src = v.currentSrc || v.src || '';
  const direct = (src.startsWith('http://') || src.startsWith('https://')) ? src : null;
  return JSON.stringify({
    found: true,
    playing: !v.paused,
    muted: !!v.muted,
    rate: Number(v.playbackRate || 1),
    currentTime: Number(v.currentTime || 0),
    duration: Number.isFinite(v.duration) ? Number(v.duration) : 0,
    directUrl: direct
  });
})();
"""

/**
 * Samsung Internet-inspired Video Assistant bottom sheet for CosmoBrowser.
 * Gives instant one-tap access to fullscreen playback, Picture-in-Picture,
 * speed presets, skip +/-10s, mute, and direct video download on the active page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoAssistantSheet(browser: Browser, page: Page?) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf<PageVideoSnapshot?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var activeRate by remember { mutableDoubleStateOf(1.0) }

    fun refresh() {
        val target = page ?: return
        scope.launch {
            val raw = runCatching { evalJs(target, DETECT_VIDEO_JS) }.getOrNull()
            val decoded = raw?.trim()?.let {
                val unwrapped = if (it.startsWith("\"") && it.endsWith("\"")) {
                    runCatching { JSONTokener(it).nextValue() as? String }.getOrNull() ?: it
                } else {
                    it
                }
                runCatching { JSONObject(unwrapped) }.getOrNull()
            }
            if (decoded != null && decoded.optBoolean("found", false)) {
                val parsed = PageVideoSnapshot(
                    found = true,
                    playing = decoded.optBoolean("playing", false),
                    muted = decoded.optBoolean("muted", false),
                    rate = decoded.optDouble("rate", 1.0),
                    currentTime = decoded.optDouble("currentTime", 0.0),
                    duration = decoded.optDouble("duration", 0.0),
                    directUrl = decoded.optString("directUrl").takeIf { it.isNotBlank() && it != "null" },
                )
                snapshot = parsed
                activeRate = parsed.rate
            } else {
                snapshot = PageVideoSnapshot(found = false)
            }
        }
    }

    fun runVideoJs(js: String, note: String? = null) {
        val target = page ?: return
        scope.launch {
            runCatching { evalJs(target, js) }
            if (note != null) feedback = note
            refresh()
        }
    }

    LaunchedEffect(page) { refresh() }

    ModalBottomSheet(
        onDismissRequest = browser::closeVideoAssistant,
        sheetState = sheetState,
        modifier = Modifier.statusBarsPadding(),
        containerColor = scheme.surfaceContainerLow,
        contentWindowInsets = { sheetInsets() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .solidNavigationStrip(scheme.surfaceContainerLow)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Symbol(ArdiaSymbols.playFill, size = 20.dp, tint = scheme.primary)
                    Text("Cosmo Video Player", style = MaterialType.headlineSmall, color = scheme.onSurface)
                }
                TextButton(onClick = browser::closeVideoAssistant) { Text("Done") }
            }

            if (feedback != null) {
                Text(feedback.orEmpty(), style = MaterialType.labelMedium, color = scheme.primary)
            }

            val video = snapshot
            when {
                page == null -> Text("Open a web page with a video to use Cosmo Video Player.", style = MaterialType.bodyMedium, color = scheme.onSurfaceVariant)
                video == null -> Text("Detecting video on this page…", style = MaterialType.bodyMedium, color = scheme.onSurfaceVariant)
                !video.found -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(scheme.surfaceContainerHighest)
                            .padding(16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("No video detected yet", style = MaterialType.titleSmall, color = scheme.onSurface)
                            Text(
                                "Start playing a video on the page, then open Video Player for fullscreen gestures, speed control, PiP, aspect modes, and downloads.",
                                style = MaterialType.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                else -> {
                    // Primary playback controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoTile(ArdiaSymbols.backwardFill, "-10s", Modifier.weight(1f)) {
                            runVideoJs("(function(){const v=document.querySelector('video');if(v)v.currentTime=Math.max(0,(v.currentTime||0)-10);})()")
                        }
                        VideoTile(
                            if (video.playing) ArdiaSymbols.pauseFill else ArdiaSymbols.playFill,
                            if (video.playing) "Pause" else "Play",
                            Modifier.weight(1f),
                            accent = true,
                        ) {
                            runVideoJs("(function(){const v=document.querySelector('video');if(v){if(v.paused)v.play();else v.pause();}})()")
                        }
                        VideoTile(ArdiaSymbols.forwardFill, "+10s", Modifier.weight(1f)) {
                            runVideoJs("(function(){const v=document.querySelector('video');if(v)v.currentTime=(v.currentTime||0)+10;})()")
                        }
                        VideoTile(
                            if (video.muted) ArdiaSymbols.speakerSlashFill else ArdiaSymbols.speakerWave2Fill,
                            if (video.muted) "Unmute" else "Mute",
                            Modifier.weight(1f),
                        ) {
                            runVideoJs("(function(){const v=document.querySelector('video');if(v)v.muted=!v.muted;})()")
                        }
                    }

                    // Speed selector pills
                    Text("Playback Speed", style = MaterialType.labelMedium, color = scheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SPEED_OPTIONS.forEach { speed ->
                            val selected = kotlin.math.abs(activeRate - speed) < 0.01
                            val label = if (speed == speed.toInt().toDouble()) "${speed.toInt()}.0×" else "${speed}×"
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) scheme.primary else scheme.surfaceContainerHighest)
                                    .clickable {
                                        activeRate = speed
                                        runVideoJs(
                                            "(function(){const v=document.querySelector('video');if(v)v.playbackRate=$speed;})()",
                                            "Speed set to $label",
                                        )
                                    }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                            ) {
                                Text(
                                    label,
                                    style = MaterialType.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) scheme.onPrimary else scheme.onSurface,
                                )
                            }
                        }
                    }

                    // Fullscreen, PiP, Download
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = {
                                browser.closeVideoAssistant()
                                runVideoJs("(function(){const v=document.querySelector('video');if(v){v.play?.();(v.requestFullscreen||v.webkitRequestFullscreen)?.call(v);}})()")
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Fullscreen") }
                        FilledTonalButton(
                            onClick = {
                                browser.closeVideoAssistant()
                                browser.requestPictureInPicture(page.id)
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Pop-out PiP") }
                    }
                    if (video.directUrl != null) {
                        FilledTonalButton(
                            onClick = {
                                browser.closeVideoAssistant()
                                page.download(video.directUrl)
                                browser.notice("Starting video download…")
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Download Video") }
                    }
                    Text(
                        "In fullscreen mode: swipe left for brightness, swipe right for volume, swipe horizontally to seek, double-tap sides to skip, lock controls, or cycle aspect ratio.",
                        style = MaterialType.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun VideoTile(
    symbol: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (accent) scheme.primaryContainer else scheme.surfaceContainerHighest)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Symbol(symbol, size = 20.dp, tint = if (accent) scheme.onPrimaryContainer else scheme.onSurfaceVariant)
        Text(
            label,
            style = MaterialType.labelSmall,
            color = if (accent) scheme.onPrimaryContainer else scheme.onSurface,
            maxLines = 1,
        )
    }
}
