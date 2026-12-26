package com.sanobld.suite.files.ui

import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import com.sanobld.suite.files.playerHasSkip
import com.sanobld.suite.files.isAnimated
import com.sanobld.suite.files.AnimatedPicture
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sanobld.suite.core.IoDispatcher
import com.sanobld.suite.core.tx
import com.sanobld.suite.files.Files
import com.sanobld.suite.files.Immersive
import com.sanobld.suite.files.MediaPlayer
import com.sanobld.suite.files.PdfFile
import com.sanobld.suite.files.canPlay
import com.sanobld.suite.files.canPrint
import com.sanobld.suite.files.canSetAs
import com.sanobld.suite.files.canShare
import com.sanobld.suite.files.data.Documents
import com.sanobld.suite.files.data.Entry
import com.sanobld.suite.files.data.Kind
import com.sanobld.suite.files.data.canExtract
import com.sanobld.suite.files.leave
import com.sanobld.suite.files.openPdf
import com.sanobld.suite.files.openWith
import com.sanobld.suite.files.printPdf
import com.sanobld.suite.files.setAs
import com.sanobld.suite.files.shareFiles
import com.sanobld.suite.ui.components.EmptyState
import com.sanobld.suite.ui.components.M3LabelButton
import com.sanobld.suite.ui.components.M3Overlay
import com.sanobld.suite.ui.navigation.NavController
import com.sanobld.suite.ui.navigation.PlatformBackHandler
import com.sanobld.suite.ui.theme.LocalNoAnimations
import com.sanobld.suite.ui.theme.LocalPageActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where a file comes from: another app closes back to it, and a copy cannot be changed. */
class From(val external: Boolean = false, val copy: Boolean = false)

private val inApp = From()

private fun close(nav: NavController, from: From) {
    if (from.external) leave()
    nav.pop()
}

// The "viewer:" keys rise from the bottom like the players of the suite
fun openViewer(nav: NavController, e: Entry, all: List<Entry>, from: From = inApp) {
    nav.push("viewer:${e.path}") { ImagePage(it, e, all.ifEmpty { listOf(e) }, from) }
}

fun openPdfViewer(nav: NavController, e: Entry, from: From = inApp) {
    nav.push("viewer:${e.path}") { PdfPage(it, e, from) }
}

fun openPlayer(nav: NavController, e: Entry, all: List<Entry>, from: From = inApp) {
    nav.push("viewer:${e.path}") { PlayerPage(it, e, all.ifEmpty { listOf(e) }, from) }
}

/** A file asked for by another app: shown here when this app can, else handed back to the system. */
fun openShown(explorer: com.sanobld.suite.files.Explorer, nav: NavController, e: Entry, from: From) {
    when {
        e.kind == Kind.Image -> openViewer(nav, e, listOf(e), from)
        e.extension == "pdf" -> openPdfViewer(nav, e, from)
        (e.kind == Kind.Video || e.kind == Kind.Audio) && canPlay -> openPlayer(nav, e, listOf(e), from)
        Documents.reads(e.name) -> openDocument(nav, e, from)
        e.kind == Kind.Text && e.size <= 2_000_000 -> openText(nav, e, from.copy)
        canExtract(e.name) -> openArchive(nav, e)
        else -> {
            explorer.open(explorer.engine.parent(e.path) ?: return)
            explorer.selection = setOf(e.path)
            if (!openWith(e.path)) M3Overlay.toast(tx("files_no_app"))
        }
    }
}

// ── The frame around what is watched ─────────────────────────────────────────

/**
 * Black, edge to edge. The name and the buttons fade in and out on a tap, along with the bars of the system, so that
 * nothing covers the content.
 */
@Composable
private fun ViewerFrame(
    title: String,
    chrome: Boolean,
    onClose: () -> Unit,
    actions: List<Glued>,
    content: @Composable BoxScope.() -> Unit,
) {
    val active = LocalPageActive.current
    if (active) Immersive(hidden = !chrome)
    val fade = if (LocalNoAnimations.current) 0 else 200
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        content()
        AnimatedVisibility(chrome, Modifier.align(Alignment.TopCenter), enter = fadeIn(tween(fade)), exit = fadeOut(tween(fade))) {
            Column(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GluedBar(listOf(Glued(Icons.AutoMirrored.Rounded.ArrowBack, tx("nav_back"), run = onClose)) + actions)
                if (title.isNotEmpty()) Text(title, Modifier.padding(horizontal = 4.dp), color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            }
        }
    }
}

