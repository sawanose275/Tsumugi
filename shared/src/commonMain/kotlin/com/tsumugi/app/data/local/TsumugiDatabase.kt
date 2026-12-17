package com.tsumugi.app.data.local

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.ConstructedBy
import androidx.room.Dao
import androidx.room.Database
import androidx.room.DeleteColumn
import androidx.room.DeleteTable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.Transaction
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.tsumugi.app.data.model.AppSettings
import com.tsumugi.app.data.model.ExtensionKind
import com.tsumugi.app.data.model.LibraryStatus
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.model.ReadingSubtype
import com.tsumugi.app.data.model.VideoSubtype
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlin.time.Clock

private fun nowEpochMs(): Long = Clock.System.now().toEpochMilliseconds()

@Serializable
@Entity(tableName = "library_items")
data class LibraryEntity(
    @PrimaryKey val id: String,
    val type: MediaType,
    val subtype: VideoSubtype? = null,
    val source: String,
    val title: String,
    val subtitle: String? = null,
    val description: String? = null,
    val coverUrl: String? = null,
    val backdropUrl: String? = null,
    val year: String? = null,
    val rating: String? = null,
    val localUri: String? = null,
    val status: LibraryStatus = LibraryStatus.PLAN,
    val addedAt: Long = nowEpochMs(),
    val updatedAt: Long = nowEpochMs(),
    /** Total chapters / released episodes known at the last update check. */
    @ColumnInfo(defaultValue = "0") val totalUnits: Int = 0,
    /** New chapters / episodes found by the update checker and not yet opened. */
    @ColumnInfo(defaultValue = "0") val newUnits: Int = 0,
    /** Last time the update checker found new units. */
    @ColumnInfo(defaultValue = "0") val lastUpdateAt: Long = 0L,
    /** Last time the item was opened (read / watched). */
    @ColumnInfo(defaultValue = "0") val lastOpenedAt: Long = 0L,
    /** Manga: preferred external source key (used by update checks + details). */
    val preferredSourceKey: String? = null,
    /** Video: resolved IMDb id (used by update checks). */
    val imdbId: String? = null,
    /** Reading format subtype (Mangá, Manhwa, Manhua, HQ, Novel). Null defaults to Mangá. */
    val readingSubtype: ReadingSubtype? = null
)

@Serializable
@Entity(tableName = "progress_entries")
data class ProgressEntity(
    @PrimaryKey val mediaId: String,
    val mediaType: MediaType,
    val title: String,
    val subtitle: String? = null,
    val coverUrl: String? = null,
    val backdropUrl: String? = null,
    val unitLabel: String,
    val position: Long = 0L,
    val duration: Long = 100L,
    val percent: Int = 0,
    val chapterId: String? = null,
    val episodeId: String? = null,
    val updatedAt: Long = nowEpochMs()
)

@Serializable
@Entity(tableName = "extensions")
data class ExtensionEntity(
    @PrimaryKey val id: String,
    val kind: ExtensionKind,
    val name: String,
    val description: String? = null,
    val url: String,
    val version: String? = null,
    val enabled: Boolean = true,
    val builtIn: Boolean = false,
    val addedAt: Long = nowEpochMs()
)

@Serializable
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val sortOrder: Int = 0
)

@Serializable
@Entity(
    tableName = "library_categories",
    primaryKeys = ["libraryId", "categoryId"],
    indices = [Index("categoryId")]
)
data class LibraryCategoryEntity(
    val libraryId: String,
    val categoryId: Long
)

/** One row per (media, chapter/episode) last opened — Mihon-style history. */
@Serializable
@Entity(tableName = "history", indices = [Index("mediaId"), Index("openedAt")])
data class HistoryEntity(
    @PrimaryKey val id: String,
    val mediaId: String,
    val mediaType: MediaType,
    val title: String,
    val coverUrl: String? = null,
    val unitId: String? = null,
    val unitLabel: String,
    val percent: Int = 0,
    val openedAt: Long = nowEpochMs()
)

/** Read / watched state per chapter or episode. */
@Serializable
@Entity(tableName = "unit_state", primaryKeys = ["mediaId", "unitId"])
data class UnitStateEntity(
    val mediaId: String,
    val unitId: String,
    val completed: Boolean = false,
    val position: Long = 0L,
    val updatedAt: Long = nowEpochMs()
)

