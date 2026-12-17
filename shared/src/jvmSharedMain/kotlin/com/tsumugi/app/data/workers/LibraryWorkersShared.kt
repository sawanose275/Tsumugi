package com.tsumugi.app.data.workers

import android.content.Context
import androidx.core.content.edit
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.extensions.AnimeNames
import com.tsumugi.app.data.local.TsumugiBackupPayload
import com.tsumugi.app.data.local.UpdateEntity
import com.tsumugi.app.data.model.ChapterGuide
import com.tsumugi.app.data.model.MangaChapter
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.model.VideoSubtype
import com.tsumugi.app.platform.platformDatabaseTransaction
import com.tsumugi.app.platform.platformPostUpdatesNotification
import com.tsumugi.app.platform.platformRunLibraryUpdateNow
import com.tsumugi.app.platform.platformScheduleLibraryUpdates
import com.tsumugi.app.platform.platformScheduleLocalSnapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object LocalSnapshots {
    private val lock = Mutex()
    private const val work = "library.snapshots.daily"
    private val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private fun dir(context: Context) = File(context.noBackupFilesDir, "snapshots")

    fun list(context: Context): List<File> = dir(context).listFiles().orEmpty()
        .filter { it.isFile && it.extension == "json" }.sortedByDescending { it.name }

    fun schedule(context: Context, enabled: Boolean) {
        context.getSharedPreferences(work, 0).edit { putBoolean("active", enabled) }
        platformScheduleLocalSnapshots(context, enabled)
    }

    fun enabled(context: Context): Boolean = context.getSharedPreferences(work, 0).getBoolean("active", false)

    suspend fun create(context: Context, c: TsumugiContainer) = withContext(Dispatchers.IO) {
        lock.withLock {
            val db = c.database
            val payload = platformDatabaseTransaction(db) {
                TsumugiBackupPayload(
                    library = db.libraryDao().getAll(),
                    progress = db.progressDao().getAll(),
                    history = db.historyDao().getAll(),
                    categories = db.categoryDao().getAll(),
                    libraryCategories = db.categoryDao().getLinks(),
                    unitStates = db.unitStateDao().getAll(),
                    settings = c.settingsStore.settings.value
                )
            }
            val folder = dir(context).apply { mkdirs() }
            val temp = File(folder, "snapshot.tmp")
            temp.writeText(codec.encodeToString(payload))
            check(temp.renameTo(File(folder, "${payload.exportedAt}.json")))
            list(context).drop(7).forEach { it.delete() }
        }
    }

    suspend fun restore(file: File, c: TsumugiContainer) = withContext(Dispatchers.IO) {
        lock.withLock {
            val data = codec.decodeFromString<TsumugiBackupPayload>(file.readText())
            require(data.schemaVersion in 1..TsumugiBackupPayload.CURRENT_SCHEMA_VERSION)
            val db = c.database
            platformDatabaseTransaction(db) {
                data.library.forEach { db.libraryDao().upsert(it) }
                data.progress.forEach { db.progressDao().upsert(it) }
                data.categories.forEach { db.categoryDao().upsert(it) }
                db.categoryDao().insertLinks(data.libraryCategories)
                data.history.forEach { db.historyDao().upsert(it) }
                db.unitStateDao().upsertAll(data.unitStates)
            }
            c.settingsStore.update { data.settings }
            c.catalogRepo.clearShelfCache()
        }
    }
}

object LibraryUpdateManager {
    const val CHANNEL_ID = "tsumugi_updates"

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    internal fun setChecking(running: Boolean) {
        _isChecking.value = running
    }

    fun schedulePeriodic(context: Context, intervalHours: Int, wifiOnly: Boolean) {
        platformScheduleLibraryUpdates(context, intervalHours, wifiOnly)
    }

    fun runNow(context: Context) {
        platformRunLibraryUpdateNow(context)
    }
}

