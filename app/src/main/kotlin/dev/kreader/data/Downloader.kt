package dev.kreader.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/**
 * Files live under `filesDir/books/{bookId}.{ext}`. Data goes to a `.part` file first and is
 * renamed on completion, so a half file is never mistaken for a book.
 */
class Downloader(private val http: OkHttpClient, private val context: Context) {
    private val _progress = MutableStateFlow<Map<Long, Float>>(emptyMap())

    /** Book id to 0..1 for every download in flight. */
    val progress: StateFlow<Map<Long, Float>> = _progress

    fun fileFor(book: BookEntity): File =
        File(File(context.filesDir, "books"), "${book.id}.${book.format.lowercase()}")

    /** Cancelling the calling coroutine cancels the download and removes the `.part` file. */
    suspend fun download(book: BookEntity): File = withContext(Dispatchers.IO) {
        val dest = fileFor(book).also { it.parentFile!!.mkdirs() }
        val part = File(dest.path + ".part")
        set(book.id, 0f)
        try {
            http.newCall(Request.Builder().url(book.downloadUrl).build()).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                val body = resp.body ?: throw IOException("empty body")
                val total = body.contentLength()
                var done = 0L
                var lastShown = 0f
                val buf = ByteArray(64 * 1024)
                body.byteStream().use { input ->
                    part.outputStream().use { out ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) {
                                val f = done.toFloat() / total
                                if (f - lastShown >= 0.01f) { lastShown = f; set(book.id, f) }
                            }
                        }
                    }
                }
            }
            if (dest.exists()) dest.delete()
            if (!part.renameTo(dest)) throw IOException("could not store the file")
            dest
        } catch (e: Throwable) {
            part.delete()
            throw e
        } finally {
            _progress.value = _progress.value - book.id
        }
    }

    fun remove(book: BookEntity) {
        fileFor(book).delete()
        File(context.cacheDir, "cbr/${book.id}").deleteRecursively()
    }

    private fun set(id: Long, value: Float) {
        _progress.value = _progress.value + (id to value)
    }
}
