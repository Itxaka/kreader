package dev.kreader.epub

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.fragment.compose.AndroidFragment
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.kreader.data.FontChoice
import dev.kreader.data.PageTheme
import dev.kreader.data.ProgressDisplay
import dev.kreader.data.ReaderPrefs
import dev.kreader.data.TopLabel
import dev.kreader.reader.ImmersiveWhileReading
import dev.kreader.ui.Ink
import dev.kreader.ui.InkDim
import dev.kreader.ui.epubFactory
import kotlinx.coroutines.delay
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.navigator.util.DirectionalNavigationAdapter
import org.readium.r2.shared.publication.Locator

@Composable
fun EpubReaderScreen(
    bookId: Long,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onNext: (dev.kreader.data.BookEntity) -> Unit,
    vm: EpubViewModel = viewModel(key = "epub-$bookId", factory = epubFactory(bookId)),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val locator by vm.locator.collectAsStateWithLifecycle()
    ImmersiveWhileReading()
    Box(Modifier.fillMaxSize().background(if (prefs.theme == PageTheme.LIGHT) Color.White else Color.Black)) {
        when (val s = state) {
            EpubState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            is EpubState.Error -> {
                Text(s.message, color = Ink, modifier = Modifier.align(Alignment.Center))
                TextButton(onBack, Modifier.align(Alignment.BottomCenter).padding(32.dp)) { Text("Back") }
            }
            is EpubState.Ready -> Book(s, prefs, locator, vm::onLocator, vm::setFont, vm::setFontSize, vm::setTheme, onBack, onSettings, onNext)
        }
    }
}

@Composable
private fun Book(
    s: EpubState.Ready,
    prefs: ReaderPrefs,
    locator: Locator?,
    onLocator: (Locator) -> Unit,
    onFont: (FontChoice) -> Unit,
    onFontSize: (Float) -> Unit,
    onTheme: (PageTheme) -> Unit,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onNext: (dev.kreader.data.BookEntity) -> Unit,
) {
    val activity = LocalContext.current.findFragmentActivity()
    var navigator by remember { mutableStateOf<EpubNavigatorFragment?>(null) }
    var overlay by remember { mutableStateOf(false) }
    val epubPrefs = remember(prefs.font, prefs.fontSize, prefs.theme) { toEpubPreferences(prefs) }

    // The navigator is a Fragment; it must find Readium's factory in the activity before it is created.
    remember(s) {
        activity.supportFragmentManager.fragmentFactory =
            s.factory.createFragmentFactory(initialLocator = s.initialLocator, initialPreferences = epubPrefs)
        true
    }

    AndroidFragment<EpubNavigatorFragment>(Modifier.fillMaxSize().padding(top = 32.dp, bottom = 36.dp), onUpdate = { navigator = it })

    LaunchedEffect(navigator) {
        val nav = navigator ?: return@LaunchedEffect
        // Edge taps turn pages (and follow the reading direction); the middle toggles the overlay.
        nav.addInputListener(DirectionalNavigationAdapter(nav))
        nav.addInputListener(object : InputListener {
            override fun onTap(event: TapEvent): Boolean { overlay = !overlay; return true }
        })
        nav.currentLocator.collect { onLocator(it) }
    }
    LaunchedEffect(navigator, epubPrefs) { navigator?.submitPreferences(epubPrefs) }
    // Any change in the menu (font, size) restarts the hide timer.
    LaunchedEffect(overlay, prefs.font, prefs.fontSize, prefs.theme) { if (overlay) { delay(5_000); overlay = false } }
    BackHandler(overlay) { overlay = false }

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
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Light page", color = Ink, modifier = Modifier.weight(1f))
                Switch(
                    checked = prefs.theme == PageTheme.LIGHT,
                    onCheckedChange = { onTheme(if (it) PageTheme.LIGHT else PageTheme.DARK) },
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    FontChoice.SERIF to "Serif", FontChoice.SANS to "Sans",
                    FontChoice.DYSLEXIC to "Dyslexic", FontChoice.MONO to "Mono",
                ).forEach { (font, name) ->
                    FilterChip(selected = prefs.font == font, onClick = { onFont(font) }, label = { Text(name) })
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("A", color = Ink, style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = prefs.fontSize,
                    onValueChange = onFontSize,
                    valueRange = 0.8f..2.0f,
                    steps = 11,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                Text("A", color = Ink, style = MaterialTheme.typography.headlineSmall)
            }
            dev.kreader.reader.BrightnessRow()
        }
    }

    val next = s.next
    val nearEnd = (locator?.locations?.totalProgression ?: 0.0) >= 0.97
    if (next != null && (overlay || nearEnd)) {
        Box(Modifier.fillMaxSize().padding(bottom = 40.dp), contentAlignment = Alignment.BottomCenter) {
            dev.kreader.reader.NextVolumeButton(next.title) { onNext(next) }
        }
    }

    val label = bottomLabel(prefs.progress, locator, s.positions)
    if (label != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Text(label, color = InkDim, modifier = Modifier.padding(bottom = 6.dp))
        }
    }
}

/**
 * Pagination, spreads on wide screens and the book's own reading direction (right to left, vertical
 * text) come from Readium and the book's metadata. Forcing right to left would mirror the text itself, so
 * EPUBs have no manual switch.
 */
internal fun toEpubPreferences(prefs: ReaderPrefs) = EpubPreferences(
    fontFamily = when (prefs.font) {
        FontChoice.SERIF -> FontFamily.SERIF
        FontChoice.SANS -> FontFamily.SANS_SERIF
        FontChoice.DYSLEXIC -> FontFamily.OPEN_DYSLEXIC
        FontChoice.MONO -> FontFamily.MONOSPACE
    },
    fontSize = prefs.fontSize.toDouble(),
    theme = if (prefs.theme == PageTheme.LIGHT) Theme.LIGHT else Theme.DARK,
    scroll = false,
    publisherStyles = false,
    columnCount = ColumnCount.AUTO,
)

internal fun bottomLabel(mode: ProgressDisplay, locator: Locator?, positions: Int): String? {
    if (mode == ProgressDisplay.NONE || locator == null) return null
    val percent = ((locator.locations.totalProgression ?: 0.0) * 100).toInt()
    val page = locator.locations.position
    val pageText = if (page != null && positions > 0) "$page / $positions" else null
    return when (mode) {
        ProgressDisplay.PERCENT -> "$percent%"
        ProgressDisplay.PAGE -> pageText ?: "$percent%"
        ProgressDisplay.BOTH -> if (pageText != null) "$pageText  ·  $percent%" else "$percent%"
        ProgressDisplay.NONE -> null
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> error("no FragmentActivity")
}
