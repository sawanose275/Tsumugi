package com.tsumugi.app

import android.app.Application
import com.tsumugi.app.data.downloads.TsumugiDownloadManager
import com.tsumugi.app.data.extensions.ApkExtensionEngine
import com.tsumugi.app.data.extensions.ExternalJarEngine
import com.tsumugi.app.data.extensions.ExternalRepoEngine
import com.tsumugi.app.data.local.ActivityStamp
import com.tsumugi.app.data.local.CategoryEntity
import com.tsumugi.app.data.local.CoverFiles
import com.tsumugi.app.data.local.DownloadEntity
import com.tsumugi.app.data.local.DownloadSummary
import com.tsumugi.app.data.local.ExtensionEntity
import com.tsumugi.app.data.local.HistoryEntity
import com.tsumugi.app.data.local.HomeActivityLog
import com.tsumugi.app.data.local.LibraryCategoryEntity
import com.tsumugi.app.data.local.LibraryEntity
import com.tsumugi.app.data.local.ProgressEntity
import com.tsumugi.app.data.local.SettingsStore
import com.tsumugi.app.data.local.TsumugiDatabase
import com.tsumugi.app.data.local.UnitStateEntity
import com.tsumugi.app.data.local.UpdateEntity
import com.tsumugi.app.data.model.EpisodeItem
import com.tsumugi.app.data.model.MangaChapter
import com.tsumugi.app.data.model.MangaPage
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.model.ReadingSubtype
import com.tsumugi.app.data.model.StreamSource
import com.tsumugi.app.data.remote.CatalogRepository
import com.tsumugi.app.data.remote.NuvioJsEngine
import com.tsumugi.app.data.remote.StremioService
import com.tsumugi.app.data.workers.LibraryUpdateManager
import com.tsumugi.app.platform.platformCreateDatabase
import com.tsumugi.app.platform.platformDatabaseTransaction
import com.tsumugi.app.platform.platformRegisterActiveContainer
import com.tsumugi.app.ui.ScrollAnchor
import com.tsumugi.app.ui.TabStateStore
import com.tsumugi.app.ui.screens.SearchMemory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

data class ActiveVideoSession(
    val mediaId: String,
    val title: String,
    val subtitle: String? = null,
    val coverUrl: String? = null,
    val backdropUrl: String? = null,
    val episodeId: String? = null,
    val episodeLabel: String? = null,
    val stremioType: String = "movie",
    val stremioVideoId: String? = null,
    val episodes: List<EpisodeItem> = emptyList(),
    val currentEpisode: EpisodeItem? = null,
    val stream: StreamSource,
    val allStreams: List<StreamSource>,
    val startPositionMs: Long = 0L,
    val fetchStreamsForEpisode: (suspend (EpisodeItem) -> List<StreamSource>)? = null
)

data class ActiveMangaSession(
    val mediaId: String,
    val title: String,
    val subtitle: String? = null,
    val coverUrl: String? = null,
    val chapter: MangaChapter,
    val chapters: List<MangaChapter>,
    val startPageIndex: Int = 0,
    val readingSubtype: ReadingSubtype? = null,
    val isWebtoon: Boolean = false,
    val loadPages: suspend (MangaChapter) -> List<MangaPage>
)

class SavedSearchSession {
    var query: String = ""
    var scopeFilter: String = "ALL"
    val listAnchor: ScrollAnchor = ScrollAnchor()

    fun clear() {
        query = ""
        scopeFilter = "ALL"
        listAnchor.reset()
    }
}

class TsumugiContainer(val app: Application) {
    val activityLog = HomeActivityLog(app)