/** Share, delete, and the rest in a menu: the same three on every viewer. The dialogs they open come with them. */
@Composable
private fun fileActions(e: Entry, from: From, onDeleted: (() -> Unit)?, onInfo: () -> Unit, extra: List<MenuAction> = emptyList()): List<Glued> {
    val explorer = Files.explorer
    var delete by remember(e.path) { mutableStateOf(false) }
    val noApp = tx("files_no_app")
    if (delete) {
        ConfirmDialog(tx("files_delete"), tx("files_trash_ask", mapOf("name" to e.name)), tx("files_delete"), onDismiss = { delete = false }) {
            explorer.trash(listOf(e.path))
            onDeleted?.invoke()
        }
    }
    val words = listOf(tx("files_open_with"), tx("files_details"))
    return listOfNotNull(
        if (canShare) Glued(Icons.Rounded.Share, tx("files_share")) { if (!shareFiles(listOf(e.path))) M3Overlay.toast(noApp) } else null,
        if (!from.copy && onDeleted != null) Glued(Icons.Rounded.Delete, tx("files_delete")) { delete = true } else null,
        Glued(
            Icons.Rounded.MoreVert, tx("files_more"),
            menu = extra + listOf(
                MenuAction(words[0], Icons.AutoMirrored.Rounded.OpenInNew) { if (!openWith(e.path)) M3Overlay.toast(noApp) },
                MenuAction(words[1], Icons.Rounded.Info) { onInfo() },
            ),
        ),
    )
}

// ── Pictures ─────────────────────────────────────────────────────────────────

/** Swipe for the next one, pinch or double tap to zoom, tap to hide everything else. */
@Composable
private fun ImagePage(nav: NavController, first: Entry, all: List<Entry>, from: From) {
    val explorer = Files.explorer
    var images by remember { mutableStateOf(all) }
    val pager = rememberPagerState(all.indexOfFirst { it.path == first.path }.coerceAtLeast(0)) { images.size }
    val current = images.getOrNull(pager.currentPage) ?: return
    var zoomed by remember(pager.currentPage) { mutableStateOf(false) }
    var chrome by remember { mutableStateOf(true) }
    // Turned on screen only: the file is left as it is
    var turns by remember(current.path) { mutableStateOf(0) }
    // As in the photo apps of phones: up for what is known about the picture, down to close it
    var info by remember { mutableStateOf(false) }
    var pull by remember(current.path) { mutableStateOf(0f) }
    val far = with(LocalDensity.current) { 110.dp.toPx() }
    PlatformBackHandler(from.external && LocalPageActive.current) { close(nav, from) }
    val words = listOf(tx("files_rotate"), tx("files_set_as"))
    val actions = listOf(Glued(Icons.Rounded.RotateRight, words[0]) { turns++ }) + fileActions(
        current, from,
        onDeleted = { if (images.size == 1) close(nav, from) else images = images - current },
        onInfo = { info = true },
        extra = if (canSetAs) listOf(MenuAction(words[1], Icons.Rounded.Wallpaper) { setAs(current.path) }) else emptyList(),
    )
    ViewerFrame(current.name, chrome, { close(nav, from) }, actions) {
        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !zoomed, key = { images.getOrNull(it)?.path ?: it }) { index ->
            val e = images.getOrNull(index) ?: return@HorizontalPager
            val picture = rememberPicture(e.path, Kind.Image, e.modified, 2560)
            var scale by remember(e.path) { mutableStateOf(1f) }
            var shift by remember(e.path) { mutableStateOf(Offset.Zero) }
            val transform = rememberTransformableState { zoom, pan, _ ->
                scale = (scale * zoom).coerceIn(1f, 8f)
                shift = if (scale == 1f) Offset.Zero else shift + pan
                zoomed = scale > 1f
            }
            BoxWithConstraints(
                Modifier.fillMaxSize()
                    .swipe(
                        vertical = true, enabled = scale == 1f,
                        onDrag = { pull = it.coerceAtLeast(0f) },
                        onEnd = { moved ->
                            when {
                                moved > far -> close(nav, from)
                                moved < -far / 2 -> info = true
                            }
                            if (moved <= far) pull = 0f
                        },
                    )
                    // The picture follows the finger and shrinks on its way out
                    .graphicsLayer {
                        val part = (pull / size.height).coerceIn(0f, 1f)
                        translationY = pull
                        scaleX = 1f - part * 0.4f
                        scaleY = 1f - part * 0.4f
                        alpha = 1f - part
                    }
                    .pointerInput(e.path) {
                        detectTapGestures(
                            onTap = { chrome = !chrome },
                            onDoubleTap = {
                                scale = if (scale > 1f) 1f else 3f
                                shift = Offset.Zero
                                zoomed = scale > 1f
                            },
                        )
                    }
                    .transformable(transform, canPan = { scale > 1f }),
                contentAlignment = Alignment.Center,
            ) {
                val angle = if (e.path == current.path) turns * 90f else 0f
                // A picture on its side has to fit the other way round
                val fit = if (picture != null && angle % 180f != 0f) {
                    val w = constraints.maxWidth.toFloat()
                    val h = constraints.maxHeight.toFloat()
                    val drawn = minOf(w / picture.width, h / picture.height)
                    minOf(w / (picture.height * drawn), h / (picture.width * drawn))
                } else 1f
                val moving = remember(e.path) { isAnimated(e.path) }
                if (moving) AnimatedPicture(e.path, Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = shift.x; translationY = shift.y })
                else if (picture == null) Loading() else Image(
                    picture, e.name,
                    Modifier.fillMaxSize().graphicsLayer {
                        scaleX = scale * fit; scaleY = scale * fit; translationX = shift.x; translationY = shift.y; rotationZ = angle
                    },
                    contentScale = ContentScale.Fit,
                )
            }
        }
        UndoBar(explorer, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
    if (info) InfoSheet(current) { info = false }
    if (LocalPageActive.current) WorkHost(explorer)
}

