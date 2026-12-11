package dev.kreader.data

import dev.kreader.opds.OpdsMapper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Tells the Kavita server where you are, so other apps and devices pick up from there.
 *
 * Kavita gives a login token to third-party apps for the API key already inside the OPDS link
 * (`/api/Plugin/authenticate`), and takes reading progress at `/api/Reader/progress`.
 * Comics and PDFs sync by page. An EPUB syncs by chapter file: Kavita's page number is the index
 * into the book's spine, which this app has too. Kavita also keeps a scroll anchor inside that file
 * (an XPath into its own rendering) that cannot be reproduced here, so a place from the server opens
 * at the top of its chapter file, and we never send an anchor of our own.
 * Failures are silent. Progress is always saved on the device first.
 */
class KavitaSync(
    private val http: OkHttpClient,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val pending = HashMap<Long, Job>()
    private var token: String? = null

    suspend fun enabled() = settings.readerPrefs.first().sync

    /** Schedules a push for [page] (0-based; for an EPUB the index of the chapter file); a newer page for the same book replaces a waiting one. */
    fun push(book: BookEntity, libraryId: Long, page: Int) {
        val ids = Ids.of(book.downloadUrl, libraryId) ?: return
        synchronized(pending) {
            pending[book.id]?.cancel()
            pending[book.id] = scope.launch {
                delay(DEBOUNCE_MS)
                if (settings.readerPrefs.first().sync) runCatching { send(ids, page) }
            }
        }
    }

    /** Where the server says you are in [book], or null when sync is off, the server is unreachable or it has no answer within [PULL_TIMEOUT_MS]. */
    suspend fun pull(book: BookEntity): ServerPlace? {
        if (!enabled()) return null
        val ids = Ids.of(book.downloadUrl, 0L) ?: return null
        return runCatching {
            kotlinx.coroutines.withTimeout(PULL_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    val root = settings.serverUrl.first()?.toHttpUrlOrNull() ?: return@withContext null
                    val url = api(root, "Reader/get-progress").newBuilder().addQueryParameter("chapterId", ids.chapter.toString()).build()
                    authed(root) { it.url(url).get() }?.let { ServerPlace.parse(it) }
                }
            }
        }.getOrNull()
    }

    private suspend fun send(ids: Ids, page: Int) = withContext(Dispatchers.IO) {
        val root = settings.serverUrl.first()?.toHttpUrlOrNull() ?: return@withContext
        val body = JSONObject()
            .put("libraryId", ids.library).put("seriesId", ids.series)
            .put("volumeId", ids.volume).put("chapterId", ids.chapter).put("pageNum", page)
            .toString().toRequestBody("application/json".toMediaType())
        authed(root) { it.url(api(root, "Reader/progress")).post(body) }
    }

    /** Runs a request with the login token, logging in again and retrying once when it has expired. Returns the body, or null on any failure. */
    private fun authed(root: HttpUrl, build: (Request.Builder) -> Request.Builder): String? {
        for (attempt in 0..1) {
            val t = token ?: login(root) ?: return null
            val req = build(Request.Builder()).header("Authorization", "Bearer $t").build()
            http.newCall(req).execute().use { resp ->
                if (resp.code != 401) return if (resp.isSuccessful) resp.body?.string().orEmpty() else null
                token = null // expired: log in again and retry once
            }
        }
        return null
    }

    private fun login(root: HttpUrl): String? {
        val key = root.pathSegments.lastOrNull { it.isNotEmpty() } ?: return null
        val url = api(root, "Plugin/authenticate").newBuilder()
            .addQueryParameter("apiKey", key).addQueryParameter("pluginName", "Kavita Reader").build()
        val req = Request.Builder().url(url).post("".toRequestBody()).build()
        return http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            runCatching { JSONObject(resp.body!!.string()).getString("token") }.getOrNull()
        }.also { token = it }
    }

    /** `<server>/api/<path>`, keeping any sub-path the server is hosted under. */
    private fun api(root: HttpUrl, path: String): HttpUrl {
        val segs = root.pathSegments
        val at = segs.indexOf("api").takeIf { it >= 0 } ?: segs.size
        val b = root.newBuilder().encodedPath("/")
        segs.take(at).filter { it.isNotEmpty() }.forEach { b.addPathSegment(it) }
        b.addPathSegment("api")
        path.split('/').forEach { b.addPathSegment(it) }
        return b.query(null).build()
    }

    /** Where the server has you in a book: [page] is 0-based, [at] is when it was saved (epoch millis, null if unknown). */
    data class ServerPlace(val page: Int, val at: Long?) {
        companion object {
            fun parse(json: String): ServerPlace? = runCatching {
                val o = JSONObject(json)
                ServerPlace(o.getInt("pageNum"), o.optString("lastModifiedUtc").takeIf { it.isNotBlank() }?.let(OpdsMapper::parseUtc))
            }.getOrNull()
        }
    }

    /** The server's ids for a book, read from its download link `.../series/S/volume/V/chapter/C/...`. */
    data class Ids(val library: Long, val series: Long, val volume: Long, val chapter: Long) {
        companion object {
            private val re = Regex("/series/(\\d+)/volume/(\\d+)/chapter/(\\d+)")
            fun of(downloadUrl: String, library: Long): Ids? {
                val m = re.find(downloadUrl) ?: return null
                val (s, v, c) = m.destructured
                return Ids(library, s.toLong(), v.toLong(), c.toLong())
            }
        }
    }

    private companion object {
        const val DEBOUNCE_MS = 2500L
        const val PULL_TIMEOUT_MS = 3000L
    }
}
