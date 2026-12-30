package com.ardia.android.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.ardia.android.browse.SearchOrigin
import com.ardia.android.theme.LocalBarLook
import com.ardia.android.theme.LocalMaterialDesign
import com.ardia.android.theme.MaterialType
import com.ardia.design.ArdiaSymbols
import com.ardia.design.Corners
import com.ardia.design.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlin.math.abs

val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

fun tabCountLabel(count: Int): String = if (count > 99) "99+" else count.toString()

@Composable
fun BoxScope.BarPlace(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .align(Alignment.BottomCenter)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = Bar.edge, end = Bar.edge, bottom = Bar.inset)
            .widthIn(max = 640.dp)
            .fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter,
        content = content,
    )
}

@Composable
fun BarSurface(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    if (!LocalMaterialDesign.current) {
        Row(
            modifier = modifier.fillMaxWidth().height(Bar.height).padding(horizontal = Bar.pieceEdge),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Bar.pieceGap),
            content = content,
        )
        return
    }
    Surface(
        modifier = modifier.fillMaxWidth().height(Bar.height),
        shape = CircleShape,
        color = barFill(),
        shadowElevation = liftOf(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxHeight().padding(horizontal = Bar.pad),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Bar.gap),
            content = content,
        )
    }
}

@Composable
fun barFill(): Color = MaterialTheme.colorScheme.surfaceContainer.let { fill -> LocalBarLook.current.tint?.compositeOver(fill) ?: fill }

@Composable
fun barPiece(): Modifier =
    if (LocalMaterialDesign.current) {
        Modifier
    } else {
        Modifier
            .lifted(2.dp, CircleShape)
            .clip(CircleShape)
            .background(barFill())
    }

@Composable
fun barFieldFill(): Color = if (LocalMaterialDesign.current) MaterialTheme.colorScheme.surfaceContainerHigh else barFill()

@Composable
fun barFieldHeight(): Dp = if (LocalMaterialDesign.current) Bar.field else Bar.touchTarget

@Composable
fun barIconInk(): Color = MaterialTheme.colorScheme.onSurfaceVariant

@Composable
fun newTabPlate(): Modifier = LocalBarLook.current.plusTint?.let { Modifier.background(it, CircleShape) } ?: Modifier

@Composable
fun PageBarTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LocalBarLook.current.scheme ?: MaterialTheme.colorScheme, content = content)
}

@Composable
fun plusMenuFill(): Color = MenuDefaults.groupStandardContainerColor.let { fill -> LocalBarLook.current.menuTint?.compositeOver(fill) ?: fill }

@Composable
fun LoadWash(progress: Float, loading: Boolean, modifier: Modifier = Modifier) {
    val shown by animateFloatAsState(if (loading) progress.coerceIn(0.08f, 1f) else 0f, tween(if (loading) 250 else 350, easing = Emphasized), label = "wash")
    val tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    Box(modifier.drawBehind { if (shown > 0f) drawRect(tint, size = Size(size.width * shown, size.height)) })
}

