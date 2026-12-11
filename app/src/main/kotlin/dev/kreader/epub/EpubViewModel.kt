package dev.kreader.epub

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.kreader.KReaderApp
import dev.kreader.data.BookEntity
import dev.kreader.data.FontChoice
import dev.kreader.data.PageTheme
import dev.kreader.data.ReaderPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.positions
import java.io.File

sealed interface EpubState {
    data object Loading : EpubState
    data class Error(val message: String) : EpubState
    data class Ready(
        val book: BookEntity,
        val publication: Publication,
        val factory: EpubNavigatorFactory,
        val initialLocator: Locator?,
        /** Number of stable "positions" in the book; used for the page number. 0 when unknown. */
        val positions: Int,
        val next: BookEntity? = null,
    ) : EpubState
}

class EpubViewModel(private val app: KReaderApp, private val bookId: Long) : ViewModel() {
    private val repo = app.books
    private val _state = MutableStateFlow<EpubState>(EpubState.Loading)
    val state: StateFlow<EpubState> = _state
    val prefs: StateFlow<ReaderPrefs> = app.settings.readerPrefs.stateIn(viewModelScope, SharingStarted.Eagerly, ReaderPrefs())

    fun setFont(font: FontChoice) {
        viewModelScope.launch { app.settings.setReaderPrefs(prefs.value.copy(font = font)) }
    }

    fun setTheme(theme: PageTheme) {
        viewModelScope.launch { app.settings.setReaderPrefs(prefs.value.copy(theme = theme)) }
    }

    fun setFontSize(size: Float) {
        viewModelScope.launch { app.settings.setReaderPrefs(prefs.value.copy(fontSize = size)) }
    }

    private val _locator = MutableStateFlow<Locator?>(null)

    /** Where the reader is now, for the bottom label. */
    val locator: StateFlow<Locator?> = _locator

    init {
        viewModelScope.launch {
            val book = repo.book(bookId)
            val file = book?.localPath?.let(::File)
            _state.value = if (book == null || file == null || !file.exists()) {
                EpubState.Error("This book isn't on the device.")
            } else try {
                val publication = app.publications.open(file)
                val saved = book.position?.let { runCatching { Locator.fromJSON(JSONObject(it)) }.getOrNull() }
                // Another app or device may be further on. Kavita's page is the chapter file, so its place opens at the top of that file.
                val order = publication.readingOrder
                val server = repo.serverPlace(book)
                val savedSpine = saved?.let { l -> order.indexOfFirst { it.url() == l.href } } ?: -1
                val adopt = server?.takeIf { it.at != null && it.at > (book.lastOpenedAt ?: 0L) && it.page in order.indices && it.page != savedSpine }
                val start = adopt?.let { publication.locatorFromLink(order[it.page]) } ?: saved
                lastPushed = server?.page
                repo.touch(book)
                EpubState.Ready(book, publication, EpubNavigatorFactory(publication), start, publication.positions().size, repo.nextBook(book))
            } catch (e: Exception) {
                EpubState.Error("Can't open this book.")
            }
        }
    }

    /** The chapter file the server last had, or we last sent. Pushes happen only when this changes, so a scroll anchor set elsewhere is not wiped by every page turn. */
    private var lastPushed: Int? = null

    /** Called by the navigator on every page turn. */
    fun onLocator(locator: Locator) {
        _locator.value = locator
        val ready = _state.value as? EpubState.Ready ?: return
        val spine = ready.publication.readingOrder.indexOfFirst { it.url() == locator.href }
        viewModelScope.launch {
            repo.savePosition(ready.book, locator.toJSON().toString(), (locator.locations.totalProgression ?: 0.0).toFloat())
            if (spine >= 0 && spine != lastPushed) {
                lastPushed = spine
                repo.pushChapter(ready.book, spine)
            }
        }
    }

    override fun onCleared() {
        (_state.value as? EpubState.Ready)?.publication?.close()
    }
}
