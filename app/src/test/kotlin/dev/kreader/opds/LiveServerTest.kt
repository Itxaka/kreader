package dev.kreader.opds

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Runs only when KAVITA_OPDS_URL is set. Reads a real server; changes nothing on it. */
class LiveServerTest {
    @Test fun `walks every library and a sample of series`() = runBlocking {
        val raw = System.getenv("KAVITA_OPDS_URL")
        assumeTrue(raw != null)
        val client = OpdsClient(OkHttpClient())
        val root = client.normalize(raw!!)!!
        val libs = OpdsMapper.libraries(client.fetch(root.resolve("${root.encodedPath}/libraries")!!), root)
        println("libraries: ${libs.map { it.title }}")
        check(libs.isNotEmpty())
        for (lib in libs) {
            val pages = client.fetchAllPages(root.resolve(lib.feedUrl)!!)
            val series = pages.flatMap { (f, u) -> OpdsMapper.series(f, u) }
            println("${lib.title}: ${pages.size} pages, ${series.size} series, ${series.map { it.id }.toSet().size} unique")
            check(series.isNotEmpty())
            val rawEntries = pages.sumOf { it.first.entries.size }
            check(rawEntries == series.size) { "${lib.title}: $rawEntries entries but $series.size mapped" }
            for (s in series.take(5)) {
                val url = root.resolve(s.feedUrl)!!
                val books = OpdsMapper.books(client.fetch(url), url, s.id)
                println("  ${s.title}: ${books.map { it.format }}")
                check(books.isNotEmpty())
            }
        }
    }
}