// ── PDF ──────────────────────────────────────────────────────────────────────

@Composable
private fun PdfPage(nav: NavController, e: Entry, from: From) {
    val explorer = Files.explorer
    var failed by remember(e.path) { mutableStateOf(false) }
    var pdf by remember(e.path) { mutableStateOf<PdfFile?>(null) }
    LaunchedEffect(e.path) {
        val opened = withContext(IoDispatcher) { openPdf(e.path) }
        if (opened == null || opened.count == 0) failed = true else pdf = opened
    }
    DisposableEffect(e.path) { onDispose { pdf?.close() } }

    var chrome by remember { mutableStateOf(true) }
    var zoom by remember { mutableStateOf(1f) }
    var info by remember { mutableStateOf(false) }
    // A long file is opened again where it was left, as PDF readers do
    val list = rememberLazyListState(remember(e.path) { explorer.pageLeftAt(e.path) })
    val across = rememberScrollState()
    val scope = rememberCoroutineScope()
    val count = pdf?.count ?: 0
    val page by remember { derivedStateOf { list.firstVisibleItemIndex } }
    LaunchedEffect(e.path, page, count) { if (count > 1) explorer.leavePageAt(e.path, page) }
    PlatformBackHandler(from.external && LocalPageActive.current) { close(nav, from) }
    val printWord = tx("files_print")
    val actions = fileActions(
        e, from, onDeleted = { close(nav, from) }, onInfo = { info = true },
        extra = if (canPrint && !failed) listOf(MenuAction(printWord, Icons.Rounded.Print) { printPdf(e.path) }) else emptyList(),
    )
    ViewerFrame(e.name, chrome || failed, { close(nav, from) }, actions) {
        val file = pdf
        when {
            failed -> Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                androidx.compose.material3.Icon(Icons.Rounded.Lock, null, tint = Color.White)
                Text(tx("files_cannot_show"), Modifier.padding(16.dp), color = Color.White, style = MaterialTheme.typography.titleMedium)
                M3LabelButton(tx("files_open_with"), { openWith(e.path) })
            }
            file == null -> Loading()
            else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                val width = maxWidth * zoom
                val pixels = with(LocalDensity.current) { (maxWidth.toPx() * zoom.coerceAtMost(3f)).toInt().coerceIn(200, 3200) }
                // Redrawn sharper once the fingers have stopped, not at every step of the pinch
                var drawn by remember { mutableStateOf(pixels) }
                LaunchedEffect(pixels) { kotlinx.coroutines.delay(150); drawn = pixels }
                val current by rememberUpdatedState(zoom)
                Box(
                    Modifier.fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { chrome = !chrome }, onDoubleTap = { zoom = if (current > 1f) 1f else 2.5f })
                        }
                        // Two fingers zoom; one finger is left to the scrolling under it
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                    if (event.changes.count { it.pressed } >= 2) {
                                        zoom = (zoom * event.calculateZoom()).coerceIn(1f, 5f)
                                        val pan = event.calculatePan()
                                        list.dispatchRawDelta(-pan.y)
                                        across.dispatchRawDelta(-pan.x)
                                        event.changes.forEach { it.consume() }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        }
                        .horizontalScroll(across),
                ) {
                    LazyColumn(Modifier.width(width).fillMaxHeight(), list, contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(file.count, key = { it }) { index ->
                            val ratio by produceState(1.414f, file, index) { value = withContext(IoDispatcher) { file.ratio(index) } }
                            val picture by produceState<ImageBitmap?>(null, file, index, drawn) {
                                withContext(IoDispatcher) { file.render(index, drawn) }?.let { value = it }
                            }
                            Box(Modifier.fillMaxWidth().aspectRatio(1f / ratio).background(Color.White), contentAlignment = Alignment.Center) {
                                val shown = picture
                                if (shown == null) Loading() else Image(shown, tx("files_page", mapOf("page" to "${index + 1}")), Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                            }
                        }
                    }
                }
            }
        }
        // Where we are, and a way to jump far in a long file
        if (count > 1) {
            AnimatedVisibility(chrome, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp), enter = fadeIn(), exit = fadeOut()) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)) {
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("\u2068${page + 1} / $count\u2069", style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = page.toFloat(),
                            onValueChange = { v -> scope.launch { list.scrollToItem(v.toInt().coerceIn(0, count - 1)) } },
                            valueRange = 0f..(count - 1).toFloat(),
                            modifier = Modifier.width(200.dp),
                        )
                    }
                }
            }
        }
        UndoBar(explorer, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
    if (info) InfoSheet(e) { info = false }
    if (LocalPageActive.current) WorkHost(explorer)
}

