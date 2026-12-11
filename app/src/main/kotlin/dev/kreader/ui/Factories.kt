package dev.kreader.ui

import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.kreader.KReaderApp
import dev.kreader.epub.EpubViewModel
import dev.kreader.reader.ReaderViewModel

fun gridFactory(libraryId: Long) = viewModelFactory {
    initializer { GridViewModel((this[APPLICATION_KEY] as KReaderApp).catalog, libraryId) }
}

fun catalogFactory() = viewModelFactory {
    initializer { val a = this[APPLICATION_KEY] as KReaderApp; CatalogViewModel(a.catalog, a.settings, a.books) }
}

fun setupFactory() = viewModelFactory {
    initializer { val a = this[APPLICATION_KEY] as KReaderApp; SetupViewModel(a.opds, a.settings) }
}

fun seriesFactory(seriesId: Long, openBookId: Long = -1L) = viewModelFactory {
    initializer { (this[APPLICATION_KEY] as KReaderApp).let { SeriesViewModel(it.books, it.settings, seriesId, openBookId) } }
}

fun downloadsFactory() = viewModelFactory {
    initializer { DownloadsViewModel((this[APPLICATION_KEY] as KReaderApp).books) }
}

fun readerFactory(bookId: Long) = viewModelFactory {
    initializer { ReaderViewModel(this[APPLICATION_KEY] as KReaderApp, bookId) }
}

fun epubFactory(bookId: Long) = viewModelFactory {
    initializer { EpubViewModel(this[APPLICATION_KEY] as KReaderApp, bookId) }
}
