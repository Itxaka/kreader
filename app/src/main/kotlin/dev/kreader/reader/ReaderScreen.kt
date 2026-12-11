package dev.kreader.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.kreader.data.BookEntity
import dev.kreader.data.ProgressDisplay
import dev.kreader.data.ReaderPrefs
import dev.kreader.data.TopLabel
import dev.kreader.ui.Ink
import dev.kreader.ui.InkDim
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ReaderScreen(
    bookId: Long,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onNext: (BookEntity) -> Unit,
    vm: ReaderViewModel = viewModel(key = "reader-$bookId", factory = dev.kreader.ui.readerFactory(bookId)),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val rtl by vm.rtl.collectAsStateWithLifecycle()
    ImmersiveWhileReading()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when (val s = state) {
            ReaderState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            is ReaderState.Error -> {
                Text(s.message, color = Ink, modifier = Modifier.align(Alignment.Center))
                TextButton(onBack, Modifier.align(Alignment.BottomCenter).padding(32.dp)) { Text("Back") }
            }
            is ReaderState.Ready -> Pages(s, prefs, rtl, vm::setRtl, vm::save, onBack, onSettings, onNext)
        }
    }
}

/** Cover on its own, then pairs: (1,2), (3,4)... Returns how many pager pages a book of [count] pages takes. */
internal fun spreadCount(count: Int, spread: Boolean) = if (spread) count / 2 + 1 else count

internal fun spreadOf(page: Int, spread: Boolean) = if (!spread || page == 0) page else (page + 1) / 2

/** The book pages shown on pager page [index], lowest first. */
internal fun spreadPages(index: Int, count: Int, spread: Boolean): List<Int> = when {
    !spread -> listOf(index)
    index == 0 -> listOf(0)
    else -> listOfNotNull(2 * index - 1, (2 * index).takeIf { it < count })
}

@Composable
private fun Pages(
    s: ReaderState.Ready,
    prefs: ReaderPrefs,
    rtl: Boolean,
    onRtl: (Boolean) -> Unit,
    save: (Int) -> Unit,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onNext: (BookEntity) -> Unit,
) {
    // Two pages side by side when the phone is on its side. The pager is rebuilt on a switch, keeping the place.
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val spread = prefs.spreads && config.screenWidthDp > config.screenHeightDp && s.source.count > 1
    var page by remember { mutableIntStateOf(s.startPage) }
    androidx.compose.runtime.key(spread) {
        PagesBody(s, prefs, rtl, onRtl, spread, page, { first, last -> page = first; save(last) }, onBack, onSettings, onNext)
    }
}

@Composable
private fun PagesBody(
    s: ReaderState.Ready,
    prefs: ReaderPrefs,
    rtl: Boolean,
    onRtl: (Boolean) -> Unit,
    spread: Boolean,
    startPage: Int,
    // The first page on screen (where a rotation picks up) and the last (what counts as read).
    save: (first: Int, last: Int) -> Unit,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onNext: (BookEntity) -> Unit,
) {
    val total = spreadCount(s.source.count, spread)
    val pager = rememberPagerState(initialPage = spreadOf(startPage, spread)) { total }
    val scope = rememberCoroutineScope()
    var overlay by remember { mutableStateOf(false) }
    var zoomed by remember { mutableStateOf(false) }

    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { val ps = spreadPages(it, s.source.count, spread); save(ps.first(), ps.last()) } }
    DisposableEffect(prefs.volumeKeys, total) {
        if (prefs.volumeKeys) {
            dev.kreader.ReaderKeys.handler = { forward ->
                scope.launch { pager.animateScrollToPage((pager.currentPage + if (forward) 1 else -1).coerceIn(0, total - 1)) }
                true
            }
        }
        onDispose { dev.kreader.ReaderKeys.handler = null }
    }
    LaunchedEffect(overlay, rtl) { if (overlay) { delay(4_000); overlay = false } }
    // Warm the next page so a turn is instant.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // A spread shows two pages, each gets half the width.
        val widthPx = with(LocalDensity.current) { maxWidth.roundToPx() } / (if (spread) 2 else 1)
        LaunchedEffect(pager.currentPage) {
            if (pager.currentPage + 1 < total) spreadPages(pager.currentPage + 1, s.source.count, spread).forEach { s.source.load(it, widthPx) }
        }

        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !zoomed, beyondViewportPageCount = 1, reverseLayout = rtl) { page ->
            ZoomablePage(
                source = s.source,
                // On a spread the lower page is on the left, or on the right when reading right to left.
                indices = spreadPages(page, s.source.count, spread).let { if (spread && rtl) it.reversed() else it },
                widthPx = widthPx,
                isCurrent = pager.currentPage == page,
                onZoom = { zoomed = it },
                onTap = { at, size ->
                    when {
                        at.y < size.height * 0.12f -> overlay = !overlay
                        // Left third goes back and right third goes forward, swapped when the book reads right to left.
                        at.x < size.width / 3f -> scope.launch {
                            val to = if (rtl) pager.currentPage + 1 else pager.currentPage - 1
                            pager.animateScrollToPage(to.coerceIn(0, total - 1))
                        }
                        at.x > size.width * 2f / 3f -> scope.launch {
                            val to = if (rtl) pager.currentPage - 1 else pager.currentPage + 1
                            pager.animateScrollToPage(to.coerceIn(0, total - 1))
                        }
                        else -> overlay = !overlay
                    }
                },
            )
        }
    }

    AnimatedVisibility(overlay, Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().background(Color(0xF0101114)).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack, Modifier.padding(start = 12.dp).size(56.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Ink) }
                Text(
                    if (prefs.topLabel == TopLabel.FILENAME) s.book.fileName else s.book.title,
                    color = Ink,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onSettings, Modifier.padding(end = 12.dp).size(56.dp)) { Icon(Icons.Filled.Settings, "Settings", tint = Ink) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Read right to left", color = Ink, modifier = Modifier.weight(1f))
                Switch(checked = rtl, onCheckedChange = onRtl)
            }
            BrightnessRow()
        }
    }

    // On the last page the way on is one tap away; the menu always has it too.
    val next = s.next
    if (next != null && (pager.currentPage == total - 1 || overlay)) {
        Box(Modifier.fillMaxSize().padding(bottom = 40.dp), contentAlignment = Alignment.BottomCenter) {
            NextVolumeButton(next.title) { onNext(next) }
        }
    }

    val label = progressLabel(prefs.progress, spreadPages(pager.currentPage, s.source.count, spread).last(), s.source.count)
    if (label != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Text(label, color = InkDim, modifier = Modifier.padding(bottom = 6.dp))
        }
    }
}