    val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 64
                    maxRequestsPerHost = 12
                }
            )
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .cache(Cache(File(app.cacheDir, "http_cache"), 24L * 1024L * 1024L))
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .build()
    }

    val database: TsumugiDatabase = platformCreateDatabase(app)

    suspend fun removeFavorites(ids: List<String>) {
        platformDatabaseTransaction(database) {
            database.categoryDao().clearLinksOf(ids)
            database.libraryDao().deleteByIds(ids)
        }
    }

    suspend fun saveFavorite(item: LibraryEntity) {
        platformDatabaseTransaction(database) {
            val dao = database.libraryDao()
            val category = settingsStore.settings.value.favoriteDefault
            val assign = category != null && dao.getById(item.id) == null &&
                database.categoryDao().getAll().any { it.id == category }
            dao.upsert(item)
            if (assign && category != null) {
                database.categoryDao().insertLinks(listOf(LibraryCategoryEntity(item.id, category)))
            }
        }
    }

    val settingsStore: SettingsStore = SettingsStore(app)

    val catalogRepo: CatalogRepository by lazy {
        CatalogRepository(http).apply {
            hiddenGenres = app.getSharedPreferences("search_tools", 0)
                .getStringSet("excluded", emptySet()).orEmpty()
        }
    }

    val stremioService: StremioService by lazy { StremioService(http) }
    val nuvioJsEngine: NuvioJsEngine by lazy { NuvioJsEngine(app, http) }
    val externalJarEngine: ExternalJarEngine by lazy { ExternalJarEngine(app, http) }
    val externalRepoEngine: ExternalRepoEngine by lazy {
        ExternalRepoEngine.ensureInjektInitialized(app, http)
        ExternalRepoEngine(app, http)
    }
    val apkExtensions: ApkExtensionEngine by lazy { ApkExtensionEngine(http, externalRepoEngine) }
    val downloadManager: TsumugiDownloadManager by lazy {
        TsumugiDownloadManager(
            appContext = app,
            http = http,
            database = database,
            settingsStore = settingsStore,
            externalJarEngine = externalJarEngine,
            externalRepoEngine = externalRepoEngine
        )
    }

    @Volatile
    var videoSession: ActiveVideoSession? = null

    @Volatile
    var mangaSession: ActiveMangaSession? = null

    internal val searchMemory = SearchMemory()
    val searchSession: SavedSearchSession = SavedSearchSession()
    val tabStateStore: TabStateStore = TabStateStore()

    private val dbObserveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        platformRegisterActiveContainer(this)
    }

    fun startBackgroundWarmup() {
        dbObserveScope.launch { CoverFiles.load(app) }
        dbObserveScope.launch {
            delay(400)
            database.extensionDao().deleteById("builtin-cinemeta")
            database.extensionDao().deleteById("builtin-standard-ebooks")
            val savedExtensions = database.extensionDao().getAll()
            val repoEngine = externalRepoEngine
            runCatching { externalJarEngine.loadSavedPacks(savedExtensions) }
            runCatching { repoEngine.loadSavedRepos(savedExtensions) }
            runCatching { downloadManager.resumePendingOnStartup() }
            val s = settingsStore.settings.value
            LibraryUpdateManager.schedulePeriodic(app, s.libraryUpdateIntervalHours, s.libraryUpdateWifiOnly)
        }
    }

    fun reloadExternalSources(extensions: List<ExtensionEntity>) {
        dbObserveScope.launch {
            runCatching { externalJarEngine.loadSavedPacks(extensions) }
            runCatching { externalRepoEngine.loadSavedRepos(extensions) }
        }
    }

    val libraryState: StateFlow<List<LibraryEntity>?> =
        database.libraryDao().observeAll().stateIn(dbObserveScope, SharingStarted.Eagerly, null)
    val progressState: StateFlow<List<ProgressEntity>> =
        database.progressDao().observeAll().stateIn(dbObserveScope, SharingStarted.Eagerly, emptyList())
    val categoriesState: StateFlow<List<CategoryEntity>?> =
        database.categoryDao().observeAll().stateIn(dbObserveScope, SharingStarted.Eagerly, null)
    val categoryLinksState: StateFlow<List<LibraryCategoryEntity>> =
        database.categoryDao().observeLinks().stateIn(dbObserveScope, SharingStarted.Eagerly, emptyList())
    val downloadSummaryState: StateFlow<List<DownloadSummary>> =
        database.downloadDao().observeSummary().stateIn(dbObserveScope, SharingStarted.Eagerly, emptyList())
    val downloadsState: StateFlow<List<DownloadEntity>> =
        database.downloadDao().observeAll().stateIn(dbObserveScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val extensionsState: StateFlow<List<ExtensionEntity>?> =
        database.extensionDao().observeAll().stateIn(dbObserveScope, SharingStarted.Eagerly, null)
    val historyState: StateFlow<List<HistoryEntity>?> =
        database.historyDao().observeAll().stateIn(dbObserveScope, SharingStarted.Eagerly, null)
    val historyActivityState: StateFlow<List<ActivityStamp>> =
        database.historyDao().observeActivity().stateIn(dbObserveScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val updatesState: StateFlow<List<UpdateEntity>> =
        database.updateDao().observeAll().stateIn(dbObserveScope, SharingStarted.Eagerly, emptyList())

    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val saveMutex = Mutex()

    fun saveProgress(
        entry: ProgressEntity,
        unitId: String?,
        completed: Boolean = entry.percent >= 92,
        allowAutoCleanup: Boolean = false
    ) {
        saveScope.launch {
            try {
                persistProgress(entry, unitId, completed, allowAutoCleanup)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("Tsumugi", "Falha ao salvar progresso · " + e.javaClass.simpleName)
            }
        }
    }

    suspend fun persistProgress(
        entry: ProgressEntity,
        unitId: String?,
        completed: Boolean = entry.percent >= 92,
        allowAutoCleanup: Boolean = false
    ) = saveMutex.withLock {
        recordProgress(entry, unitId, completed, allowAutoCleanup)
    }

    private suspend fun recordProgress(
        entry: ProgressEntity,
        unitId: String?,
        completed: Boolean = entry.percent >= 92,
        allowAutoCleanup: Boolean = false
    ) {
        platformDatabaseTransaction(database) {
            database.progressDao().upsert(entry)
            val unitKey = unitId ?: entry.mediaId
            database.historyDao().upsert(
                HistoryEntity(
                    id = "${entry.mediaId}|$unitKey",
                    mediaId = entry.mediaId,
                    mediaType = entry.mediaType,
                    title = entry.title,
                    coverUrl = entry.coverUrl,
                    unitId = unitId,
                    unitLabel = entry.unitLabel,
                    percent = entry.percent,
                    openedAt = entry.updatedAt
                )
            )
            database.unitStateDao().upsert(
                UnitStateEntity(
                    mediaId = entry.mediaId,
                    unitId = unitKey,
                    completed = completed || database.unitStateDao().isCompleted(entry.mediaId, unitKey) == true,
                    position = entry.position,
                    updatedAt = entry.updatedAt
                )
            )
            database.libraryDao().markOpened(entry.mediaId, entry.updatedAt)
            database.updateDao().markSeenFor(entry.mediaId)
        }
        if (entry.mediaType == MediaType.MANGA) activityLog.record()
        if (allowAutoCleanup && completed && unitId != null) {
            downloadManager.deleteCompletedIfAutoCleanup(entry.mediaId, unitId)
        }
    }
}
