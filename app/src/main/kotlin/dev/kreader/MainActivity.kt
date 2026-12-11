package dev.kreader

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dev.kreader.data.HomeView
import dev.kreader.data.ReaderPrefs
import dev.kreader.epub.EpubReaderScreen
import dev.kreader.opds.BookFormat
import dev.kreader.reader.ReaderScreen
import dev.kreader.ui.CatalogViewModel
import dev.kreader.ui.DownloadsScreen
import dev.kreader.ui.HomeScreen
import dev.kreader.ui.KReaderTheme
import dev.kreader.ui.SeriesGridScreen
import dev.kreader.ui.SeriesScreen
import dev.kreader.ui.SettingsScreen
import dev.kreader.ui.SetupScreen
import dev.kreader.ui.SetupViewModel
import dev.kreader.ui.catalogFactory
import dev.kreader.ui.setupFactory
import kotlinx.coroutines.launch

/** Set by a reader while it is on screen and wants the volume keys. Return true when the key was used. */
object ReaderKeys {
    var handler: ((forward: Boolean) -> Boolean)? = null
}

class MainActivity : FragmentActivity() {
    /** Volume keys turn pages while a comic or PDF reader asks for them. */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        val forward = keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN
        if ((forward || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP) && ReaderKeys.handler?.invoke(forward) == true) return true
        return super.onKeyDown(keyCode, event)
    }

override fun onCreate(savedInstanceState: Bundle?) {
        // Fragments (the EPUB navigator) cannot be restored without the Readium factory, so never restore them.
        super.onCreate(null)
        // Dark app: light status and navigation bar icons on a transparent bar.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val app = application as KReaderApp
        setContent {
            val look by app.settings.readerPrefs.collectAsStateWithLifecycle(initialValue = ReaderPrefs())
            val colours = look.colors // read here so a change recomposes
            androidx.compose.runtime.SideEffect { dev.kreader.ui.Palette.theme = colours }
            KReaderTheme {
              Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                val server by app.settings.serverUrl.collectAsStateWithLifecycle(initialValue = "")
                // Nothing is drawn under the notch or the camera hole, on any screen.
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)) {
                    when (server) {
                        "" -> Unit // first DataStore read still pending
                        null -> SetupScreen(viewModel<SetupViewModel>(factory = setupFactory()))
                        else -> AppNav(app, server)
                    }
                }
              }
            }
        }
    }
}

@Composable
private fun AppNav(app: KReaderApp, server: String?) {
    val nav = rememberNavController()
    val catalogVm = viewModel<CatalogViewModel>(factory = catalogFactory())
    val homeView by app.settings.homeView.collectAsStateWithLifecycle(initialValue = HomeView.ALL)
    val prefs by app.settings.readerPrefs.collectAsStateWithLifecycle(initialValue = ReaderPrefs())
    val scope = rememberCoroutineScope()

    NavHost(nav, startDestination = "home") {
        composable("home") {
            HomeScreen(
                homeView, catalogVm,
                onSeries = { nav.navigate("series/$it") },
                onLibrary = { nav.navigate("library/$it") },
                onBook = { nav.navigate("reader/$it") },
                onSettings = { nav.navigate("settings") },
            )
        }
        composable("library/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
            val id = it.arguments!!.getLong("id")
            SeriesGridScreen(id, { nav.popBackStack() }, catalogVm, { s -> nav.navigate("series/$s") }, { nav.navigate("settings") })
        }
        composable(
            "series/{id}?open={open}",
            listOf(navArgument("id") { type = NavType.LongType }, navArgument("open") { type = NavType.LongType; defaultValue = -1L }),
        ) {
            val seriesId = it.arguments!!.getLong("id")
            val openBook = it.arguments!!.getLong("open")
            SeriesScreen(
                seriesId,
                openBookId = openBook,
                onBack = { nav.popBackStack() },
                onOpen = { bookId, replace ->
                    nav.navigate("reader/$bookId") {
                        // A single-file series has no screen of its own, so back from the book goes home.
                        if (replace) popUpTo("series/{id}?open={open}") { inclusive = true }
                    }
                },
            )
        }
        composable("reader/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
            val bookId = it.arguments!!.getLong("id")
            // Leave this book and let the series screen open the next one (it downloads it first when needed).
            val nextBook: (dev.kreader.data.BookEntity) -> Unit = { next ->
                nav.navigate("series/${next.seriesId}?open=${next.id}") { popUpTo("reader/{id}") { inclusive = true } }
            }
            val format by produceState<String?>(null, bookId) { value = app.books.book(bookId)?.format }
            when (format) {
                null -> Unit
                BookFormat.EPUB.name -> EpubReaderScreen(bookId, onBack = { nav.popBackStack() }, onSettings = { nav.navigate("settings") }, onNext = nextBook)
                else -> ReaderScreen(bookId, onBack = { nav.popBackStack() }, onSettings = { nav.navigate("settings") }, onNext = nextBook)
            }
        }
        composable("settings") {
            SettingsScreen(
                homeView, prefs, server,
                onHomeView = { v -> scope.launch { app.settings.setHomeView(v) } },
                onPrefs = { p -> scope.launch { app.settings.setReaderPrefs(p) } },
                onChangeServer = { catalogVm.forgetServer() },
                onDownloads = { nav.navigate("downloads") },
                onBack = { nav.popBackStack() },
            )
        }
        composable("downloads") { DownloadsScreen(onBack = { nav.popBackStack() }) }
    }
}
