package dev.kreader.opds

/** Raw Atom/OPDS structures, exactly as the server sends them. Mapping to app types is in [OpdsMapper]. */
data class OpdsLink(
    val rel: String?,
    val type: String?,
    val href: String,
    val title: String?,
    /** OPDS-PSE `count`: page count. */
    val pageCount: Int?,
    /** OPDS-PSE `lastRead`: the page the server has you on, and when (UTC, no zone suffix). */
    val lastRead: Int? = null,
    val lastReadDate: String? = null,
)

data class OpdsEntry(
    val id: String,
    val title: String,
    val links: List<OpdsLink>,
    val author: String? = null,
)

data class OpdsFeed(
    val id: String,
    val title: String,
    val entries: List<OpdsEntry>,
    val nextHref: String?,
)
