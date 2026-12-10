package dev.kreader.epub

import android.content.Context
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import java.io.File
import java.io.IOException

/** Opens an EPUB file from app storage as a Readium [Publication]. */
class PublicationLoader(context: Context) {
    private val http = DefaultHttpClient()
    private val assets = AssetRetriever(context.contentResolver, http)
    private val opener = PublicationOpener(
        publicationParser = DefaultPublicationParser(context, http, assets, null),
    )

    suspend fun open(file: File): Publication {
        val asset = assets.retrieve(file).getOrElse { throw IOException("cannot read file: $it") }
        return opener.open(asset, allowUserInteraction = false).getOrElse { throw IOException("cannot open book: $it") }
    }
}
