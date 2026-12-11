package dev.kreader

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import dev.kreader.data.AppDb
import dev.kreader.data.BookRepository
import dev.kreader.data.KavitaSync
import dev.kreader.data.CatalogRepository
import dev.kreader.data.Downloader
import dev.kreader.epub.PublicationLoader
import dev.kreader.data.SettingsRepository
import dev.kreader.opds.OpdsClient
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class KReaderApp : Application(), ImageLoaderFactory {
    /** Shared with Coil later so covers reuse the same connection pool. */
    val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
    val opds: OpdsClient by lazy { OpdsClient(http) }
    val settings: SettingsRepository by lazy { SettingsRepository(this) }
    val db: AppDb by lazy { AppDb.create(this) }
    val catalog: CatalogRepository by lazy { CatalogRepository(opds, db.catalog()) }

    val publications: PublicationLoader by lazy { PublicationLoader(this) }
    val sync: KavitaSync by lazy { KavitaSync(http, settings) }
    val books: BookRepository by lazy { BookRepository(opds, db.books(), db.catalog(), Downloader(http, this), sync) }

    /** Covers go through the same OkHttp client as the feeds. */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this).okHttpClient(http).crossfade(true).respectCacheHeaders(false).build()
}
