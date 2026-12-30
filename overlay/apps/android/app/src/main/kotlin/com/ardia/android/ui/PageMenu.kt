package com.ardia.android.ui

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ardia.android.browse.Browser
import com.ardia.android.browse.ElementZapController
import com.ardia.android.browse.LinkMenu
import com.ardia.android.browse.LinkPeek
import com.ardia.android.reading.PageSummary
import com.ardia.android.reading.rememberReadingMenuState
import com.ardia.android.theme.MaterialType
import com.ardia.browser.Page
import com.ardia.browser.PageRequest
import com.ardia.browser.PageState
import com.ardia.browser.PageZoom
import com.ardia.browser.PressTarget
import com.ardia.design.ArdiaSymbols
import com.ardia.design.Corners
import com.ardia.design.LocalReduceMotion
import com.ardia.mobile.Tab
import com.ardia.mobile.cleanLinkTitle
import com.ardia.mobile.cleanUrl
import com.ardia.mobile.markdownLink
import kotlinx.coroutines.launch

fun cleanLink(url: String, clean: (String) -> String = ::cleanUrl): String = runCatching { clean(url) }.getOrDefault(url)

fun cleanSharedTitle(title: String, url: String = "", clean: (String, String) -> String = ::cleanLinkTitle): String = runCatching { clean(title, url) }.getOrDefault(title)

fun cleanLinkAsMarkdown(url: String, title: String, format: (String, String) -> String = ::markdownLink): String = runCatching { format(title, url) }.getOrDefault(url)

fun copyLink(context: Context, url: String, isPrivate: Boolean = false, markdownTitle: String? = null) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    val clip = ClipData.newPlainText("Link", if (markdownTitle == null) cleanLink(url) else cleanLinkAsMarkdown(url, markdownTitle))
    if (isPrivate && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    clipboard.setPrimaryClip(clip)
}