object LibraryUpdateRunner {
    suspend fun run(
        context: Context,
        container: TsumugiContainer,
        isStopped: () -> Boolean = { false }
    ): Int {
        LibraryUpdateManager.setChecking(true)
        var totalNew = 0
        try {
            val settings = container.settingsStore.settings.value
            val allItems = container.database.libraryDao().getAll()
            val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val enabledMangaSources = container.externalJarEngine.getEnabledSources()

            for (item in allItems) {
                if (isStopped()) break
                val now = System.currentTimeMillis()
                when (item.type) {
                    MediaType.MANGA -> {
                        if (item.source == "local-cbz") continue
                        val sourceChapters = runCatching {
                            withTimeoutOrNull(15_000L) {
                                when {
                                    container.externalRepoEngine.isRepoMangaMediaId(item.id) -> {
                                        container.externalRepoEngine.fetchMangaDetailsAndChapters(item.id).second
                                    }
                                    container.externalJarEngine.isExternalJarMediaId(item.id) -> {
                                        val (_, chs) = container.externalJarEngine.fetchDetailsAndChapters(item.id)
                                        if (chs.isNotEmpty()) chs
                                        else container.externalJarEngine.sourceFromMediaId(item.id)?.let { src ->
                                            container.externalJarEngine.fetchChaptersByTitle(src, item.title)
                                        }.orEmpty()
                                    }
                                    !item.preferredSourceKey.isNullOrBlank() -> {
                                        val jarSrc = container.externalJarEngine.findSourceByKey(item.preferredSourceKey)
                                        if (jarSrc != null) {
                                            container.externalJarEngine.fetchChaptersByTitle(jarSrc, item.title)
                                        } else {
                                            val repoSrc = container.externalRepoEngine.getEnabledMangaExtensions(hideNsfw = settings.hideNsfwExtensions)
                                                .firstOrNull { it.key == item.preferredSourceKey }
                                            if (repoSrc != null) container.externalRepoEngine.fetchMangaChaptersByTitle(repoSrc, item.title)
                                            else emptyList()
                                        }
                                    }
                                    else -> {
                                        var found = emptyList<MangaChapter>()
                                        for (src in enabledMangaSources.take(3)) {
                                            val chs = runCatching {
                                                container.externalJarEngine.fetchChaptersByTitle(src, item.title)
                                            }.getOrDefault(emptyList())
                                            if (chs.isNotEmpty()) {
                                                found = chs
                                                break
                                            }
                                        }
                                        if (found.isEmpty()) {
                                            val enabledRepos = container.externalRepoEngine.getEnabledMangaExtensions(hideNsfw = settings.hideNsfwExtensions)
                                            for (repoExt in enabledRepos.take(3)) {
                                                val chs = runCatching {
                                                    container.externalRepoEngine.fetchMangaChaptersByTitle(repoExt, item.title)
                                                }.getOrDefault(emptyList())
                                                if (chs.isNotEmpty()) {
                                                    found = chs
                                                    break
                                                }
                                            }
                                        }
                                        found
                                    }
                                }
                            }
                        }.getOrNull().orEmpty()

                        val chapters = ChapterGuide(sourceChapters).chapters()
                        if (chapters.isEmpty()) continue
                        val prevTotal = item.totalUnits
                        if (prevTotal > 0 && chapters.size > prevTotal) {
                            val diff = (chapters.size - prevTotal).coerceAtMost(20)
                            val newest = chapters.take(diff)
                            val updates = newest.map { ch ->
                                val label = ch.chapterNumber?.let { "Cap. $it · ${ch.title}" } ?: ch.title
                                UpdateEntity(
                                    id = "${item.id}|${ch.id}",
                                    mediaId = item.id,
                                    mediaType = MediaType.MANGA,
                                    title = item.title,
                                    coverUrl = item.coverUrl,
                                    unitId = ch.id,
                                    unitLabel = label,
                                    foundAt = now,
                                    seen = false
                                )
                            }
                            container.database.updateDao().insertAll(updates)
                            container.database.libraryDao().upsert(
                                item.copy(
                                    totalUnits = chapters.size,
                                    newUnits = item.newUnits + diff,
                                    lastUpdateAt = now,
                                    updatedAt = now
                                )
                            )
                            totalNew += diff
                        } else if (prevTotal != chapters.size) {
                            container.database.libraryDao().upsert(item.copy(totalUnits = chapters.size))
                        }
                    }

                    MediaType.VIDEO -> {
                        if (item.subtype == VideoSubtype.MOVIE) continue
                        if (container.externalRepoEngine.isRepoAnimeMediaId(item.id)) {
                            val (_, repoEps) = runCatching {
                                withTimeoutOrNull(15_000L) {
                                    container.externalRepoEngine.fetchAnimeDetailsAndEpisodes(item.id)
                                }
                            }.getOrNull() ?: continue
                            if (repoEps.isEmpty()) continue
                            val prevTotal = item.totalUnits
                            if (prevTotal > 0 && repoEps.size > prevTotal) {
                                val diff = (repoEps.size - prevTotal).coerceAtMost(20)
                                val newest = repoEps.takeLast(diff).reversed()
                                val updates = newest.map { ep ->
                                    val label = "T${ep.season} · E${ep.episode.toString().padStart(2, '0')} · ${ep.title}"
                                    UpdateEntity(
                                        id = "${item.id}|${ep.id}",
                                        mediaId = item.id,
                                        mediaType = MediaType.VIDEO,
                                        title = item.title,
                                        coverUrl = item.coverUrl,
                                        unitId = ep.id,
                                        unitLabel = label,
                                        foundAt = now,
                                        seen = false
                                    )
                                }
                                container.database.updateDao().insertAll(updates)
                                container.database.libraryDao().upsert(
                                    item.copy(
                                        totalUnits = repoEps.size,
                                        newUnits = item.newUnits + diff,
                                        lastUpdateAt = now,
                                        updatedAt = now
                                    )
                                )
                                totalNew += diff
                            } else if (prevTotal != repoEps.size) {
                                container.database.libraryDao().upsert(item.copy(totalUnits = repoEps.size))
                            }
                            continue
                        }

                        var aniCatalog = container.catalogRepo.getCachedItem(item.id)
                        if (aniCatalog == null && (item.id.startsWith("al-anime-") || item.id.startsWith("mal-anime-"))) {
                            aniCatalog = withTimeoutOrNull(6_000L) {
                                container.catalogRepo.fetchAniListById(item.id)
                            }
                        }
                        if (aniCatalog?.format.equals("MOVIE", ignoreCase = true)) continue

                        val imdb = item.imdbId
                            ?: item.id.takeIf { it.startsWith("tt") }
                            ?: runCatching {
                                withTimeoutOrNull(10_000L) {
                                    if (item.subtype == VideoSubtype.ANIME) {
                                        val names = AnimeNames(
                                            aniCatalog?.title ?: item.title,
                                            aniCatalog?.alternateTitles.orEmpty(),
                                            isMovie = false
                                        )
                                        container.catalogRepo.resolveAnimeId(
                                            names,
                                            preferredKind = "series",
                                            year = aniCatalog?.year ?: item.year
                                        )?.first
                                    } else {
                                        container.catalogRepo.resolveImdbIdByTitle(item.title, "series")
                                    }
                                }
                            }.getOrNull()
                            ?: continue

                        val meta = runCatching {
                            withTimeoutOrNull(12_000L) {
                                container.catalogRepo.fetchCinemetaMeta("series", imdb)
                            }
                        }.getOrNull() ?: continue

                        val released = meta.episodes.filter { ep ->
                            ep.season > 0 && (ep.released.isNullOrBlank() || ep.released.take(10) <= todayIso)
                        }
                        if (released.isEmpty()) continue

                        val prevTotal = item.totalUnits
                        if (prevTotal > 0 && released.size > prevTotal) {
                            val diff = (released.size - prevTotal).coerceAtMost(20)
                            val newest = released.takeLast(diff).reversed()
                            val updates = newest.map { ep ->
                                val label = "T${ep.season} · E${ep.episode.toString().padStart(2, '0')} · ${ep.title}"
                                UpdateEntity(
                                    id = "${item.id}|${ep.id}",
                                    mediaId = item.id,
                                    mediaType = MediaType.VIDEO,
                                    title = item.title,
                                    coverUrl = item.coverUrl,
                                    unitId = ep.id,
                                    unitLabel = label,
                                    foundAt = now,
                                    seen = false
                                )
                            }
                            container.database.updateDao().insertAll(updates)
                            container.database.libraryDao().upsert(
                                item.copy(
                                    imdbId = imdb,
                                    totalUnits = released.size,
                                    newUnits = item.newUnits + diff,
                                    lastUpdateAt = now,
                                    updatedAt = now
                                )
                            )
                            totalNew += diff
                        } else if (prevTotal != released.size || item.imdbId != imdb) {
                            container.database.libraryDao().upsert(
                                item.copy(imdbId = imdb, totalUnits = released.size)
                            )
                        }
                    }
                }
            }
            if (totalNew > 0) {
                platformPostUpdatesNotification(context, totalNew)
            }
            return totalNew
        } catch (e: CancellationException) {
            throw e
        } finally {
            LibraryUpdateManager.setChecking(false)
        }
    }
}
