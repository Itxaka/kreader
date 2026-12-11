package dev.kreader.opds

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpdsParserTest {
    private val base = "http://libros.lan/api/opds/KEY".toHttpUrl()

    private fun feed(name: String): OpdsFeed =
        OpdsParser.parse(javaClass.getResourceAsStream("/fixtures/$name.xml")!!)

    @Test fun `libraries feed maps one library per entry`() {
        val libs = OpdsMapper.libraries(feed("libraries"), base)
        assertEquals(listOf("Comics", "Manga", "Libros"), libs.map { it.title })
        assertEquals(listOf(1L, 2L, 4L), libs.map { it.id })
        assertEquals("http://libros.lan/api/opds/KEY/libraries/4", libs[2].feedUrl)
    }

    @Test fun `library page lists series and exposes next link`() {
        val f = feed("library_page1")
        assertEquals("/api/opds/KEY/libraries/4?pageNumber=2", f.nextHref)
        val series = OpdsMapper.series(f, base)
        assertEquals(3, series.size)
        assertEquals(861L, series[0].id)
        assertEquals("A Gift of Time", series[0].title)
        assertEquals("Jerry Merritt", series[0].author)
        assertEquals("http://libros.lan/api/opds/KEY/series/861", series[0].feedUrl)
        assertEquals("http://libros.lan/api/image/series-cover?seriesId=861&apiKey=KEY", series[0].coverUrl)
    }

    @Test fun `last page has no next link`() {
        assertNull(feed("series_single").nextHref)
    }

    @Test fun `single file series maps to one epub book`() {
        val books = OpdsMapper.books(feed("series_single"), base, 861)
        assertEquals(1, books.size)
        val b = books[0]
        assertEquals(2814L, b.id)
        assertEquals(BookFormat.EPUB, b.format)
        assertEquals("A Gift of Time - Jerry Merritt.epub", b.fileName)
        assertEquals("A Gift of Time - A Gift of Time", b.title)
        assertEquals(77, b.pageCount)
        assertTrue(b.downloadUrl.startsWith("http://libros.lan/api/opds/KEY/series/861/volume/1605/chapter/2814/download/"))
        assertNotNull(b.coverUrl)
    }

    @Test fun `continue-from alias is dropped and the real entry keeps its place`() {
        val raw = feed("series_multi_cbr")
        assertEquals(4, raw.entries.size)
        assertTrue(raw.entries[0].title.startsWith("Continuar leyendo"))
        val books = OpdsMapper.books(raw, base, 70)
        assertEquals(3, books.size)
        assertEquals(listOf(935L, 944L, 957L), books.map { it.id })
        assertEquals("Naruto Castellano - #01", books[0].title)
        assertEquals(BookFormat.CBR, books[0].format)
        assertEquals("#01.cbr", books[0].fileName)
        assertEquals(189, books[0].pageCount)
    }

    @Test fun `title noise is stripped`() {
        assertEquals("Foo", OpdsMapper.cleanTitle("⭘ Foo", false))
        assertEquals("Foo", OpdsMapper.cleanTitle("◔ Foo", false))
        assertEquals("Foo", OpdsMapper.cleanTitle("⬤ Foo (Epub)", true))
        assertEquals("Foo (Part 2)", OpdsMapper.cleanTitle("Foo (Part 2)", true))
    }

    @Test fun `format comes from extension first then mime`() {
        assertEquals(BookFormat.CBZ, OpdsMapper.formatOf("a.cbz", "application/x-cbr"))
        assertEquals(BookFormat.PDF, OpdsMapper.formatOf("noext", "application/pdf"))
        assertEquals(BookFormat.CBR, OpdsMapper.formatOf("x", "application/x-cbr"))
        assertNull(OpdsMapper.formatOf("x.mobi", "application/x-mobipocket-ebook"))
    }

    @Test fun `not atom is rejected`() {
        val ex = runCatching { OpdsParser.parse("<html></html>".byteInputStream()) }.exceptionOrNull()
        assertTrue(ex is OpdsParseException)
        assertFalse(runCatching { OpdsParser.parse("not xml".byteInputStream()) }.isSuccess)
    }

    @Test fun `entries with several authors do not swallow the following entries`() {
        val xml = """<?xml version="1.0"?>
            <feed xmlns="http://www.w3.org/2005/Atom"><id>x</id><title>t</title>
            <entry><id>1</id><title>A</title>
              <author><name>One</name></author><author><name>Two</name></author>
              <author><name>Three</name></author></entry>
            <entry><id>2</id><title>B</title></entry>
            </feed>""".trimIndent()
        val f = OpdsParser.parse(xml.byteInputStream())
        assertEquals(listOf("1", "2"), f.entries.map { it.id })
        assertEquals("One", f.entries[0].author)
    }

    @Test fun `books carry the page stream link with its placeholder`() {
        val books = OpdsMapper.books(feed("series_multi_cbr"), base, 70)
        val url = books.first().streamUrl!!
        assertTrue(url.contains("pageNumber={pageNumber}"))
        assertTrue(url.contains("chapterId=935"))
        assertTrue(url.startsWith("http://libros.lan/api/opds/KEY/image?"))
    }

    @Test fun `server reading position comes from the stream link`() {
        val books = OpdsMapper.books(feed("series_multi_cbr"), base, 70)
        assertEquals(15, books[0].serverPage)
        assertEquals(1784838187000L, books[0].serverReadAt)
        assertNull(books[1].serverPage)
    }

    @Test fun `server ids come from the download link`() {
        val ids = dev.kreader.data.KavitaSync.Ids.of("http://x/api/opds/K/series/70/volume/255/chapter/935/download/a.cbr", 2)!!
        assertEquals(listOf(2L, 70L, 255L, 935L), listOf(ids.library, ids.series, ids.volume, ids.chapter))
        assertNull(dev.kreader.data.KavitaSync.Ids.of("http://x/other", 1))
    }

    @Test fun `server place reads the page and the save time`() {
        val p = dev.kreader.data.KavitaSync.ServerPlace.parse("""{"volumeId":1,"chapterId":2,"pageNum":4,"seriesId":3,"libraryId":4,"bookScrollId":"//body/h1[1]","lastModifiedUtc":"2026-12-10T11:51:52.3337238"}""")!!
        assertEquals(4, p.page)
        assertEquals(1796903512333L, p.at)
        // never read: Kavita answers page 0 with the year 1
        assertEquals(0, dev.kreader.data.KavitaSync.ServerPlace.parse("""{"pageNum":0,"lastModifiedUtc":"0001-01-01T00:00:00"}""")!!.page)
        assertNull(dev.kreader.data.KavitaSync.ServerPlace.parse("not json"))
    }
}
