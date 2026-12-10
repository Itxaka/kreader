package dev.kreader.data

import dev.kreader.opds.OpdsClient
import dev.kreader.opds.OpdsMapper
import kotlinx.coroutines.flow.map
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

data class LibraryPreview(val covers: List<String>, val seriesCount: Int)

class CatalogRepository(private val opds: OpdsClient, private val dao: CatalogDao) {
    val libraries = dao.libraries()

    /** The first four series covers of each library plus how many series it has, keyed by library id. */
    val libraryPreviews = dao.seriesCovers().map { rows ->
        rows.groupBy({ it.libraryId }, { it.coverUrl }).mapValues { (_, urls) -> LibraryPreview(urls.take(4), urls.size) }
    }
    fun series(libraryId: Long, query: String) = dao.series(libraryId, query.trim())

    /** Fetches every library and every page of series, then swaps the cache in one go. Throws on any failure and leaves the cache untouched. */
    suspend fun refresh(serverUrl: String) {
        val root = serverUrl.toHttpUrl()
        val libFeed = opds.fetch(root.child("libraries"))
        val libs = OpdsMapper.libraries(libFeed, root)
        val series = libs.flatMap { lib ->
            opds.fetchAllPages(lib.feedUrl.toHttpUrl())
                .flatMap { (feed, url) -> OpdsMapper.series(feed, url, lib.id) }
        }.distinctBy { it.id }
        dao.replaceCatalog(
            libs.map { LibraryEntity(it.id, it.title, it.feedUrl, it.coverUrl) },
            series.map { SeriesEntity(it.id, it.libraryId, it.title, it.author, it.coverUrl, it.feedUrl) },
        )
    }

    suspend fun clear() = dao.replaceCatalog(emptyList(), emptyList())
    suspend fun library(id: Long) = dao.library(id)
    suspend fun series(id: Long) = dao.seriesById(id)
}

private fun HttpUrl.child(segment: String): HttpUrl = newBuilder().addPathSegment(segment).build()