internal fun progressLabel(mode: ProgressDisplay, page: Int, count: Int): String? {
    val percent = if (count <= 0) 0 else ((page + 1) * 100) / count
    return when (mode) {
        ProgressDisplay.PERCENT -> "$percent%"
        ProgressDisplay.PAGE -> "${page + 1} / $count"
        ProgressDisplay.BOTH -> "${page + 1} / $count  ·  $percent%"
        ProgressDisplay.NONE -> null
    }
}

private sealed interface PageImage {
    data class Loaded(val bitmap: Bitmap) : PageImage
    data object Failed : PageImage
}

@Composable
private fun ZoomablePage(
    source: PageSource,
    indices: List<Int>,
    widthPx: Int,
    isCurrent: Boolean,
    onZoom: (Boolean) -> Unit,
    onTap: (Offset, IntSize) -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(scale, isCurrent) { if (isCurrent) onZoom(scale > 1.01f) }
    LaunchedEffect(isCurrent) { if (!isCurrent) { scale = 1f; offset = Offset.Zero } }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap(it, size) },
                    onDoubleTap = { if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2f },
                )
            }
            .pointerInput(Unit) {
                detectZoomAndPan({ scale > 1.01f }) { zoom, pan ->
                    scale = (scale * zoom).coerceIn(1f, 5f)
                    val maxX = size.width * (scale - 1f) / 2f
                    val maxY = size.height * (scale - 1f) / 2f
                    offset = if (scale <= 1f) Offset.Zero
                    else Offset((offset.x + pan.x).coerceIn(-maxX, maxX), (offset.y + pan.y).coerceIn(-maxY, maxY))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.fillMaxSize().graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y)) {
            indices.forEachIndexed { slot, index ->
                // In a pair the two pages meet at the spine.
                val align = when {
                    indices.size < 2 -> Alignment.Center
                    slot == 0 -> Alignment.CenterEnd
                    else -> Alignment.CenterStart
                }
                PageCell(source, index, widthPx, align, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun PageCell(source: PageSource, index: Int, widthPx: Int, align: Alignment, modifier: Modifier) {
    var attempt by remember { mutableIntStateOf(0) }
    val image by produceState<PageImage?>(null, index, attempt) {
        value = null
        value = source.load(index, widthPx)?.let { PageImage.Loaded(it) } ?: PageImage.Failed
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        when (val img = image) {
            null -> CircularProgressIndicator()
            PageImage.Failed -> TextButton({ attempt++ }) { Text("Couldn't load this page. Tap to retry.") }
            is PageImage.Loaded -> Image(
                bitmap = img.bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                alignment = align,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Pinch always zooms; a one-finger drag pans only while already zoomed. At normal size a single
 * finger is left alone so the pager can swipe.
 */
private suspend fun PointerInputScope.detectZoomAndPan(isZoomed: () -> Boolean, onGesture: (zoom: Float, pan: Offset) -> Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        do {
            val event = awaitPointerEvent()
            val taken = event.changes.any { it.isConsumed }
            if (!taken && (event.changes.size > 1 || isZoomed())) {
                val zoom = event.calculateZoom()
                val pan = event.calculatePan()
                if (zoom != 1f || pan != Offset.Zero) {
                    onGesture(zoom, pan)
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            }
        } while (!taken && event.changes.any { it.pressed })
    }
}

@Composable
internal fun ImmersiveWhileReading() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        view.keepScreenOn = true
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            view.keepScreenOn = false
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** "Next: <title>" pill shown at the end of a book. Shared by the comic and EPUB readers. */
@Composable
fun NextVolumeButton(title: String, onClick: () -> Unit) {
    androidx.compose.material3.Button(
        onClick = onClick,
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = dev.kreader.ui.Accent, contentColor = Color(0xFF202228)),
        modifier = Modifier.padding(horizontal = 24.dp),
    ) {
        Text("Next: $title", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.padding(start = 8.dp))
    }
}

/** Screen brightness for this reader only: the slider overrides the system level and the override ends with the reader. */
@Composable
fun BrightnessRow() {
    val window = LocalView.current.context.findActivity()?.window
    var level by remember { mutableStateOf(0.6f) }
    DisposableEffect(window) {
        onDispose {
            window?.let { w -> w.attributes = w.attributes.also { it.screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Brightness", color = Ink)
        androidx.compose.material3.Slider(
            value = level,
            onValueChange = { v ->
                level = v
                window?.let { w -> w.attributes = w.attributes.also { it.screenBrightness = v } }
            },
            valueRange = 0.02f..1f,
            modifier = Modifier.weight(1f).padding(start = 16.dp),
        )
    }
}