// ── Video and music ──────────────────────────────────────────────────────────

@Composable
private fun PlayerPage(nav: NavController, first: Entry, all: List<Entry>, from: From) {
    val explorer = Files.explorer
    var files by remember { mutableStateOf(all) }
    var index by remember { mutableStateOf(all.indexOfFirst { it.path == first.path }.coerceAtLeast(0)) }
    val e = files.getOrNull(index) ?: return
    var chrome by remember { mutableStateOf(true) }
    var info by remember { mutableStateOf(false) }
    val audio = e.kind == Kind.Audio
    PlatformBackHandler(from.external && LocalPageActive.current) { close(nav, from) }
    val words = listOf(tx("files_previous"), tx("files_next"))
    val previous: (() -> Unit)? = if (index > 0) ({ index-- }) else null
    val next: (() -> Unit)? = if (index < files.lastIndex) ({ index++ }) else null
    val skip = if (files.size > 1 && !playerHasSkip) listOf(
        Glued(Icons.Rounded.SkipPrevious, words[0], previous != null) { index-- },
        Glued(Icons.Rounded.SkipNext, words[1], next != null) { index++ },
    ) else emptyList()
    val actions = skip + fileActions(e, from, onInfo = { info = true }, onDeleted = {
        if (files.size == 1) close(nav, from) else {
            files = files - e
            index = index.coerceAtMost(files.lastIndex)
        }
    })
    ViewerFrame(if (audio) "" else e.name, chrome || audio, { close(nav, from) }, actions) {
        // Covered by another page: the player is let go, and the sound stops
        if (LocalPageActive.current) key(e.path) {
            MediaPlayer(e.path, audio, chrome, { chrome = !chrome }, Modifier.fillMaxSize(), previous.takeIf { files.size > 1 }, next.takeIf { files.size > 1 }, { close(nav, from) })
        }
        UndoBar(explorer, Modifier.align(Alignment.TopCenter).statusBarsPadding())
    }
    if (info) InfoSheet(e) { info = false }
    if (LocalPageActive.current) WorkHost(explorer)
}
