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
    private val sync: KavitaSync,
) {
    val inProgress = books.inProgress()
    val downloads = books.downloadedFlow()
    fun books(seriesId: Long) = books.books(seriesId)
    suspend fun booksOnce(seriesId: Long) = books.booksOnce(seriesId)
    suspend fun book(id: Long) = books.book(id)

    /** The book after this one in its series, or null at the end. */
    suspend fun nextBook(book: BookEntity): BookEntity? =
        books.booksOnce(book.seriesId).let { list -> list.getOrNull(list.indexOfFirst { it.id == book.id } + 1) }.takeIf { book.seriesId != 0L }
    suspend fun series(id: Long) = catalog.seriesById(id)
    suspend fun seriesTitle(id: Long) = catalog.seriesById(id)?.title ?: ""

    /** Fetches the series feed and stores its files. Throws [dev.kreader.opds.OpdsError] when offline. */
    suspend fun refresh(seriesId: Long) {
        val series = catalog.seriesById(seriesId) ?: return
        val url = series.feedUrl.toHttpUrl()
        val feed = OpdsMapper.books(opds.fetch(url), url, seriesId)
        val pull = sync.enabled()
        books.upsertFeed(seriesId, feed.mapIndexed { i, b -> b.toEntity(i, withServerProgress = pull) })
    }

    suspend fun markDownloaded(book: BookEntity, file: File) = books.setLocalPath(book.id, file.path)

    suspend fun removeDownload(book: BookEntity) {
        downloader.remove(book)
        books.setLocalPath(book.id, null)
    }

    /** The server's place in this book, for the EPUB reader to compare with its own. */
    suspend fun serverPlace(book: BookEntity): KavitaSync.ServerPlace? = sync.pull(book)

    /** Sends the index of the EPUB chapter file you are in. */
    suspend fun pushChapter(book: BookEntity, spineIndex: Int) = pushPage(book, spineIndex)

    suspend fun removeAllDownloads() {
        books.downloaded().forEach { removeDownload(it) }
    }

    suspend fun savePosition(book: BookEntity, position: String, progress: Float) {
        val now = System.currentTimeMillis()
        books.setProgress(book.id, progress, position, now)
        catalog.markOpened(book.seriesId, now)
        position.toIntOrNull()?.let { pushPage(book, it) }
    }

    private suspend fun pushPage(book: BookEntity, page: Int) {
        val library = catalog.seriesById(book.seriesId)?.libraryId ?: return
        sync.push(book, library, page)
    }

    /** Marks a comic or PDF as finished or untouched, here and on the server. */
    suspend fun markRead(book: BookEntity, read: Boolean) {
        val pages = book.pageCount?.takeIf { it > 0 }
        val now = System.currentTimeMillis()
        if (read) books.setProgress(book.id, 1f, pages?.minus(1)?.toString(), now) else books.setProgress(book.id, 0f, null, now)
        // Kavita counts a book as read when the page reaches the page count.
        pushPage(book, if (read) pages ?: return else 0)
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

    /** With [withServerProgress], where the server says you stopped rides along as progress and time, for [BookDao.upsertFeed] to compare. */
    private fun Book.toEntity(index: Int, withServerProgress: Boolean) = BookEntity(
        id = id, seriesId = seriesId ?: 0, sortIndex = index, title = title, fileName = fileName,
        format = format.name, coverUrl = coverUrl, downloadUrl = downloadUrl, pageCount = pageCount, streamUrl = streamUrl,
        progress = if (withServerProgress && serverPage != null && pageCount != null && pageCount > 0) ((serverPage + 1f) / pageCount).coerceAtMost(1f) else 0f,
        position = if (withServerProgress && serverPage != null) serverPage.toString() else null,
        lastOpenedAt = if (withServerProgress) serverReadAt else null,
    )
}