/** New chapters / episodes discovered by the background library update checker. */
@Entity(tableName = "updates", indices = [Index("mediaId"), Index("foundAt")])
data class UpdateEntity(
    @PrimaryKey val id: String,
    val mediaId: String,
    val mediaType: MediaType,
    val title: String,
    val coverUrl: String? = null,
    val unitId: String,
    val unitLabel: String,
    val foundAt: Long = nowEpochMs(),
    val seen: Boolean = false
)

enum class DownloadKind { VIDEO_DIRECT, VIDEO_HLS, MANGA_CHAPTER }

enum class DownloadStatus(val label: String) {
    QUEUED("Na fila"),
    RUNNING("Baixando"),
    PAUSED("Pausado"),
    FAILED("Falhou"),
    COMPLETED("Concluído")
}

@Entity(tableName = "downloads", indices = [Index("mediaId"), Index("status")])
data class DownloadEntity(
    @PrimaryKey val id: String,
    val kind: DownloadKind,
    val mediaId: String,
    val mediaType: MediaType,
    val title: String,
    val coverUrl: String? = null,
    val unitId: String,
    val unitLabel: String,
    val sourceName: String,
    /** Video: stream URL. Manga: chapter id understood by the source engine. */
    val url: String,
    val headersJson: String? = null,
    val subtitleUrl: String? = null,
    val subtitleLang: String? = null,
    /** Manga: chapter source kind (e.g. `extjar:...`). */
    val sourceKind: String? = null,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Int = 0,
    val bytesDone: Long = 0L,
    val bytesTotal: Long = 0L,
    val itemsDone: Int = 0,
    val itemsTotal: Int = 0,
    val localPath: String? = null,
    val localSubtitlePath: String? = null,
    val error: String? = null,
    val sortOrder: Long = nowEpochMs(),
    val createdAt: Long = nowEpochMs(),
    val completedAt: Long = 0L
)

@Dao
interface LibraryDao {
    @Query("SELECT * FROM library_items WHERE id = :mediaId")
    fun observeItem(mediaId: String): Flow<LibraryEntity?>

