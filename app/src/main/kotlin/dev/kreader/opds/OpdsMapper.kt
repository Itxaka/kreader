package dev.kreader.opds

import okhttp3.HttpUrl
import java.net.URLDecoder

/** Turns raw feed entries into app types. Every href is resolved against the URL the feed came from. */
object OpdsMapper {
    private const val REL_IMAGE = "http://opds-spec.org/image"
    private const val REL_THUMB = "http://opds-spec.org/image/thumbnail"
    private const val REL_STREAM = "http://vaemendis.net/opds-pse/stream"
    private const val PAGE_TOKEN = "KRPAGETOKEN"
    private const val REL_SUBSECTION = "subsection"
    private const val REL_ACQUISITION_PREFIX = "http://opds-spec.org/acquisition"

    private val progressGlyphs = Regex("^[⭘◔◑◕⬤]\\s*")
    private val formatSuffix = Regex("\\s*\\((?:epub|pdf|cbz|cbr|archive|image|unknown)\\)$", RegexOption.IGNORE_CASE)

    fun libraries(feed: OpdsFeed, base: HttpUrl): List<Library> =
        feed.entries.mapNotNull { e ->
            val sub = e.links.firstOrNull { it.rel == REL_SUBSECTION } ?: return@mapNotNull null
            val id = e.id.toLongOrNull() ?: return@mapNotNull null
            Library(id, e.title, resolve(base, sub.href) ?: return@mapNotNull null, cover(e, base))
        }

    fun series(feed: OpdsFeed, base: HttpUrl, libraryId: Long = 0): List<Series> =
        feed.entries.mapNotNull { e ->
            val sub = e.links.firstOrNull { it.rel == REL_SUBSECTION } ?: return@mapNotNull null
            val id = e.id.toLongOrNull() ?: return@mapNotNull null
            Series(
                id = id,
                libraryId = libraryId,
                author = e.author,
                title = cleanTitle(e.title, stripFormat = true),
                coverUrl = cover(e, base),
                feedUrl = resolve(base, sub.href) ?: return@mapNotNull null,
            )
        }

    /**
     * Files of one series. Kavita may prepend a "Continue from ..." alias that repeats a real
     * entry, so entries are deduplicated by download href, keeping the last (the real one).
     */
    fun books(feed: OpdsFeed, base: HttpUrl, seriesId: Long?): List<Book> {
        val byHref = LinkedHashMap<String, Book>()
        for (e in feed.entries) {
            val book = book(e, base, seriesId) ?: continue
            byHref.remove(book.downloadUrl) // re-insert so order follows the real entry
            byHref[book.downloadUrl] = book
        }
        return byHref.values.toList()
    }

    private fun book(e: OpdsEntry, base: HttpUrl, seriesId: Long?): Book? {
        val acq = e.links.firstOrNull { it.rel?.startsWith(REL_ACQUISITION_PREFIX) == true } ?: return null
        val id = e.id.toLongOrNull() ?: return null
        val fileName = decode(acq.title ?: acq.href.substringAfterLast('/'))
        val format = formatOf(fileName, acq.type) ?: return null
        val stream = e.links.firstOrNull { it.rel == REL_STREAM }
        return Book(
            id = id,
            seriesId = seriesId,
            title = cleanTitle(e.title, stripFormat = false),
            fileName = fileName,
            format = format,
            coverUrl = cover(e, base),
            downloadUrl = resolve(base, acq.href) ?: return null,
            pageCount = acq.pageCount,
            streamUrl = streamUrl(e, base),
            serverPage = stream?.lastRead?.takeIf { it > 0 },
            serverReadAt = stream?.lastReadDate?.let(::parseUtc),
        )
    }

    /** The page-by-page stream link, kept with its `{pageNumber}` placeholder intact. */
    private fun streamUrl(e: OpdsEntry, base: HttpUrl): String? {
        val link = e.links.firstOrNull { it.rel == REL_STREAM } ?: return null
        return resolve(base, link.href.replace("{pageNumber}", PAGE_TOKEN))?.replace(PAGE_TOKEN, "{pageNumber}")
    }

    /** "2026-07-23T20:23:07" or with fractions, no zone: the server means UTC. */
    internal fun parseUtc(s: String): Long? = runCatching {
        java.time.LocalDateTime.parse(s.trim().removeSuffix("Z")).toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
    }.getOrNull()

    /** File extension first, mime type second. */
    fun formatOf(fileName: String, mime: String?): BookFormat? {
        when (fileName.substringAfterLast('.', "").lowercase()) {
            "epub" -> return BookFormat.EPUB
            "pdf" -> return BookFormat.PDF
            "cbz", "zip" -> return BookFormat.CBZ
            "cbr", "rar" -> return BookFormat.CBR
        }
        val m = mime?.lowercase() ?: return null
        return when {
            "epub" in m -> BookFormat.EPUB
            "pdf" in m -> BookFormat.PDF
            "cbz" in m || m == "application/zip" -> BookFormat.CBZ
            "cbr" in m || "rar" in m -> BookFormat.CBR
            else -> null
        }
    }

    fun cleanTitle(raw: String, stripFormat: Boolean): String {
        var t = raw.trim().replace(progressGlyphs, "")
        if (stripFormat) t = t.replace(formatSuffix, "")
        return t.trim()
    }

    private fun cover(e: OpdsEntry, base: HttpUrl): String? {
        val link = e.links.firstOrNull { it.rel == REL_THUMB } ?: e.links.firstOrNull { it.rel == REL_IMAGE }
        return link?.let { resolve(base, it.href) }
    }

    private fun resolve(base: HttpUrl, href: String): String? = base.resolve(href)?.toString()

    /** Percent-decoding only; a literal '+' must stay a '+'. */
    private fun decode(s: String): String = runCatching { URLDecoder.decode(s.replace("+", "%2B"), "UTF-8") }.getOrDefault(s)
}
