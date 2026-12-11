package dev.kreader.opds

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParser.END_DOCUMENT
import org.xmlpull.v1.XmlPullParser.END_TAG
import org.xmlpull.v1.XmlPullParser.START_TAG
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream

class OpdsParseException(message: String, cause: Throwable? = null) : Exception(message, cause)

object OpdsParser {
    private const val ATOM = "http://www.w3.org/2005/Atom"
    private const val PSE = "http://vaemendis.net/opds-pse/ns"

    fun parse(input: InputStream): OpdsFeed {
        try {
            val p = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
            p.setInput(input, null)
            while (p.eventType != START_TAG) {
                if (p.next() == END_DOCUMENT) throw OpdsParseException("Empty document")
            }
            if (p.namespace != ATOM || p.name != "feed") throw OpdsParseException("Not an Atom feed")
            return readFeed(p)
        } catch (e: OpdsParseException) {
            throw e
        } catch (e: Exception) {
            throw OpdsParseException("Invalid feed: ${e.message}", e)
        }
    }

    private fun readFeed(p: XmlPullParser): OpdsFeed {
        var id = ""
        var title = ""
        var next: String? = null
        val entries = mutableListOf<OpdsEntry>()
        while (p.next() != END_TAG) {
            if (p.eventType != START_TAG) continue
            if (p.namespace != ATOM) { skip(p); continue }
            when (p.name) {
                "id" -> id = text(p)
                "title" -> title = text(p)
                "link" -> {
                    val link = readLink(p)
                    if (link.rel == "next") next = link.href
                }
                "entry" -> entries += readEntry(p)
                else -> skip(p)
            }
        }
        return OpdsFeed(id, title, entries, next)
    }

    private fun readEntry(p: XmlPullParser): OpdsEntry {
        var id = ""
        var title = ""
        var author: String? = null
        val links = mutableListOf<OpdsLink>()
        while (p.next() != END_TAG) {
            if (p.eventType != START_TAG) continue
            if (p.namespace != ATOM) { skip(p); continue }
            when (p.name) {
                "id" -> id = text(p)
                "title" -> title = text(p)
                "link" -> links += readLink(p)
                "author" -> {
                    val name = readAuthor(p)
                    if (author == null) author = name
                }
                else -> skip(p)
            }
        }
        return OpdsEntry(id, title, links, author)
    }

    private fun readAuthor(p: XmlPullParser): String? {
        var name: String? = null
        while (p.next() != END_TAG) {
            if (p.eventType != START_TAG) continue
            if (p.namespace == ATOM && p.name == "name") name = text(p).ifBlank { null } else skip(p)
        }
        return name
    }

    private fun readLink(p: XmlPullParser): OpdsLink {
        val link = OpdsLink(
            rel = p.getAttributeValue(null, "rel"),
            type = p.getAttributeValue(null, "type"),
            href = p.getAttributeValue(null, "href") ?: "",
            title = p.getAttributeValue(null, "title"),
            pageCount = p.getAttributeValue(PSE, "count")?.toIntOrNull(),
            lastRead = p.getAttributeValue(PSE, "lastRead")?.toIntOrNull(),
            lastReadDate = p.getAttributeValue(PSE, "lastReadDate"),
        )
        skip(p)
        return link
    }

    /** Reads the text of the current element and leaves the parser on its end tag. */
    private fun text(p: XmlPullParser): String {
        val sb = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (p.next()) {
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> if (depth == 1) sb.append(p.text)
                START_TAG -> depth++
                END_TAG -> depth--
                END_DOCUMENT -> throw OpdsParseException("Unexpected end of document")
            }
        }
        return sb.toString().trim()
    }

    private fun skip(p: XmlPullParser) {
        var depth = 1
        while (depth > 0) {
            when (p.next()) {
                START_TAG -> depth++
                END_TAG -> depth--
                END_DOCUMENT -> throw OpdsParseException("Unexpected end of document")
            }
        }
    }
}