    @Query("SELECT * FROM library_items ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<LibraryEntity>>

    @Query("SELECT * FROM library_items ORDER BY updatedAt DESC")
    suspend fun getAll(): List<LibraryEntity>

    @Query("SELECT * FROM library_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): LibraryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: LibraryEntity)

    @Query("UPDATE library_items SET newUnits = 0, lastOpenedAt = :now WHERE id = :id")
    suspend fun markOpened(id: String, now: Long = nowEpochMs())

    @Query("UPDATE library_items SET status = :status, updatedAt = :now WHERE id IN (:ids)")
    suspend fun setStatus(ids: List<String>, status: LibraryStatus, now: Long = nowEpochMs())

    @Query("UPDATE library_items SET readingSubtype = :subtype, updatedAt = :now WHERE id = :id")
    suspend fun updateReadingSubtype(id: String, subtype: ReadingSubtype?, now: Long = nowEpochMs())

    @Query("DELETE FROM library_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM library_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM library_items")
    suspend fun clearAll()
}

@Dao
interface ProgressDao {
    @Query("SELECT * FROM progress_entries WHERE mediaId = :mediaId")
    fun observeItem(mediaId: String): Flow<ProgressEntity?>

    @Query("SELECT * FROM progress_entries ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ProgressEntity>>

    @Query("SELECT * FROM progress_entries ORDER BY updatedAt DESC")
    suspend fun getAll(): List<ProgressEntity>

    @Query("SELECT * FROM progress_entries WHERE mediaId = :mediaId LIMIT 1")
    suspend fun getByMediaId(mediaId: String): ProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: ProgressEntity)

    @Query("DELETE FROM progress_entries WHERE mediaId = :mediaId")
    suspend fun deleteByMediaId(mediaId: String)

    @Query("DELETE FROM progress_entries")
    suspend fun clearAll()
}

@Dao
interface ExtensionDao {
    @Query("SELECT * FROM extensions ORDER BY addedAt ASC")
    fun observeAll(): Flow<List<ExtensionEntity>>

    @Query("SELECT * FROM extensions ORDER BY addedAt ASC")
    suspend fun getAll(): List<ExtensionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(ext: ExtensionEntity)

    @Query("DELETE FROM extensions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM extensions")
    suspend fun clearAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM library_categories WHERE libraryId = :mediaId")
    fun observeItem(mediaId: String): Flow<List<LibraryCategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, id ASC")
    suspend fun getAll(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(category: CategoryEntity): Long

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategory(id: Long)

    @Query("DELETE FROM library_categories WHERE categoryId = :id")
    suspend fun clearCategoryLinks(id: Long)

    @Transaction
    suspend fun delete(id: Long) {
        clearCategoryLinks(id)
        deleteCategory(id)
    }

    @Query("SELECT * FROM library_categories")
    fun observeLinks(): Flow<List<LibraryCategoryEntity>>

    @Query("SELECT * FROM library_categories")
    suspend fun getLinks(): List<LibraryCategoryEntity>

    @Query("SELECT categoryId FROM library_categories WHERE libraryId = :libraryId")
    suspend fun categoriesOf(libraryId: String): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLinks(links: List<LibraryCategoryEntity>)

    @Query("DELETE FROM library_categories WHERE libraryId IN (:libraryIds)")
    suspend fun clearLinksOf(libraryIds: List<String>)

    @Transaction
    suspend fun setCategories(libraryIds: List<String>, categoryIds: List<Long>) {
        clearLinksOf(libraryIds)
        insertLinks(libraryIds.flatMap { lid -> categoryIds.map { LibraryCategoryEntity(lid, it) } })
    }
}

data class ActivityStamp(val openedAt: Long, val finished: Boolean)

@Dao
interface HistoryDao {
    @Query("SELECT openedAt, (mediaType = 'MANGA' AND percent >= 90) AS finished FROM history ORDER BY openedAt DESC")
    fun observeActivity(): Flow<List<ActivityStamp>>

    @Query("SELECT COUNT(*) FROM (SELECT 1 FROM history LIMIT 500)")
    fun observeVisibleCount(): Flow<Int>

    @Query("SELECT * FROM history ORDER BY openedAt DESC LIMIT 500")
    fun observeAll(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history ORDER BY openedAt DESC")
    suspend fun getAll(): List<HistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: HistoryEntity)

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM history WHERE mediaId = :mediaId")
    suspend fun deleteByMediaId(mediaId: String)

    @Query("DELETE FROM history")
    suspend fun clearAll()
}

@Dao
interface UnitStateDao {
    @Query("SELECT completed FROM unit_state WHERE mediaId = :mediaId AND unitId = :unitId")
    suspend fun isCompleted(mediaId: String, unitId: String): Boolean?

    @Query("SELECT * FROM unit_state WHERE mediaId = :mediaId")
    fun observeFor(mediaId: String): Flow<List<UnitStateEntity>>

    @Query("SELECT * FROM unit_state WHERE mediaId = :mediaId")
    suspend fun getFor(mediaId: String): List<UnitStateEntity>

    @Query("SELECT * FROM unit_state")
    fun observeAll(): Flow<List<UnitStateEntity>>

    @Query("SELECT * FROM unit_state")
    suspend fun getAll(): List<UnitStateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: UnitStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(states: List<UnitStateEntity>)

    @Query("DELETE FROM unit_state WHERE mediaId = :mediaId AND unitId IN (:unitIds)")
    suspend fun clear(mediaId: String, unitIds: List<String>)
}

@Dao
interface UpdateDao {
    @Query("SELECT COUNT(*) FROM (SELECT seen FROM updates ORDER BY foundAt DESC LIMIT 300) WHERE seen = 0")
    fun observeUnseenCount(): Flow<Int>

    @Query("SELECT * FROM updates ORDER BY foundAt DESC LIMIT 300")
    fun observeAll(): Flow<List<UpdateEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<UpdateEntity>)

    @Query("UPDATE updates SET seen = 1 WHERE mediaId = :mediaId AND seen = 0")
    suspend fun markSeenFor(mediaId: String)

    @Query("UPDATE updates SET seen = 1")
    suspend fun markAllSeen()

    @Query("DELETE FROM updates WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM updates")
    suspend fun clearAll()
}

data class DownloadSummary(val mediaId: String, val status: DownloadStatus)

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads WHERE status IN ('QUEUED', 'RUNNING') ORDER BY sortOrder ASC")
    suspend fun getActive(): List<DownloadEntity>

    @Query("SELECT mediaId, status FROM downloads WHERE status IN ('QUEUED', 'RUNNING', 'COMPLETED')")
    fun observeSummary(): Flow<List<DownloadSummary>>

    @Query("SELECT * FROM downloads WHERE mediaId = :mediaId ORDER BY sortOrder ASC")
    fun observeItem(mediaId: String): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads ORDER BY sortOrder ASC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads ORDER BY sortOrder ASC")
    suspend fun getAll(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE status = 'QUEUED' ORDER BY sortOrder ASC LIMIT 1")
    suspend fun nextQueued(): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE mediaId = :mediaId AND unitId = :unitId AND status = 'COMPLETED' LIMIT 1")
    suspend fun completedFor(mediaId: String, unitId: String): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DownloadEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(item: DownloadEntity): Long

    @Query("UPDATE downloads SET status = :status, error = :error WHERE id = :id")
    suspend fun setStatus(id: String, status: DownloadStatus, error: String? = null)

    @Query("UPDATE downloads SET progress = :progress, bytesDone = :bytesDone, bytesTotal = :bytesTotal, itemsDone = :itemsDone, itemsTotal = :itemsTotal WHERE id = :id AND status = 'RUNNING'")
    suspend fun setProgress(id: String, progress: Int, bytesDone: Long, bytesTotal: Long, itemsDone: Int, itemsTotal: Int)

    @Query("UPDATE downloads SET status = 'QUEUED', error = NULL WHERE status IN ('RUNNING')")
    suspend fun requeueInterrupted()

    @Query("UPDATE downloads SET status = 'PAUSED' WHERE status IN ('QUEUED', 'RUNNING')")
    suspend fun pauseAll()

    @Query("UPDATE downloads SET status = 'QUEUED', error = NULL WHERE status IN ('PAUSED', 'FAILED')")
    suspend fun resumeAll()

    @Query("UPDATE downloads SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun setSortOrder(id: String, sortOrder: Long)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)
}

@DeleteTable(tableName = "book_annotations")
@DeleteColumn(tableName = "library_items", columnName = "epubUrl")
class TsumugiMigration2To3Spec : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) {
        connection.execSQL("DELETE FROM library_items WHERE type = 'BOOK'")
        connection.execSQL("DELETE FROM progress_entries WHERE mediaType = 'BOOK'")
        connection.execSQL("DELETE FROM history WHERE mediaType = 'BOOK'")
        connection.execSQL("DELETE FROM updates WHERE mediaType = 'BOOK'")
        connection.execSQL("DELETE FROM downloads WHERE mediaType = 'BOOK'")
        connection.execSQL("DELETE FROM extensions WHERE kind = 'OPDS'")
    }
}

@DeleteTable(tableName = "library_chapter_index")
class RemoveUnreadIndex : AutoMigrationSpec

@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object TsumugiDatabaseConstructor : RoomDatabaseConstructor<TsumugiDatabase> {
    override fun initialize(): TsumugiDatabase
}

@Database(
    entities = [
        LibraryEntity::class,
        ProgressEntity::class,
        ExtensionEntity::class,
        CategoryEntity::class,
        LibraryCategoryEntity::class,
        HistoryEntity::class,
        UnitStateEntity::class,
        UpdateEntity::class,
        DownloadEntity::class
    ],
    version = 6,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3, spec = TsumugiMigration2To3Spec::class),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6, spec = RemoveUnreadIndex::class)
    ]
)
@ConstructedBy(TsumugiDatabaseConstructor::class)
abstract class TsumugiDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun progressDao(): ProgressDao
    abstract fun extensionDao(): ExtensionDao
    abstract fun categoryDao(): CategoryDao
    abstract fun historyDao(): HistoryDao
    abstract fun unitStateDao(): UnitStateDao
    abstract fun updateDao(): UpdateDao
    abstract fun downloadDao(): DownloadDao
}

@Serializable
data class TsumugiBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: Long = nowEpochMs(),
    val library: List<LibraryEntity> = emptyList(),
    val progress: List<ProgressEntity> = emptyList(),
    val extensions: List<ExtensionEntity> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val categories: List<CategoryEntity> = emptyList(),
    val libraryCategories: List<LibraryCategoryEntity> = emptyList(),
    val history: List<HistoryEntity> = emptyList(),
    val unitStates: List<UnitStateEntity> = emptyList(),
    val enabledRepoKeys: Set<String> = emptySet(),
    val enabledJarKeys: Set<String> = emptySet()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 4
    }
}

object DefaultSeedExtensions {
    val items: List<ExtensionEntity> = emptyList()
}
