package dev.kreader.opds

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** Failures the UI can explain in plain words. */
sealed class OpdsError(message: String) : Exception(message) {
    class BadUrl : OpdsError("bad url")
    class Unreachable(cause: Throwable) : OpdsError("unreachable") { init { initCause(cause) } }
    class Unauthorized : OpdsError("unauthorized")
    class Http(val code: Int) : OpdsError("http $code")
    class NotOpds : OpdsError("not opds")
}

class OpdsClient(private val http: OkHttpClient) {

    /** The pasted link, or null when it is not a usable http(s) URL. A missing scheme gets "http://". */
    fun normalize(input: String): HttpUrl? {
        val t = input.trim()
        if (t.isEmpty()) return null
        val withScheme = if ("://" in t) t else "http://$t"
        return withScheme.trimEnd('/').toHttpUrlOrNull()
    }

    suspend fun fetch(url: HttpUrl): OpdsFeed = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("Accept", "application/atom+xml").build()
        try {
            http.newCall(request).execute().use { resp ->
                when {
                    resp.code == 401 || resp.code == 403 -> throw OpdsError.Unauthorized()
                    !resp.isSuccessful -> throw OpdsError.Http(resp.code)
                }
                val body = resp.body ?: throw OpdsError.NotOpds()
                try {
                    OpdsParser.parse(body.byteStream())
                } catch (e: OpdsParseException) {
                    throw OpdsError.NotOpds()
                }
            }
        } catch (e: IOException) {
            throw OpdsError.Unreachable(e)
        }
    }

    /** Follows `rel="next"` until it runs out. Guards against a server that loops. */
    suspend fun fetchAllPages(first: HttpUrl, maxPages: Int = 500): List<Pair<OpdsFeed, HttpUrl>> {
        val pages = mutableListOf<Pair<OpdsFeed, HttpUrl>>()
        val seen = HashSet<String>()
        var url: HttpUrl? = first
        while (url != null && pages.size < maxPages && seen.add(url.toString())) {
            val feed = fetch(url)
            pages += feed to url
            url = feed.nextHref?.let { url!!.resolve(it) }
        }
        return pages
    }
}
