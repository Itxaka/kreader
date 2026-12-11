package dev.kreader.data

import dev.kreader.opds.Book
import dev.kreader.opds.OpdsClient
import dev.kreader.opds.OpdsMapper
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.File

class BookRepository(
    private val opds: OpdsClient,
    private val books: BookDao,
    private val catalog: CatalogDao,
    val downloader: Downloader,
) {
    val inProgress = books.inProgress()
    fun books(seriesId: Long) = books.books(seriesId)
    suspend fun booksOnce(seriesId: Long) = books.booksOnce(seriesId)
    suspend fun book(id: Long) = books.book(id)
    suspend fun seriesTitle(id: Long) = catalog.seriesById(id)?.title ?: ""

    /** Fetches the series feed and stores its files. Throws [dev.kreader.opds.OpdsError] when offline. */
    suspend fun refresh(seriesId: Long) {
        val series = catalog.seriesById(seriesId) ?: return
        val url = series.feedUrl.toHttpUrl()
        val feed = OpdsMapper.books(opds.fetch(url), url, seriesId)
        books.upsertFeed(seriesId, feed.mapIndexed { i, b -> b.toEntity(i) })
    }

    suspend fun markDownloaded(book: BookEntity, file: File) = books.setLocalPath(book.id, file.path)

    suspend fun removeDownload(book: BookEntity) {
        downloader.remove(book)
        books.setLocalPath(book.id, null)
    }

    suspend fun savePosition(book: BookEntity, position: String, progress: Float) {
        val now = System.currentTimeMillis()
        books.setProgress(book.id, progress, position, now)
        catalog.markOpened(book.seriesId, now)
    }

    suspend fun touch(book: BookEntity) {
        val now = System.currentTimeMillis()
        books.touch(book.id, now)
        catalog.markOpened(book.seriesId, now)
    }

    /** Wipes every local file and record. Used when the server changes. */
    suspend fun clearAll() {
        books.downloaded().forEach { downloader.remove(it) }
        books.clear()
    }

    private fun Book.toEntity(index: Int) = BookEntity(
        id = id, seriesId = seriesId ?: 0, sortIndex = index, title = title, fileName = fileName,
        format = format.name, coverUrl = coverUrl, downloadUrl = downloadUrl, pageCount = pageCount, streamUrl = streamUrl,
    )
}
