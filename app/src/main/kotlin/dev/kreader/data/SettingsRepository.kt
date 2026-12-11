package dev.kreader.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore(name = "settings")

enum class HomeView { ALL, LIBRARIES }
enum class TopLabel { TITLE, FILENAME }
enum class ProgressDisplay { PERCENT, PAGE, BOTH, NONE }
enum class FontChoice { SERIF, SANS, DYSLEXIC, MONO }
enum class PageTheme { DARK, LIGHT }

/** App colours. BLACK is for OLED screens. */
enum class ColorTheme(val label: String) { EMBER("Ember"), OCEAN("Ocean"), FOREST("Forest"), ROSE("Rose"), BLACK("Black") }

/** DOWNLOAD keeps a copy for offline reading. STREAM reads comics and PDFs page by page from the server. */
enum class ReadMode { DOWNLOAD, STREAM }

/**
 * Which things read right to left. Libraries are plain on/off. Series and books can also be forced
 * off, so a book can go against its series and a series against its library.
 * The most specific setting wins: book, then series, then library.
 */
data class Direction(
    val libraries: Set<Long> = emptySet(),
    val series: Map<Long, Boolean> = emptyMap(),
    val books: Map<Long, Boolean> = emptyMap(),
) {
    fun forSeries(seriesId: Long, libraryId: Long): Boolean = series[seriesId] ?: (libraryId in libraries)
    fun forBook(bookId: Long, seriesId: Long, libraryId: Long): Boolean = books[bookId] ?: forSeries(seriesId, libraryId)
}

data class ReaderPrefs(
    val topLabel: TopLabel = TopLabel.TITLE,
    val progress: ProgressDisplay = ProgressDisplay.PERCENT,
    val font: FontChoice = FontChoice.SERIF,
    /** EPUB text size as a multiplier of the book's default, 0.8 to 2.0. */
    val fontSize: Float = 1.0f,
    /** EPUB page colours: light text on dark (default) or dark text on white. */
    val theme: PageTheme = PageTheme.DARK,
    /** Download books for offline reading, or stream comics and PDFs without keeping them. */
    val mode: ReadMode = ReadMode.DOWNLOAD,
    /** Tell the Kavita server where you are in comics, PDFs and EPUBs, and pick up where it says you are. */
    val sync: Boolean = true,
    val colors: ColorTheme = ColorTheme.EMBER,
    /** Volume keys turn pages in comics and PDFs (down = next). */
    val volumeKeys: Boolean = false,
    /** Landscape comics and PDFs show two pages side by side. */
    val spreads: Boolean = true,
)

class SettingsRepository(private val context: Context) {
    private val serverKey = stringPreferencesKey("server_url")

    private val homeKey = stringPreferencesKey("home_view")
    val homeView: Flow<HomeView> = context.store.data.map { p -> p[homeKey]?.let { runCatching { HomeView.valueOf(it) }.getOrNull() } ?: HomeView.ALL }
    suspend fun setHomeView(v: HomeView) { context.store.edit { it[homeKey] = v.name } }

    private val topLabelKey = stringPreferencesKey("top_label")
    private val progressKey = stringPreferencesKey("progress_display")
    private val fontKey = stringPreferencesKey("epub_font")
    private val fontSizeKey = stringPreferencesKey("epub_font_size")
    private val themeKey = stringPreferencesKey("epub_theme")
    private val modeKey = stringPreferencesKey("read_mode")
    private val colorsKey = stringPreferencesKey("colors")
    private val volumeKey = androidx.datastore.preferences.core.booleanPreferencesKey("volume_keys")
    private val spreadsKey = androidx.datastore.preferences.core.booleanPreferencesKey("spreads")
    private val syncKey = androidx.datastore.preferences.core.booleanPreferencesKey("sync_progress")

    val readerPrefs: Flow<ReaderPrefs> = context.store.data.map { p ->
        ReaderPrefs(
            topLabel = p[topLabelKey]?.let { runCatching { TopLabel.valueOf(it) }.getOrNull() } ?: TopLabel.TITLE,
            progress = p[progressKey]?.let { runCatching { ProgressDisplay.valueOf(it) }.getOrNull() } ?: ProgressDisplay.PERCENT,
            font = p[fontKey]?.let { runCatching { FontChoice.valueOf(it) }.getOrNull() } ?: FontChoice.SERIF,
            fontSize = p[fontSizeKey]?.toFloatOrNull()?.coerceIn(0.8f, 2.0f) ?: 1.0f,
            theme = p[themeKey]?.let { runCatching { PageTheme.valueOf(it) }.getOrNull() } ?: PageTheme.DARK,
            mode = p[modeKey]?.let { runCatching { ReadMode.valueOf(it) }.getOrNull() } ?: ReadMode.DOWNLOAD,
            sync = p[syncKey] ?: true,
            colors = p[colorsKey]?.let { runCatching { ColorTheme.valueOf(it) }.getOrNull() } ?: ColorTheme.EMBER,
            volumeKeys = p[volumeKey] ?: false,
            spreads = p[spreadsKey] ?: true,
        )
    }

    suspend fun setReaderPrefs(prefs: ReaderPrefs) {
        context.store.edit {
            it[topLabelKey] = prefs.topLabel.name
            it[progressKey] = prefs.progress.name
            it[fontKey] = prefs.font.name
            it[fontSizeKey] = prefs.fontSize.toString()
            it[themeKey] = prefs.theme.name
            it[modeKey] = prefs.mode.name
            it[syncKey] = prefs.sync
            it[colorsKey] = prefs.colors.name
            it[volumeKey] = prefs.volumeKeys
            it[spreadsKey] = prefs.spreads
        }
    }

    private val rtlLibrariesKey = stringSetPreferencesKey("rtl_libraries")
    private val rtlSeriesKey = stringSetPreferencesKey("rtl_series")
    private val rtlBooksKey = stringSetPreferencesKey("rtl_books")

    private fun parse(set: Set<String>?): Map<Long, Boolean> = set.orEmpty().mapNotNull {
        val (id, on) = it.split(":").takeIf { p -> p.size == 2 } ?: return@mapNotNull null
        id.toLongOrNull()?.let { n -> n to (on == "1") }
    }.toMap()

    private fun encode(map: Map<Long, Boolean>): Set<String> = map.map { (id, on) -> "$id:${if (on) 1 else 0}" }.toSet()

    val direction: Flow<Direction> = context.store.data.map { p ->
        Direction(
            libraries = p[rtlLibrariesKey].orEmpty().mapNotNull { it.toLongOrNull() }.toSet(),
            series = parse(p[rtlSeriesKey]),
            books = parse(p[rtlBooksKey]),
        )
    }

    suspend fun setLibraryRtl(id: Long, on: Boolean) {
        context.store.edit {
            val cur = it[rtlLibrariesKey].orEmpty()
            it[rtlLibrariesKey] = if (on) cur + id.toString() else cur - id.toString()
        }
    }

    suspend fun setSeriesRtl(id: Long, on: Boolean) {
        context.store.edit { it[rtlSeriesKey] = encode(parse(it[rtlSeriesKey]) + (id to on)) }
    }

    suspend fun setBookRtl(id: Long, on: Boolean) {
        context.store.edit { it[rtlBooksKey] = encode(parse(it[rtlBooksKey]) + (id to on)) }
    }

    /** The pasted OPDS link, or null before setup. */
    val serverUrl: Flow<String?> = context.store.data.map { it[serverKey] }

    suspend fun setServerUrl(url: String) {
        context.store.edit { it[serverKey] = url }
    }

    suspend fun clearServer() {
        context.store.edit { it.remove(serverKey) }
    }
}
