package dev.kreader.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.kreader.KReaderApp
import dev.kreader.data.BookEntity
import dev.kreader.data.ReaderPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

sealed interface ReaderState {
    data object Loading : ReaderState
    data class Error(val message: String) : ReaderState
    data class Ready(val book: BookEntity, val source: PageSource, val startPage: Int, val next: BookEntity? = null) : ReaderState
}

class ReaderViewModel(private val app: KReaderApp, bookId: Long) : ViewModel() {
    private val repo = app.books
    private val _state = MutableStateFlow<ReaderState>(ReaderState.Loading)
    val state: StateFlow<ReaderState> = _state
    val prefs: StateFlow<ReaderPrefs> = app.settings.readerPrefs.stateIn(viewModelScope, SharingStarted.Eagerly, ReaderPrefs())

    private val bookId = bookId
    private val _rtl = MutableStateFlow(false)

    /** True when this book reads right to left: its own switch, else its series, else its library. */
    val rtl: StateFlow<Boolean> = _rtl

    fun setRtl(on: Boolean) {
        viewModelScope.launch { app.settings.setBookRtl(bookId, on) }
    }

    init {
        viewModelScope.launch {
            val book = repo.book(bookId)
            val file = book?.localPath?.let(::File)?.takeIf { it.exists() }
            val streamUrl = book?.streamUrl?.takeIf { file == null && (book.pageCount ?: 0) > 0 }
            _state.value = if (book == null || (file == null && streamUrl == null)) {
                ReaderState.Error("This book isn't on the device.")
            } else try {
                val source = if (file != null) openPages(app, book, file) else StreamPageSource(app.http, streamUrl!!, book.pageCount!!)
                if (source.count == 0) {
                    source.close()
                    ReaderState.Error("This file has no pages.")
                } else {
                    repo.touch(book)
                    val libraryId = app.catalog.series(book.seriesId)?.libraryId ?: 0L
                    _rtl.value = app.settings.direction.first().forBook(book.id, book.seriesId, libraryId)
                    viewModelScope.launch {
                        app.settings.direction.collect { _rtl.value = it.forBook(book.id, book.seriesId, libraryId) }
                    }
                    val start = (book.position?.toIntOrNull() ?: 0).coerceIn(0, source.count - 1)
                    ReaderState.Ready(book, source, start, repo.nextBook(book))
                }
            } catch (e: Exception) {
                ReaderState.Error("Can't open this file.")
            }
        }
    }

    /** Called on every page turn. */
    fun save(page: Int) {
        val ready = _state.value as? ReaderState.Ready ?: return
        viewModelScope.launch { repo.savePosition(ready.book, page.toString(), (page + 1f) / ready.source.count) }
    }

    override fun onCleared() {
        (_state.value as? ReaderState.Ready)?.source?.close()
    }
}
