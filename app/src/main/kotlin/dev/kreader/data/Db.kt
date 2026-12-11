package dev.kreader.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "library")
data class LibraryEntity(@PrimaryKey val id: Long, val title: String, val feedUrl: String, val coverUrl: String?)

data class LibraryCover(val libraryId: Long, val coverUrl: String)

@Entity(tableName = "series")
data class SeriesEntity(
    @PrimaryKey val id: Long,
    val libraryId: Long,
    val title: String,
    val author: String?,
    val coverUrl: String?,
    val feedUrl: String,
    /** Epoch millis of the last time any book of this series was opened. Local only. */
    val lastOpenedAt: Long? = null,
)

@Entity(tableName = "book")
data class BookEntity(
    @PrimaryKey val id: Long, // chapterId
    val seriesId: Long,
    /** Position in the series feed, so the grid keeps the server's order. */
    val sortIndex: Int,
    val title: String,
    val fileName: String,
    val format: String, // BookFormat name
    val coverUrl: String?,
    val downloadUrl: String,
    val pageCount: Int?,
    val streamUrl: String? = null,
    val localPath: String? = null,
    /** 0..1 */
    val progress: Float = 0f,
    /** Format-specific: page index for comics and PDF, a locator for EPUB. */
    val position: String? = null,
    val lastOpenedAt: Long? = null,
)

@Dao
interface BookDao {
    @Query("SELECT * FROM book WHERE progress > 0 AND progress < 0.98 ORDER BY lastOpenedAt DESC LIMIT 1")
    fun inProgress(): Flow<List<BookEntity>>

    @Query("SELECT * FROM book WHERE seriesId = :seriesId ORDER BY sortIndex")
    fun books(seriesId: Long): Flow<List<BookEntity>>

    @Query("SELECT * FROM book WHERE seriesId = :seriesId ORDER BY sortIndex")
    suspend fun booksOnce(seriesId: Long): List<BookEntity>

    @Query("SELECT * FROM book WHERE id = :id")
    suspend fun book(id: Long): BookEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(book: BookEntity)

    @Query("DELETE FROM book WHERE seriesId = :seriesId AND localPath IS NULL AND id NOT IN (:keep)")
    suspend fun deleteStale(seriesId: Long, keep: List<Long>)

    @Query("UPDATE book SET localPath = :path WHERE id = :id")
    suspend fun setLocalPath(id: Long, path: String?)

    @Query("UPDATE book SET progress = :progress, position = :position, lastOpenedAt = :at WHERE id = :id")
    suspend fun setProgress(id: Long, progress: Float, position: String?, at: Long)

    @Query("UPDATE book SET lastOpenedAt = :at WHERE id = :id")
    suspend fun touch(id: Long, at: Long)

    @Query("SELECT * FROM book WHERE localPath IS NOT NULL")
    suspend fun downloaded(): List<BookEntity>

    @Query("SELECT * FROM book WHERE localPath IS NOT NULL ORDER BY title COLLATE NOCASE")
    fun downloadedFlow(): Flow<List<BookEntity>>

    @Query("DELETE FROM book")
    suspend fun clear()

    /** Refreshes server fields from the feed and keeps everything local (file, progress, last opened). */
    @Transaction
    suspend fun upsertFeed(seriesId: Long, items: List<BookEntity>) {
        for (n in items) {
            val old = book(n.id)
            // The server's place wins only when it is newer than ours and on a different page.
            val serverNewer = old != null && n.lastOpenedAt != null && n.lastOpenedAt > (old.lastOpenedAt ?: 0L) && n.position != old.position
            insert(
                when {
                    old == null -> n
                    serverNewer -> n.copy(localPath = old.localPath)
                    else -> n.copy(localPath = old.localPath, progress = old.progress, position = old.position, lastOpenedAt = old.lastOpenedAt)
                },
            )
        }
        deleteStale(seriesId, items.map { it.id }.ifEmpty { listOf(-1L) })
    }
}

@Dao
interface CatalogDao {
    @Query("SELECT * FROM library ORDER BY title COLLATE NOCASE")
    fun libraries(): Flow<List<LibraryEntity>>

    /** Series covers in a stable order, for the collage on a library tile. */
    @Query("SELECT libraryId, coverUrl FROM series WHERE coverUrl IS NOT NULL ORDER BY libraryId, title COLLATE NOCASE")
    fun seriesCovers(): Flow<List<LibraryCover>>

    @Query("SELECT * FROM library WHERE id = :id")
    suspend fun library(id: Long): LibraryEntity?

    /** [lib] 0 means every library. Last opened first, then by title. */
    @Query(
        """SELECT * FROM series
           WHERE (:lib = 0 OR libraryId = :lib)
             AND (:q = '' OR title LIKE '%' || :q || '%' OR author LIKE '%' || :q || '%'
                  OR id IN (SELECT seriesId FROM book WHERE title LIKE '%' || :q || '%'))
           ORDER BY (lastOpenedAt IS NULL), lastOpenedAt DESC, title COLLATE NOCASE""",
    )
    fun series(lib: Long, q: String): Flow<List<SeriesEntity>>

    @Query("SELECT * FROM series WHERE id = :id")
    suspend fun seriesById(id: Long): SeriesEntity?

    @Query("SELECT id, lastOpenedAt FROM series WHERE lastOpenedAt IS NOT NULL")
    suspend fun openedTimes(): List<OpenedAt>

    @Query("UPDATE series SET lastOpenedAt = :at WHERE id = :id")
    suspend fun markOpened(id: Long, at: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLibraries(items: List<LibraryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSeries(items: List<SeriesEntity>)

    @Query("DELETE FROM library")
    suspend fun clearLibraries()

    @Query("DELETE FROM series")
    suspend fun clearSeries()

    /** Replaces the whole catalogue in one transaction, keeping local last-opened times. */
    @Transaction
    suspend fun replaceCatalog(libs: List<LibraryEntity>, series: List<SeriesEntity>) {
        val opened = openedTimes().associate { it.id to it.lastOpenedAt }
        clearLibraries()
        clearSeries()
        insertLibraries(libs)
        insertSeries(series.map { it.copy(lastOpenedAt = opened[it.id]) })
    }
}

data class OpenedAt(val id: Long, val lastOpenedAt: Long?)

/** Adds the stream link without touching downloads or reading progress. */
val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE book ADD COLUMN streamUrl TEXT")
    }
}

@Database(entities = [LibraryEntity::class, SeriesEntity::class, BookEntity::class], version = 3, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun catalog(): CatalogDao
    abstract fun books(): BookDao

    companion object {
        fun create(context: Context): AppDb = Room.databaseBuilder(context, AppDb::class.java, "kreader.db").addMigrations(MIGRATION_2_3).fallbackToDestructiveMigration().build()
    }
}