data class PageBarModel(
    val host: String,
    val iconUrl: String?,
    val pageUrl: String?,
    val isPrivate: Boolean,
    val insecure: Boolean,
    val tabCount: Int,
    val progress: Float,
    val loading: Boolean,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PageBar(
    model: PageBarModel,
    recentTabs: List<Pair<String, String>>,
    onTabs: () -> Unit,
    onPickTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onCloseTab: () -> Unit,
    onAddress: () -> Unit,
    onMenu: () -> Unit,
    onStep: (Int) -> Unit,
    onBack: () -> Unit = {},
    onForward: () -> Unit = {},
    onCopyUrl: (() -> Unit)? = null,
    pull: DeckPull? = null,
    pager: TabSwipeController? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    var tabsMenu by remember { mutableStateOf(false) }
    var copiedFlash by remember { mutableStateOf(false) }
    val swipeAt = with(density) { 72.dp.toPx() }
    val copyCurrentUrl: () -> Unit = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (onCopyUrl != null) {
            onCopyUrl()
        } else {
            model.pageUrl?.takeIf { it.isNotBlank() }?.let { copyLink(context, it, model.isPrivate) }
        }
        copiedFlash = true
    }
    LaunchedEffect(copiedFlash) {
        if (copiedFlash) {
            delay(1500L)
            copiedFlash = false
        }
    }
    // Order: [Back] [Forward] [Search bar] [Tabs] [+ New Tab]  (separate) [3-dots corner button]
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(Bar.height)
            .pointerInput(pull) {
                detectVerticalDragGestures(
                    onDragStart = { pull?.begin() },
                    onVerticalDrag = { _, amount -> pull?.by(-amount) },
                    onDragEnd = { pull?.end() },
                    onDragCancel = { pull?.cancel() },
                )
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val mainContent: @Composable RowScope.() -> Unit = {
            BarIconButton(
                vector = ArdiaSymbols.chevronLeft,
                label = "Back",
                onClick = onBack,
                enabled = model.canGoBack,
                size = 18.dp,
                width = 32.dp,
            )
            BarIconButton(
                vector = ArdiaSymbols.chevronRight,
                label = "Forward",
                onClick = onForward,
                enabled = model.canGoForward,
                size = 18.dp,
                width = 32.dp,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(barFieldHeight())
                    .searchAnchor(SearchOrigin.Page)
                    .then(if (LocalMaterialDesign.current) Modifier else barPiece())
                    .clip(CircleShape)
                    .background(barFieldFill())
                    .then(
                        if (pager != null) {
                            Modifier.tabSwipeGesture(pager, onStep, pull)
                        } else {
                            Modifier.pointerInput(Unit) {
                                var travelled = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { travelled = 0f },
                                    onDragEnd = {
                                        if (abs(travelled) > swipeAt) {
                                            onStep(if (travelled < 0) 1 else -1)
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        travelled = 0f
                                    },
                                    onDragCancel = { travelled = 0f },
                                    onHorizontalDrag = { change, amount ->
                                        change.consume()
                                        travelled += amount
                                    },
                                )
                            }
                        },
                    )
                    .combinedClickable(
                        onClick = onAddress,
                        onLongClick = copyCurrentUrl,
                    )
                    .semantics { contentDescription = "Address, ${model.host}. Hold to copy URL." },
            ) {
                LoadWash(model.progress, model.loading, Modifier.matchParentSize())
                if (!LocalMaterialDesign.current) {
                    CenteredAddress(model, copiedFlash)
                    return@Box
                }
                Row(
                    modifier = Modifier.fillMaxHeight().padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (copiedFlash) {
                        Symbol(ArdiaSymbols.docOnDoc, size = 16.dp, tint = scheme.primary)
                        Text(
                            "URL Copied",
                            modifier = Modifier.weight(1f),
                            style = MaterialType.labelLarge,
                            color = scheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        AddressGlyph(model, size = 16.dp)
                        Text(
                            model.host,
                            modifier = Modifier.weight(1f),
                            style = MaterialType.bodyMedium,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Box {
                Box(
                    modifier = Modifier
                        .size(width = 34.dp, height = Bar.touchTarget)
                        .then(if (LocalMaterialDesign.current) Modifier else barPiece())
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTabs()
                            },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                tabsMenu = true
                            },
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = false, radius = 18.dp),
                        )
                        .semantics { contentDescription = "Tabs, ${model.tabCount} ${if (model.tabCount == 1) "tab" else "tabs"}" },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 19.dp, minHeight = 19.dp)
                            .height(19.dp)
                            .border(1.8.dp, scheme.onSurfaceVariant, Corners.control)
                            .padding(horizontal = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(tabCountLabel(model.tabCount), style = MaterialType.labelSmall, color = scheme.onSurfaceVariant)
                    }
                }
                ExpressiveMenu(expanded = tabsMenu, onDismissRequest = { tabsMenu = false }) {
                    recentTabs.forEach { (id, title) ->
                        menuItem(text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }, onClick = {
                            tabsMenu = false
                            onPickTab(id)
                        })
                    }
                    if (recentTabs.isNotEmpty()) nextGroup()
                    menuItem(text = { Text(if (model.isPrivate) "New Incognito Tab" else "New Tab") }, leadingIcon = { Symbol(ArdiaSymbols.plus) }, onClick = {
                        tabsMenu = false
                        onNewTab()
                    })
                    menuItem(text = { Text("Close Tab") }, leadingIcon = { Symbol(ArdiaSymbols.xmark) }, onClick = {
                        tabsMenu = false
                        onCloseTab()
                    })
                }
            }
            BarIconButton(
                vector = ArdiaSymbols.plus,
                label = if (model.isPrivate) "New Incognito Tab" else "New Tab",
                onClick = onNewTab,
                size = 20.dp,
                width = 32.dp,
                modifier = if (LocalMaterialDesign.current) newTabPlate() else barPiece().then(newTabPlate()),
            )
        }

        if (!LocalMaterialDesign.current) {
            Row(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                content = mainContent,
            )
        } else {
            Surface(
                modifier = Modifier.weight(1f).height(Bar.height),
                shape = CircleShape,
                color = barFill(),
                shadowElevation = liftOf(2.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxHeight().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    content = mainContent,
                )
            }
        }

        // Separate 3-dots menu button in the bottom-right corner
        Surface(
            modifier = Modifier.size(width = 44.dp, height = Bar.height),
            shape = CircleShape,
            color = barFill(),
            shadowElevation = liftOf(2.dp),
            border = flatEdge(),
        ) {
            Box(contentAlignment = Alignment.Center) {
                BarIconButton(
                    vector = ArdiaSymbols.ellipsis,
                    label = "Page Menu",
                    onClick = onMenu,
                    size = 20.dp,
                    modifier = Modifier.rotate(90f),
                    width = 44.dp,
                )
            }
        }
    }
}

