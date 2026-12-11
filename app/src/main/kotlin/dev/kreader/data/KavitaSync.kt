package dev.kreader.data

import dev.kreader.opds.BookFormat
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
 * Only comics and PDFs sync: an EPUB position is a server-specific chapter and scroll anchor
 * that this app cannot reproduce, and a wrong one would move the place in Kavita's own reader.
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

    /** Schedules a push for [page] (0-based); a newer page for the same book replaces a waiting one. */
    fun push(book: BookEntity, libraryId: Long, page: Int) {
        if (book.format == BookFormat.EPUB.name) return
        val ids = Ids.of(book.downloadUrl, libraryId) ?: return
        synchronized(pending) {
            pending[book.id]?.cancel()
            pending[book.id] = scope.launch {
                delay(DEBOUNCE_MS)
                if (settings.readerPrefs.first().sync) runCatching { send(ids, page) }
            }
        }
    }

    private suspend fun send(ids: Ids, page: Int) = withContext(Dispatchers.IO) {
        val root = settings.serverUrl.first()?.toHttpUrlOrNull() ?: return@withContext
        val body = JSONObject()
            .put("libraryId", ids.library).put("seriesId", ids.series)
            .put("volumeId", ids.volume).put("chapterId", ids.chapter).put("pageNum", page)
            .toString().toRequestBody("application/json".toMediaType())
        for (attempt in 0..1) {
            val t = token ?: login(root) ?: return@withContext
            val req = Request.Builder().url(api(root, "Reader/progress")).header("Authorization", "Bearer $t").post(body).build()
            http.newCall(req).execute().use { resp ->
                if (resp.code != 401) return@withContext
                token = null // expired: log in again and retry once
            }
        }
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
    }
}
