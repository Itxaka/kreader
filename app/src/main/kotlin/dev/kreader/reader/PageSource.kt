package dev.kreader.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import dev.kreader.data.BookEntity
import dev.kreader.opds.BookFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.zhanghai.android.libarchive.Archive
import me.zhanghai.android.libarchive.ArchiveEntry
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.util.concurrent.TimeUnit
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.util.zip.ZipException
import java.util.zip.ZipFile

/** The pages of one comic, in reading order. */
interface PageSource : Closeable {
    val count: Int

    /** A bitmap at least [maxWidth] px wide when the image is that big, or null if the page cannot be decoded. */
    suspend fun load(index: Int, maxWidth: Int): Bitmap?
}

private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif")

internal fun isImageName(path: String): Boolean {
    val file = path.substringAfterLast('/')
    if (file.startsWith("._") || path.startsWith("__MACOSX")) return false
    return file.substringAfterLast('.', "").lowercase() in imageExtensions
}

internal fun decode(open: () -> InputStream, maxWidth: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return open().use { BitmapFactory.decodeStream(it, null, options) }
}

abstract class BasePageSource : PageSource {
    private val cache = object : LruCache<Int, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: Int, value: Bitmap) = value.byteCount
    }

    /** Produces the bitmap for one page. Runs on an IO thread. */
    protected abstract fun render(index: Int, maxWidth: Int): Bitmap?

    override suspend fun load(index: Int, maxWidth: Int): Bitmap? {
        cache.get(index)?.let { return it }
        val bitmap = withContext(Dispatchers.IO) { runCatching { render(index, maxWidth) }.getOrNull() }
        if (bitmap != null) cache.put(index, bitmap)
        return bitmap
    }
}

class ZipPageSource(file: File) : BasePageSource() {
    private val zip = ZipFile(file)
    private val entries = zip.entries().asSequence()
        .filter { !it.isDirectory && isImageName(it.name) }
        .sortedWith(compareBy(NaturalOrder) { it.name })
        .toList()

    override val count get() = entries.size
    override fun render(index: Int, maxWidth: Int): Bitmap? = decode({ zip.getInputStream(entries[index]) }, maxWidth)
    override fun close() = zip.close()
}

class FilesPageSource(private val files: List<File>) : BasePageSource() {
    override val count get() = files.size
    override fun render(index: Int, maxWidth: Int): Bitmap? = decode({ files[index].inputStream() }, maxWidth)
    override fun close() {}
}

/**
 * Pages fetched one by one from the server (OPDS-PSE), nothing stored but a small in-memory cache.
 * The server renders PDF pages itself, so a 600 MB PDF costs about a megabyte per page read.
 */
class StreamPageSource(http: OkHttpClient, private val template: String, override val count: Int) : BasePageSource() {
    // The server can take a while to render the first page of a big PDF.
    private val client = http.newBuilder().readTimeout(120, TimeUnit.SECONDS).build()

    override fun render(index: Int, maxWidth: Int): Bitmap? {
        val request = Request.Builder().url(template.replace("{pageNumber}", index.toString())).build()
        val bytes = client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.bytes() ?: return null
        }
        return decode({ ByteArrayInputStream(bytes) }, maxWidth)
    }

    override fun close() {}
}

/** One PDF page per screen, drawn by the platform renderer. It only opens one page at a time, hence the lock. */
class PdfPageSource(file: File) : BasePageSource() {
    private val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(descriptor)
    private val lock = Any()

    override val count: Int = renderer.pageCount

    override fun render(index: Int, maxWidth: Int): Bitmap? = synchronized(lock) {
        renderer.openPage(index).use { page ->
            // Render a bit larger than the screen so pinch zoom stays sharp.
            val width = (maxWidth * 1.5f).toInt().coerceIn(1, 2400)
            val height = (width.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                it.eraseColor(Color.WHITE)
                page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
        }
    }

    override fun close() {
        synchronized(lock) {
            renderer.close()
            descriptor.close()
        }
    }
}

/** Unpacks RAR (4 and 5) and anything else libarchive reads into numbered image files. */
object ArchiveUnpacker {
    fun unpack(archive: File, outDir: File): List<File> {
        val marker = File(outDir, ".done")
        if (marker.exists()) return outDir.listFiles { f -> f.name != ".done" }!!.sortedBy { it.name }
        outDir.deleteRecursively()
        outDir.mkdirs()

        val extracted = mutableListOf<Pair<String, File>>()
        val a = Archive.readNew()
        try {
            Archive.readSupportFormatAll(a)
            Archive.readSupportFilterAll(a)
            Archive.readOpenFileName(a, archive.path.toByteArray(), 64 * 1024)
            var n = 0
            while (true) {
                val entry = Archive.readNextHeader(a)
                if (entry == 0L) break
                if ((ArchiveEntry.filetype(entry) and ArchiveEntry.AE_IFMT) != ArchiveEntry.AE_IFREG) continue
                val name = ArchiveEntry.pathnameUtf8(entry) ?: continue
                if (!isImageName(name)) continue
                val tmp = File(outDir, "tmp${n++}")
                val mode = ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE or ParcelFileDescriptor.MODE_WRITE_ONLY
                ParcelFileDescriptor.open(tmp, mode).use { Archive.readDataIntoFd(a, it.fd) }
                extracted += name to tmp
            }
        } finally {
            runCatching { Archive.readClose(a) }
            runCatching { Archive.readFree(a) }
        }

        val pages = extracted.sortedWith(compareBy(NaturalOrder) { it.first }).mapIndexed { i, (name, tmp) ->
            File(outDir, "%05d.%s".format(i, name.substringAfterLast('.').lowercase())).also { tmp.renameTo(it) }
        }
        marker.writeText("ok")
        return pages
    }
}

/** Picks the reader by what is inside the file, not what the extension claims: a ".cbz" is often a RAR. */
suspend fun openPages(context: Context, book: BookEntity, file: File): PageSource = withContext(Dispatchers.IO) {
    fun unpacked() = FilesPageSource(ArchiveUnpacker.unpack(file, File(context.cacheDir, "cbr/${book.id}")))
    when (BookFormat.valueOf(book.format)) {
        BookFormat.CBZ -> try { ZipPageSource(file) } catch (e: ZipException) { unpacked() }
        BookFormat.CBR -> unpacked()
        BookFormat.PDF -> PdfPageSource(file)
        BookFormat.EPUB -> error("EPUB has its own reader")
    }
}