fun shareLink(context: Context, url: String, title: String?) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, cleanLink(url))
        if (!title.isNullOrBlank()) putExtra(Intent.EXTRA_SUBJECT, cleanSharedTitle(title, url))
    }
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageMenuSheet(browser: Browser, tab: Tab, page: Page?) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val state = page?.state?.collectAsState()?.value ?: PageState(url = tab.url, title = tab.title)
    val url = state.url ?: tab.url
    val sendTargets = rememberSendToDeviceTargets(browser, tab, url)
    val readingMenu = rememberReadingMenuState(browser.reading, page)
    val dismiss: (() -> Unit) -> Unit = { then ->
        scope.launch { sheet.hide() }.invokeOnCompletion {
            browser.closePageMenu()
            then()
        }
    }
    var feedback by remember { mutableStateOf<String?>(null) }
    var pane by remember { mutableStateOf(PageMenuPane.Main) }
    var askingTranslate by remember { mutableStateOf(false) }
    var sendPicker by remember { mutableStateOf(false) }
    val isWeb = com.ardia.browser.BrowserUrl.isWeb(url)
    val readingList = rememberReadingList(browser, url, tab.isPrivate)
    val (hiddenHost, hiddenCount) = rememberHiddenCount(browser, url)
    val translate = { dismiss { TranslationConsent.translate(context, page, url, tab.isPrivate) } }
    val gridTiles = buildList<MenuBoxItem> {
        add(MenuBoxItem(ArdiaSymbols.docPlaintext, "Reader", enabled = readingMenu.readable) {
            dismiss { page?.let(browser.reading::openReader) }
        })
        add(MenuBoxItem(ArdiaSymbols.textMagnifyingglass, "Find") {
            dismiss(browser::startFind)
        })
        add(MenuBoxItem(ArdiaSymbols.squareAndArrowUp, "Share") {
            dismiss { shareLink(context, url, state.title) }
        })
        add(MenuBoxItem(ArdiaSymbols.docOnDoc, "Copy URL") {
            copyLink(context, url, tab.isPrivate)
            feedback = "URL Copied"
        })
        add(MenuBoxItem(ArdiaSymbols.plus, if (tab.isPrivate) "New Private" else "New Tab") {
            dismiss { browser.newTabLike(tab) }
        })
        if (!tab.isPrivate) {
            add(MenuBoxItem(ArdiaSymbols.eyes, "Incognito") { dismiss(browser::newIncognitoTab) })
        }
        add(MenuBoxItem(ArdiaSymbols.playFill, "Video Player", accent = true) {
            dismiss(browser::openVideoAssistant)
        })
        add(MenuBoxItem(ArdiaSymbols.chevronLeftForwardslashChevronRight, "Extensions", accent = true) {
            dismiss(browser::openExtensions)
        })
        if (page != null && TranslationConsent.offered(url)) {
            add(MenuBoxItem(ArdiaSymbols.translate, "Translate") {
                if (TranslationConsent.asks(context, tab.isPrivate)) askingTranslate = true else translate()
            })
        }
        if (readingList.offered) {
            add(MenuBoxItem(
                ArdiaSymbols.eyeglasses,
                if (readingList.saved == true) "Unlist" else "Read Later",
                enabled = readingList.saved != null,
            ) { readingList.toggle(state.title) { feedback = it } })
        }
        add(MenuBoxItem(ArdiaSymbols.docOnDoc, "Copy MD") {
            copyLink(context, url, tab.isPrivate, markdownTitle = state.title)
            feedback = "Markdown Copied"
        })
        if (page != null && hiddenHost != null) {
            add(MenuBoxItem(ArdiaSymbols.eraserFill, "Hide Items") {
                dismiss { ElementZapController.of(browser).start(page) }
            })
            if (hiddenCount > 0) {
                add(MenuBoxItem(ArdiaSymbols.eye, "Show ($hiddenCount)") {
                    ElementZapController.of(browser).showHidden(hiddenHost, page)
                    feedback = PageMenuWords.HIDDEN_SHOWN
                })
            }
        }
        if (isWeb && page != null) {
            add(MenuBoxItem(ArdiaSymbols.printer, "Print") {
                dismiss {
                    if (!printPage(context, page, url, state.title)) {
                        browser.notice(PageMenuWords.PRINT_UNAVAILABLE)
                    }
                }
            })
        }
        if (!tab.isPrivate && isWeb && ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            add(MenuBoxItem(ArdiaSymbols.appsIphoneBadgePlus, "Home Icon") {
                dismiss {
                    if (!pinPageToHomeScreen(context, page, url, state.title)) {
                        browser.notice(PageMenuWords.SHORTCUT_UNAVAILABLE)
                    }
                }
            })
        }
        add(MenuBoxItem(ArdiaSymbols.arrowUpForwardAppFill, "Open App") {
            dismiss { browser.openExternally(url) }
        })
        if (sendTargets != null) {
            if (sendTargets.devices.size == 1) {
                val device = sendTargets.devices[0]
                add(MenuBoxItem(ArdiaSymbols.paperplaneFill, device.name.ifBlank { "Send" }) {
                    dismiss { SendToDevice.send(browser, sendTargets.sync, sendTargets.app.scope, tab, url, state.title, device) }
                })
            } else {
                add(MenuBoxItem(ArdiaSymbols.paperplaneFill, "Send To") {
                    sendPicker = true
                })
            }
        }
        if (readingMenu.summariesOn) {
            add(MenuBoxItem(ArdiaSymbols.sparkles, "Summarize", enabled = readingMenu.readable && !readingMenu.isLoading) {
                dismiss { page?.let { browser.reading.summarize(it, PageSummary.Trigger.Menu) } }
            })
        }
        if (isWeb) {
            add(MenuBoxItem(ArdiaSymbols.info, "Site Info") { pane = PageMenuPane.Site })
        }
        add(MenuBoxItem(ArdiaSymbols.clockArrowCirclepath, "History") {
            dismiss { browser.openLibrary(com.ardia.android.browse.LibrarySection.History) }
        })
        add(MenuBoxItem(ArdiaSymbols.star, "Bookmarks") {
            dismiss { browser.openLibrary(com.ardia.android.browse.LibrarySection.Bookmarks) }
        })
        add(MenuBoxItem(ArdiaSymbols.arrowDownCircleFill, "Downloads") {
            dismiss { browser.openLibrary(com.ardia.android.browse.LibrarySection.Downloads) }
        })
        add(MenuBoxItem(ArdiaSymbols.gearshapeFill, "Settings") {
            dismiss(browser::openSettings)
        })
    }
    ModalBottomSheet(
        onDismissRequest = browser::closePageMenu,
        sheetState = sheet,
        modifier = Modifier.statusBarsPadding(),
        containerColor = scheme.surfaceContainerLow,
        dragHandle = null,
        contentWindowInsets = { sheetInsets() },
    ) {
        BackHandler(enabled = pane == PageMenuPane.Site) { pane = PageMenuPane.Main }
        AnimatedContent(targetState = pane, modifier = Modifier.solidNavigationStrip(scheme.surfaceContainerLow), transitionSpec = { paneTransition(targetState == PageMenuPane.Site, reduceMotion) }, label = "page-menu-pane") { shown ->
            if (shown == PageMenuPane.Site) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
                    PageSiteSettingsPane(browser, tab, page, state, back = { pane = PageMenuPane.Main }, dismiss = dismiss, note = feedback) { feedback = it }
                }
                return@AnimatedContent
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .semantics {
                            if (sheet.currentValue == SheetValue.PartiallyExpanded) {
                                expand("Expand") {
                                    scope.launch { sheet.expand() }
                                    true
                                }
                            } else if (sheet.currentValue == SheetValue.Expanded && sheet.hasPartiallyExpandedState) {
                                collapse("Collapse") {
                                    scope.launch { sheet.partialExpand() }
                                    true
                                }
                            }
                        }
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp)
                        .height(Bar.field)
                        .clip(CircleShape)
                        .background(scheme.surfaceContainerHigh)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BarIconButton(ArdiaSymbols.star, "Add to Bookmarks", {
                        browser.addBookmark(tab)
                        feedback = "Bookmark Saved"
                    }, enabled = !tab.isPrivate, width = 40.dp)
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { dismiss(browser::editAddress) }
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            feedback ?: shownHost(url),
                            style = MaterialType.bodyLarge,
                            color = if (feedback != null) scheme.primary else scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                    if (state.isLoading) {
                        BarIconButton(ArdiaSymbols.xmark, "Stop Loading", { page?.stop() }, width = 40.dp)
                    } else {
                        BarIconButton(ArdiaSymbols.arrowClockwise, "Reload", { dismiss { page?.reload() } }, width = 40.dp)
                    }
                }
                MenuBoxGrid(items = gridTiles, columns = 4)
            }
        }
    }
    if (sendPicker && sendTargets != null) {
        AlertDialog(
            onDismissRequest = { sendPicker = false },
            title = { Text("Send to Device") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sendTargets.devices.forEach { device ->
                        MenuRow(
                            if (device.kind == com.ardia.mobile.DeviceKind.MAC) ArdiaSymbols.laptopcomputer else ArdiaSymbols.iphone,
                            device.name,
                        ) {
                            sendPicker = false
                            dismiss { SendToDevice.send(browser, sendTargets.sync, sendTargets.app.scope, tab, url, state.title, device) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { sendPicker = false }) { Text("Close") } },
        )
    }
    if (askingTranslate) {
        AlertDialog(
            onDismissRequest = { askingTranslate = false },
            title = { Text(PageMenuWords.TRANSLATE_ASK) },
            text = { Text(PageMenuWords.TRANSLATE_WHY) },
            confirmButton = {
                TextButton(onClick = {
                    askingTranslate = false
                    translate()
                }) { Text(PageMenuWords.TRANSLATE_CONFIRM) }
            },
            dismissButton = { TextButton(onClick = { askingTranslate = false }) { Text(PageMenuWords.CANCEL) } },
        )
    }
}

private fun paneTransition(forward: Boolean, reduceMotion: Boolean): ContentTransform {
    val enter = fadeIn(BrowserMotion.fade.spec())
    val exit = fadeOut(BrowserMotion.fade.spec())
    if (reduceMotion) return enter togetherWith exit
    val direction = if (forward) 1 else -1
    return (slideInHorizontally(BrowserMotion.snap.spec()) { it * direction } + enter) togetherWith
        (slideOutHorizontally(BrowserMotion.snap.spec()) { -it * direction / 3 } + exit)
}

internal data class MenuBoxItem(
    val vector: ImageVector,
    val label: String,
    val enabled: Boolean = true,
    val accent: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
internal fun MenuBoxGrid(items: List<MenuBoxItem>, columns: Int = 4) {
    val rows = remember(items, columns) { items.chunked(columns) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowItems.forEach { item ->
                    MenuBoxTile(item = item, modifier = Modifier.weight(1f))
                }
                repeat(columns - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun MenuBoxTile(item: MenuBoxItem, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val container = when {
        !item.enabled -> scheme.surfaceContainerHigh.copy(alpha = 0.5f)
        item.accent -> scheme.primaryContainer
        else -> scheme.surfaceContainerHighest
    }
    val ink = when {
        !item.enabled -> scheme.onSurface.copy(alpha = 0.38f)
        item.accent -> scheme.onPrimaryContainer
        else -> scheme.onSurface
    }
    val iconInk = when {
        !item.enabled -> scheme.onSurfaceVariant.copy(alpha = 0.38f)
        item.accent -> scheme.onPrimaryContainer
        else -> scheme.onSurfaceVariant
    }
    Column(
        modifier = modifier
            .heightIn(min = 78.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(container)
            .clickable(enabled = item.enabled, onClick = item.onClick)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Symbol(item.vector, size = 22.dp, tint = iconInk)
        Text(
            item.label,
            style = MaterialType.labelMedium,
            color = ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun TonalAction(vector: ImageVector, label: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 72.dp),
        shape = Corners.field,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 10.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Symbol(vector, size = 22.dp)
            Text(label, style = MaterialType.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

class MenuGroupScope {
    val items = mutableListOf<@Composable () -> Unit>()
    fun item(content: @Composable () -> Unit) {
        items.add(content)
    }
}

@Composable
fun MenuGroup(content: MenuGroupScope.() -> Unit) {
    val items = MenuGroupScope().apply(content).items
    if (items.isEmpty()) return
    val fill = MaterialTheme.colorScheme.surfaceContainerHighest
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items.forEachIndexed { index, row ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(segmentShape(index, items.size))
                    .background(fill),
            ) {
                row()
            }
        }
    }
}

@Composable
fun MenuRow(vector: ImageVector, title: String, tint: Color = MaterialTheme.colorScheme.onSurface, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Symbol(vector, tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f))
        Text(title, style = MaterialType.bodyLarge, color = if (enabled) tint else tint.copy(alpha = 0.38f))
    }
}

@Composable
internal fun MenuSwitchRow(vector: ImageVector, title: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!on) }
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Symbol(vector, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, modifier = Modifier.weight(1f), style = MaterialType.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        Switch(checked = on, onCheckedChange = onChange)
    }
}

@Composable
internal fun ZoomRow(zoom: Double, onOut: () -> Unit, onIn: () -> Unit, onReset: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Symbol(ArdiaSymbols.textformatSize, tint = scheme.onSurfaceVariant)
        Text("Zoom", modifier = Modifier.weight(1f).padding(start = 8.dp), style = MaterialType.bodyLarge, color = scheme.onSurface)
        Row(
            Modifier.clip(CircleShape).background(scheme.surfaceContainerHigh).padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarIconButton(ArdiaSymbols.minus, "Zoom Out", onOut, enabled = PageZoom.previous(zoom) != null, size = 18.dp, width = 38.dp)
            TextButton(onClick = onReset) { Text("${(zoom * 100).toInt()}%", style = MaterialType.labelLarge) }
            BarIconButton(ArdiaSymbols.plus, "Zoom In", onIn, enabled = PageZoom.next(zoom) != null, size = 18.dp, width = 38.dp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkMenuSheet(browser: Browser, menu: LinkMenu) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val target = menu.target
    val link = when (target) {
        is PressTarget.Link -> target.url
        is PressTarget.Image -> target.linkUrl
    }
    val privately = menu.isPrivate
    val peekable = LinkPeek.peekableLink(target, menu.inPeek)
    ModalBottomSheet(onDismissRequest = browser::dismissLinkMenu, containerColor = scheme.surfaceContainerLow, contentWindowInsets = { sheetInsets() }) {
        Column(Modifier.fillMaxWidth().solidNavigationStrip(scheme.surfaceContainerLow).navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                (target as? PressTarget.Link)?.text?.takeIf { it.isNotBlank() } ?: link ?: target.url,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                style = MaterialType.titleSmall,
                color = scheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            MenuGroup {
                if (peekable != null) item { MenuRow(ArdiaSymbols.squareOnSquare, PeekWords.PEEK) { browser.peekLink(menu, peekable) } }
                if (link != null) {
                    item { MenuRow(ArdiaSymbols.plus, if (privately) "Open in New Incognito Tab" else "Open in New Tab") { browser.openLink(link, privately, background = true) } }
                    if (!privately) item { MenuRow(ArdiaSymbols.eyes, "Open in Incognito Tab") { browser.openLink(link, true, background = false) } }
                    item {
                        MenuRow(ArdiaSymbols.docOnDoc, "Copy Link") {
                            copyLink(context, link, privately)
                            browser.dismissLinkMenu()
                        }
                    }
                    item {
                        MenuRow(ArdiaSymbols.squareAndArrowUp, "Share Link") {
                            browser.dismissLinkMenu()
                            shareLink(context, link, null)
                        }
                    }
                    item {
                        MenuRow(ArdiaSymbols.arrowDownCircleFill, "Download Linked File") {
                            browser.dismissLinkMenu()
                            browser.pageOf(menu.tabId)?.download(link)
                        }
                    }
                }
                if (target is PressTarget.Image) {
                    item { MenuRow(ArdiaSymbols.globe, "Open Image in New Tab") { browser.openLink(target.url, privately, background = true) } }
                    item {
                        MenuRow(ArdiaSymbols.arrowDownCircleFill, "Download Image") {
                            browser.dismissLinkMenu()
                            browser.pageOf(menu.tabId)?.download(target.url)
                        }
                    }
                    item {
                        MenuRow(ArdiaSymbols.docOnDoc, "Copy Image Link") {
                            copyLink(context, target.url, privately)
                            browser.dismissLinkMenu()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PageRequestDialog(request: PageRequest, onChooseFiles: (PageRequest) -> Unit, isPrivate: Boolean) {
    val context = LocalContext.current
    val title = remember(request.id) { runCatching { request.title(context) }.getOrDefault(request.host) }
    when (val kind = request.kind) {
        is PageRequest.Kind.Alert -> AlertDialog(
            onDismissRequest = request::dismiss,
            title = { Text(title) },
            text = { Text(kind.message) },
            confirmButton = { TextButton(onClick = { request.answer(PageRequest.Answer.Accepted) }) { Text("OK") } },
        )
        is PageRequest.Kind.Confirm -> AlertDialog(
            onDismissRequest = request::dismiss,
            title = { Text(title) },
            text = { Text(kind.message) },
            confirmButton = { TextButton(onClick = { request.answer(PageRequest.Answer.Accepted) }) { Text("OK") } },
            dismissButton = { TextButton(onClick = request::dismiss) { Text("Cancel") } },
        )
        is PageRequest.Kind.Prompt -> {
            var text by remember(request.id) { mutableStateOf(kind.defaultText) }
            AlertDialog(
                onDismissRequest = request::dismiss,
                title = { Text(title) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (kind.message.isNotBlank()) Text(kind.message)
                        NoPersonalizedLearning(isPrivate) {
                            OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true)
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { request.answer(PageRequest.Answer.Text(text)) }) { Text("OK") } },
                dismissButton = { TextButton(onClick = request::dismiss) { Text("Cancel") } },
            )
        }
        is PageRequest.Kind.HttpAuthentication -> {
            var user by remember(request.id) { mutableStateOf("") }
            var password by remember(request.id) { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = request::dismiss,
                title = { Text(title) },
                text = {
                    NoPersonalizedLearning(isPrivate) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            runCatching { request.message(context) }.getOrNull()?.let { Text(it) }
                            OutlinedTextField(value = user, onValueChange = { user = it }, singleLine = true, label = { Text("Username") })
                            OutlinedTextField(value = password, onValueChange = { password = it }, singleLine = true, label = { Text("Password") }, visualTransformation = PasswordVisualTransformation())
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { request.answer(PageRequest.Answer.Credential(user, password)) }) { Text("Sign In") } },
                dismissButton = { TextButton(onClick = request::dismiss) { Text("Cancel") } },
            )
        }
        is PageRequest.Kind.Permission -> key(request.id) { SitePermissionPrompt(request, kind.permission, title) }
        is PageRequest.Kind.OpenExternal -> AlertDialog(
            onDismissRequest = request::dismiss,
            title = { Text(title) },
            confirmButton = { TextButton(onClick = { request.answer(PageRequest.Answer.Accepted) }) { Text("Open") } },
            dismissButton = { TextButton(onClick = request::dismiss) { Text("Cancel") } },
        )
        is PageRequest.Kind.FileChooser -> androidx.compose.runtime.LaunchedEffect(request.id) { onChooseFiles(request) }
    }
}