@Composable
private fun CenteredAddress(model: PageBarModel, copiedFlash: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxHeight().padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (copiedFlash) {
            Symbol(ArdiaSymbols.docOnDoc, size = 16.dp, tint = scheme.primary)
            Text(
                "URL Copied",
                style = MaterialType.labelLarge,
                color = scheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            if (model.isPrivate || model.insecure) {
                AddressGlyph(model, size = 16.dp)
            } else {
                Symbol(ArdiaSymbols.magnifyingglass, size = 16.dp, tint = barIconInk())
            }
            Text(
                model.host,
                modifier = Modifier.weight(1f, fill = false),
                style = MaterialType.bodyMedium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun AddressGlyph(model: PageBarModel, size: androidx.compose.ui.unit.Dp = Bar.fieldIcon) {
    val scheme = MaterialTheme.colorScheme
    when {
        model.isPrivate -> IncognitoMark(size + 4.dp, scheme.onSurfaceVariant)
        model.insecure -> Symbol(ArdiaSymbols.lockOpenFill, size = size, tint = scheme.error)
        model.pageUrl != null -> Favicon(model.iconUrl, model.pageUrl, size, isPrivate = model.isPrivate)
        else -> Symbol(ArdiaSymbols.magnifyingglass, tint = scheme.onSurfaceVariant)
    }
}

@Composable
fun BarPill(
    model: PageBarModel,
    onExpand: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    onStep: ((Int) -> Unit)? = null,
    pager: TabSwipeController? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = modifier.height(Bar.pillHeight).widthIn(max = Bar.pillMaxWidth),
        shape = CircleShape,
        color = barFill(),
        shadowElevation = liftOf(2.dp),
        border = flatEdge(),
    ) {
        Box(
            Modifier
                .then(if (pager != null && onStep != null) Modifier.tabSwipeGesture(pager, onStep) else Modifier)
                .combinedClickableCompat(onClick = onExpand, onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onMenu()
                })
                .semantics { contentDescription = "Show Toolbar, ${model.host}" },
        ) {
            LoadWash(model.progress, model.loading, Modifier.matchParentSize())
            Row(
                modifier = Modifier.fillMaxHeight().padding(horizontal = Bar.pillSideInset),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AddressGlyph(model, Bar.pillIcon)
                Text(model.host, style = MaterialType.labelLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.combinedClickableCompat(onClick: () -> Unit, onLongClick: (() -> Unit)? = null): Modifier =
    this.combinedClickable(onClick = onClick, onLongClick = onLongClick)

internal fun foldingBarHeight(expanded: Int, folded: Int, progress: Float): Int =
    lerp(expanded, folded, progress.coerceIn(0f, 1f))

@Composable
fun FoldingPageBar(
    playerRoom: Dp,
    collapsed: Boolean,
    model: PageBarModel,
    bar: @Composable (Modifier) -> Unit,
    onExpand: () -> Unit,
    onMenu: () -> Unit,
    beside: @Composable () -> Unit = {},
    onStep: ((Int) -> Unit)? = null,
    pager: TabSwipeController? = null,
) {
    val reduceMotion = LocalReduceMotion.current
    val motion = if (reduceMotion) BrowserMotion.fade else BrowserMotion.reveal
    val fold = animateFloatAsState(if (collapsed) 1f else 0f, motion.spec(), label = "fold")
    val showBar by remember(fold) { derivedStateOf { fold.value < 1f } }
    val showPill by remember(fold) { derivedStateOf { fold.value > 0f } }
    val pillInFront by remember(fold) { derivedStateOf { fold.value >= 0.5f } }
    val foreground = Modifier.zIndex(1f)
    val background = Modifier.clearAndSetSemantics {}
    val pillScale = Bar.pillHeight / Bar.height
    Box(
        modifier = Modifier.layout { measurable, constraints ->
            val child = measurable.measure(constraints)
            val height = constraints.constrainHeight(
                foldingBarHeight(Bar.height.roundToPx() + playerRoom.roundToPx(), Bar.pillHeight.roundToPx(), fold.value),
            )
            layout(child.width, height) { child.place(0, height - child.height) }
        },
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (showBar) {
            bar(
                (if (pillInFront) background else foreground).graphicsLayer {
                    val scale = if (reduceMotion) 1f else lerp(1f, pillScale, fold.value)
                    scaleX = scale
                    scaleY = scale
                    alpha = 1f - fold.value
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                },
            )
        }
        if (showPill) {
            Row(
                modifier = (if (pillInFront) foreground else background).graphicsLayer {
                    val scale = if (reduceMotion) 1f else lerp(1f / pillScale, 1f, fold.value)
                    scaleX = scale
                    scaleY = scale
                    alpha = fold.value
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarPill(model, onExpand, onMenu, Modifier.weight(1f, fill = false), onStep = onStep, pager = pager)
                beside()
            }
        }
    }
}

@Composable
fun DeckBar(
    incognito: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    privateCount: Int,
    canReopen: Boolean,
    onIncognito: () -> Unit,
    onCloseIncognito: () -> Unit,
    onNewTab: () -> Unit,
    onNewRegularTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onReopen: () -> Unit,
    onCloseAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    var incognitoMenu by remember { mutableStateOf(false) }
    var plusMenu by remember { mutableStateOf(false) }
    val barLook = LocalBarLook.current
    BarSurface(modifier) {
        Box {
            Box(
                Modifier
                    .size(Bar.touchTarget)
                    .then(barPiece())
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = onIncognito,
                        onLongClick = if (privateCount > 0) ({
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            incognitoMenu = true
                        }) else null,
                    )
                    .semantics { contentDescription = "Incognito, ${if (incognito) "On" else "Off"}" },
                contentAlignment = Alignment.Center,
            ) {
                IncognitoMark(Bar.icon, if (incognito) scheme.primary else scheme.onSurfaceVariant)
            }
            ExpressiveMenu(expanded = incognitoMenu, onDismissRequest = { incognitoMenu = false }) {
                menuItem(text = { Text("Close Incognito Tabs", color = scheme.error) }, leadingIcon = { Symbol(ArdiaSymbols.xmark, tint = scheme.error) }, onClick = {
                    incognitoMenu = false
                    onCloseIncognito()
                })
            }
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .height(barFieldHeight())
                .then(barPiece())
                .clip(CircleShape)
                .background(barFieldFill())
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Symbol(ArdiaSymbols.magnifyingglass, tint = scheme.onSurfaceVariant)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) Text("Search Tabs", style = MaterialType.bodyLarge, color = scheme.onSurfaceVariant, maxLines = 1)
                NoPersonalizedLearning(incognito) {
                    BasicTextField(
                        value = query,
                        onValueChange = onQuery,
                        singleLine = true,
                        textStyle = MaterialType.bodyLarge.copy(color = scheme.onSurface),
                        cursorBrush = SolidColor(scheme.secondary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { }),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = fieldLabel("Search Tabs"),
                    )
                }
            }
            if (query.isNotEmpty()) BarIconButton(ArdiaSymbols.xmark, "Clear Text", { onQuery("") }, width = 40.dp)
        }
        Box {
            Box(
                Modifier
                    .size(Bar.touchTarget)
                    .searchAnchor(SearchOrigin.Deck)
                    .then(barPiece())
                    .clip(CircleShape)
                    .then(barLook.plusTint?.let { Modifier.background(it) } ?: Modifier)
                    .combinedClickable(onClick = onNewTab, onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        plusMenu = true
                    })
                    .semantics { contentDescription = if (incognito) "New Incognito Tab" else "New Tab" },
                contentAlignment = Alignment.Center,
            ) {
                Symbol(ArdiaSymbols.plus, tint = scheme.onSurfaceVariant)
            }
            ExpressiveMenu(
                expanded = plusMenu,
                onDismissRequest = { plusMenu = false },
                containerColor = plusMenuFill(),
            ) {
                if (incognito) {
                    menuItem(text = { Text("New Tab") }, leadingIcon = { Symbol(ArdiaSymbols.plus) }, onClick = { plusMenu = false; onNewRegularTab() })
                } else {
                    menuItem(text = { Text("New Incognito Tab") }, leadingIcon = { Symbol(ArdiaSymbols.eyes) }, onClick = { plusMenu = false; onNewIncognitoTab() })
                }
                if (canReopen && !incognito) menuItem(text = { Text("Reopen Closed Tab") }, leadingIcon = { Symbol(ArdiaSymbols.arrowUturnBackward) }, onClick = { plusMenu = false; onReopen() })
                menuItem(text = { Text(if (incognito) "Close All Incognito Tabs" else "Close All Tabs", color = scheme.error) }, leadingIcon = { Symbol(ArdiaSymbols.xmark, tint = scheme.error) }, onClick = { plusMenu = false; onCloseAll() })
            }
        }
    }
}
