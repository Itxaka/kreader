package dev.kreader.opds

enum class BookFormat { EPUB, PDF, CBZ, CBR }

data class Library(val id: Long, val title: String, val feedUrl: String, val coverUrl: String?)

data class Series(
    val id: Long,
    val libraryId: Long,
    val author: String?,
    val title: String,
    val coverUrl: String?,
    val feedUrl: String,
)

data class Book(
    val id: Long, // chapterId
    val seriesId: Long?,
    val title: String,
    val fileName: String,
    val format: BookFormat,
    val coverUrl: String?,
    val downloadUrl: String,
    val pageCount: Int?,
    /** OPDS-PSE page URL with a `{pageNumber}` placeholder (0-based), or null when the server offers none. */
    val streamUrl: String? = null,
    /** Where the server says you stopped (0-based page) and when, in epoch millis. Null when it has no record. */
    val serverPage: Int? = null,
    val serverReadAt: Long? = null,
)
