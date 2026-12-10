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
)
