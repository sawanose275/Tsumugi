package com.tsumugi.app.ui.screens

import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Close
import com.tsumugi.app.ui.theme.TsumugiSpacing
import com.tsumugi.app.data.local.CoverFiles
import com.tsumugi.app.ui.PixelScrollAnchor
import com.tsumugi.app.ui.ScrollAnchor
import com.tsumugi.app.ui.rememberRestorableLazyListState
import com.tsumugi.app.ui.rememberRestorableScrollState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.net.toUri
import android.net.Uri
import com.tsumugi.app.platform.platformOpenExternalUrl
import com.tsumugi.app.platform.platformOpenExternalVideo
import com.tsumugi.app.platform.rememberPlatformNotificationAction
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import com.tsumugi.app.data.local.UnitStateEntity
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import com.tsumugi.app.platform.LocalAppContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.tsumugi.app.ActiveMangaSession
import com.tsumugi.app.ActiveVideoSession
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.local.CategoryEntity
import com.tsumugi.app.data.local.DownloadStatus
import com.tsumugi.app.data.local.LibraryEntity
import com.tsumugi.app.data.local.LocalMediaReaders
import com.tsumugi.app.data.model.CatalogItem
import com.tsumugi.app.data.model.resumeTarget
import com.tsumugi.app.data.model.EpisodeItem
import com.tsumugi.app.data.model.EpisodeGuide
import com.tsumugi.app.data.model.ExternalSubtitle
import com.tsumugi.app.data.model.ChapterGuide
import com.tsumugi.app.data.model.MangaChapter
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.model.StreamSource
import com.tsumugi.app.data.model.VideoSubtype
import com.tsumugi.app.data.remote.VideoMetaDetail
import com.tsumugi.app.ui.components.TsumugiTextField
import com.tsumugi.app.ui.components.GroupedCard
import com.tsumugi.app.ui.components.GroupedDivider
import com.tsumugi.app.ui.components.GroupedRow
import com.tsumugi.app.ui.components.PosterTile
import com.tsumugi.app.ui.components.SectionHeader
import com.tsumugi.app.ui.components.SlidingSegmentedControl
import com.tsumugi.app.ui.components.mediaTypeIcon
import com.tsumugi.app.ui.theme.TsumugiRadius
import com.tsumugi.app.ui.theme.TsumugiType
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.LocalTsumugiStrings
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal class DetailsScreenViewModel : ViewModel() {
    var initializedMediaId: String? = null
    val listAnchor = ScrollAnchor()
    val seasonsScrollAnchor = PixelScrollAnchor()
    val sourcesScrollAnchor = PixelScrollAnchor()
    var synopsisExpanded by mutableStateOf(false)
    var relatedItems by mutableStateOf<List<CatalogItem>>(emptyList())
    var relatedLoadedKey: String? = null
    var videoMeta by mutableStateOf<VideoMetaDetail?>(null)
    var videoMetaLoaded by mutableStateOf(false)
    var fetchedCatalog by mutableStateOf<CatalogItem?>(null)
    var resolvedImdbId by mutableStateOf<String?>(null)
    var chosenSeason by mutableStateOf<Int?>(null)
    var externalDetail by mutableStateOf<CatalogItem?>(null)
    var directMangaChapters by mutableStateOf<List<MangaChapter>>(emptyList())
    var chaptersAscending by mutableStateOf(false)
    val chaptersBySource = mutableStateMapOf<String, ChapterGuide>()
    var chaptersLoadedSignature: String? = null
    var activeMangaSourceKey by mutableStateOf<String?>(null)
    var manualSource by mutableStateOf(false)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailsScreen(
    container: TsumugiContainer,
    mediaType: MediaType,
    mediaId: String,
    homeAction: String? = null,
    onBack: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenVideoPlayer: () -> Unit,
    onOpenMangaReader: () -> Unit,
    onOpenDetails: (MediaType, String) -> Unit = { _, _ -> }
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val context = LocalAppContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val vm: DetailsScreenViewModel = viewModel()
    if (vm.initializedMediaId != mediaId) {
        vm.initializedMediaId = mediaId
        vm.listAnchor.reset()
        vm.seasonsScrollAnchor.value = 0
        vm.sourcesScrollAnchor.value = 0
        vm.synopsisExpanded = false
        vm.relatedItems = emptyList()
        vm.relatedLoadedKey = null
        vm.videoMeta = null
        vm.videoMetaLoaded = false
        vm.fetchedCatalog = null
        vm.resolvedImdbId = mediaId.takeIf { it.startsWith("tt") }
        vm.chosenSeason = null
        vm.externalDetail = null
        vm.directMangaChapters = emptyList()
        vm.chaptersAscending = false
        vm.chaptersBySource.clear()
        vm.chaptersLoadedSignature = null
        vm.activeMangaSourceKey = if (container.externalJarEngine.isExternalJarMediaId(mediaId)) {
            container.externalJarEngine.sourceFromMediaId(mediaId)?.key
        } else {
            null
        }
        vm.manualSource = false
    }
    val listState = rememberRestorableLazyListState(vm.listAnchor, key = mediaId)

    val libraryItem = remember(container.database, mediaId) { container.database.libraryDao().observeItem(mediaId) }.collectAsState(initial = null).value
    val categoriesOrNull by container.categoriesState.collectAsState()
    val categories = categoriesOrNull.orEmpty()
    val categoryLinks by remember(container.database, mediaId) { container.database.categoryDao().observeItem(mediaId) }.collectAsState(initial = emptyList())
    val currentProgress = remember(container.database, mediaId) { container.database.progressDao().observeItem(mediaId) }.collectAsState(initial = null).value
    val extensionsOrNull by container.extensionsState.collectAsState()
    val extensions = extensionsOrNull.orEmpty()
    val allDownloads by remember(container.database, mediaId) { container.database.downloadDao().observeItem(mediaId) }.collectAsState(initial = emptyList())
    val unitStates by remember(container.database, mediaId) { container.database.unitStateDao().observeFor(mediaId) }.collectAsState(initial = emptyList())
    val settings by container.settingsStore.settings.collectAsState()

    val downloadsByUnit = remember(allDownloads, mediaId) {
        allDownloads.associateBy { it.unitId }
    }
    val completedUnitIds = remember(unitStates) {
        unitStates.filter { it.completed }.map { it.unitId }.toSet()
    }
    val statesByChapter = remember(unitStates) { unitStates.associateBy { it.unitId } }
    var downloadFeedback by remember { mutableStateOf<String?>(null) }
    var batchSeasonBusy by remember { mutableStateOf(false) }
    var pendingDeleteDownload by remember { mutableStateOf<Pair<String, String>?>(null) }
    var resolvingEpisodeIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showMangaDownloadMenu by remember { mutableStateOf(false) }
    val requestNotifPermissionIfNeeded = rememberPlatformNotificationAction {}
    val synopsisExpanded = vm.synopsisExpanded
    var showCollectionsSheet by remember { mutableStateOf(false) }
    var newCollectionName by remember { mutableStateOf("") }
    val relatedItems = vm.relatedItems

    val assignedCategoryIds = remember(categoryLinks, mediaId) {
        categoryLinks.map { it.categoryId }.toSet()
    }
    val assignedCategories = remember(categories, assignedCategoryIds) {
        categories.filter { it.id in assignedCategoryIds }
    }

    val cachedCatalog = remember(mediaId) { container.catalogRepo.getCachedItem(mediaId) } ?: vm.fetchedCatalog

    val videoMeta = vm.videoMeta
    val resolvedImdbId = vm.resolvedImdbId
    var loadingMeta by remember { mutableStateOf(false) }
    val chosenSeason = vm.chosenSeason

    // Stream picker
    var streamJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var showStreamDialog by remember { mutableStateOf(false) }
    var activeEpTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var activeEpisodeItem by remember { mutableStateOf<EpisodeItem?>(null) }
    var streams by remember { mutableStateOf<List<StreamSource>>(emptyList()) }
    var loadingStreams by remember { mutableStateOf(false) }

    // Manga chapters
    val externalDetail = vm.externalDetail
    val directMangaChapters = vm.directMangaChapters
    var loadingDirectChapters by remember { mutableStateOf(false) }
    val chaptersAscending = vm.chaptersAscending
    val chaptersBySource = vm.chaptersBySource
    var probingRemaining by remember(mediaId) { mutableIntStateOf(0) }
    var chapterRetry by remember(mediaId) { mutableIntStateOf(0) }
    val chapterErrors = remember(mediaId) { mutableStateMapOf<String, String>() }
    fun chapterFailure(name: String, error: Throwable) {
        if (error is kotlinx.coroutines.CancellationException) throw error
        val http = generateSequence(error) { it.cause }
            .filterIsInstance<eu.kanade.tachiyomi.network.HttpException>().firstOrNull()
        chapterErrors[name] = if (http == null) name else "$name (HTTP ${http.code})"
    }
    val enabledJarKeys by container.externalJarEngine.enabledKeys.collectAsState()
    val availableJarSources by container.externalJarEngine.availableSources.collectAsState()
    val enabledExternalSources = remember(enabledJarKeys, availableJarSources) {
        container.externalJarEngine.getEnabledSources()
    }
    val enabledRepoKeys by container.externalRepoEngine.enabledKeys.collectAsState()
    val availableRepoExts by container.externalRepoEngine.availableExtensions.collectAsState()
    val enabledRepoManga = remember(enabledRepoKeys, availableRepoExts, settings.hideNsfwExtensions) {
        container.externalRepoEngine.getEnabledMangaExtensions(hideNsfw = settings.hideNsfwExtensions)
    }
    val enabledRepoAnime = remember(enabledRepoKeys, availableRepoExts, settings.hideNsfwExtensions) {
        container.externalRepoEngine.getEnabledAnimeExtensions(hideNsfw = settings.hideNsfwExtensions)
    }
    val activeMangaSourceKey = vm.activeMangaSourceKey

    val subtype = libraryItem?.subtype ?: cachedCatalog?.subtype ?: externalDetail?.subtype
        ?: when {
            container.externalRepoEngine.isRepoAnimeMediaId(mediaId) -> VideoSubtype.ANIME
            mediaId.startsWith("al-anime-") || mediaId.startsWith("mal-anime-") || mediaId.startsWith("kitsu-anime-") -> VideoSubtype.ANIME
            mediaId.startsWith("appletv-series-") -> VideoSubtype.SERIES
            videoMeta?.mediaKind.equals("series", ignoreCase = true) -> VideoSubtype.SERIES
            !currentProgress?.episodeId.isNullOrBlank() && currentProgress?.episodeId?.contains(':') == true -> VideoSubtype.SERIES
            else -> VideoSubtype.MOVIE
        }
    val readingSubtype = remember(mediaType, libraryItem?.readingSubtype, cachedCatalog, externalDetail) {
        if (mediaType != MediaType.MANGA) null
        else libraryItem?.readingSubtype
            ?: cachedCatalog?.readingSubtype
            ?: externalDetail?.readingSubtype
            ?: com.tsumugi.app.data.model.ReadingSubtype.fromCountryOrFormat(
                format = cachedCatalog?.format ?: externalDetail?.format,
                genres = cachedCatalog?.genres.orEmpty(),
                language = cachedCatalog?.language,
                source = libraryItem?.source ?: cachedCatalog?.source,
                title = libraryItem?.title ?: cachedCatalog?.title ?: externalDetail?.title
            )
    }
    val knownFormat = cachedCatalog?.format ?: externalDetail?.format
    val isAnimeMovie = subtype == VideoSubtype.ANIME && (
        knownFormat.equals("MOVIE", ignoreCase = true) ||
            videoMeta?.mediaKind.equals("movie", ignoreCase = true)
        )
    val stremioType = if (subtype == VideoSubtype.MOVIE || isAnimeMovie) "movie" else "series"

    val isAnime = subtype == VideoSubtype.ANIME
    val animeCatalog = cachedCatalog?.takeIf { isAnime }
    val aliases = animeCatalog?.alternateTitles.orEmpty()
    val title = if (isAnime) {
        animeCatalog?.title ?: externalDetail?.title ?: libraryItem?.title ?: currentProgress?.title ?: videoMeta?.title ?: "Sem título"
    } else {
        videoMeta?.title ?: externalDetail?.title ?: libraryItem?.title ?: cachedCatalog?.title ?: currentProgress?.title ?: "Sem título"
    }
    val subtitle = externalDetail?.subtitle ?: libraryItem?.subtitle ?: cachedCatalog?.subtitle ?: currentProgress?.subtitle
    val description = if (isAnime) {
        animeCatalog?.description ?: externalDetail?.description ?: libraryItem?.description ?: videoMeta?.description
    } else {
        videoMeta?.description ?: externalDetail?.description ?: libraryItem?.description ?: cachedCatalog?.description
    }
    val coverUrl = externalDetail?.coverUrl ?: libraryItem?.coverUrl ?: cachedCatalog?.coverUrl ?: videoMeta?.coverUrl ?: currentProgress?.coverUrl
    val poster = CoverFiles.display(mediaId, coverUrl)
    var showCover by androidx.compose.runtime.saveable.rememberSaveable(mediaId) { mutableStateOf(false) }
    if (showCover) CoverViewer(mediaId, title, coverUrl) { showCover = false }
    val backdropUrl = if (isAnime) {
        animeCatalog?.backdropUrl ?: externalDetail?.backdropUrl ?: libraryItem?.backdropUrl ?: videoMeta?.backdropUrl ?: currentProgress?.backdropUrl
    } else {
        videoMeta?.backdropUrl ?: externalDetail?.backdropUrl ?: libraryItem?.backdropUrl ?: cachedCatalog?.backdropUrl ?: currentProgress?.backdropUrl
    }

    var showRelated by remember(mediaId) { mutableStateOf(false) }
    var relatedLoading by remember(mediaId) { mutableStateOf(false) }
    var relatedVersion by remember(mediaId) { mutableIntStateOf(0) }
    val isAniTitle = mediaType == MediaType.MANGA || subtype == VideoSubtype.ANIME
    val canSuggest = if (isAniTitle) settings.discoverAniList else settings.discoverCinemeta
    // Load similar / related titles for "Parecidos com este"
    val relatedKey = "$mediaId|$title|${videoMeta?.genres.orEmpty().joinToString(",")}|$subtype|$canSuggest|$relatedVersion"
    LaunchedEffect(relatedKey) {
        if (title == "Sem título" || !canSuggest) {
            vm.relatedItems = emptyList()
            relatedLoading = false
            return@LaunchedEffect
        }
        if (vm.relatedLoadedKey == relatedKey && vm.relatedItems.isNotEmpty()) {
            relatedLoading = false
            return@LaunchedEffect
        }
        relatedLoading = true
        val genres = videoMeta?.genres?.ifEmpty { cachedCatalog?.genres.orEmpty() }
            ?: cachedCatalog?.genres.orEmpty()
        vm.relatedItems = withTimeoutOrNull(7_000) {
            container.catalogRepo.fetchRelatedTitles(
                type = mediaType,
                subtype = if (mediaType == MediaType.VIDEO) subtype else null,
                mediaId = mediaId,
                title = title,
                genres = genres
            )
        }.orEmpty().filter(container.catalogRepo::allowed)
        vm.relatedLoadedKey = relatedKey
        relatedLoading = false
    }

    // Load video episodes / metadata from external repo (direct) or Cinemeta/IMDb
    LaunchedEffect(mediaType, mediaId) {
        if (mediaType != MediaType.VIDEO) return@LaunchedEffect
        if (vm.videoMetaLoaded && vm.videoMeta != null) return@LaunchedEffect
        loadingMeta = true
        if (container.externalRepoEngine.isRepoAnimeMediaId(mediaId)) {
            val (detail, eps) = runCatching {
                container.externalRepoEngine.fetchAnimeDetailsAndEpisodes(mediaId)
            }.getOrDefault(null to emptyList())
            if (detail != null) {
                vm.externalDetail = detail
                container.catalogRepo.rememberItem(detail)
            }
            if (eps.isNotEmpty() || detail != null) {
                vm.videoMeta = VideoMetaDetail(
                    id = mediaId,
                    tmdbId = null,
                    title = detail?.title ?: title,
                    description = detail?.description,
                    coverUrl = detail?.coverUrl,
                    backdropUrl = detail?.backdropUrl,
                    year = detail?.year,
                    rating = detail?.rating,
                    runtime = null,
                    genres = detail?.genres.orEmpty(),
                    episodes = eps
                )
            }
            vm.videoMetaLoaded = true
            loadingMeta = false
            return@LaunchedEffect
        }
        // Load local DB item and hydrate AniList catalog metadata before querying Cinemeta,
        // avoiding frame-1 races where collectAsState(initial = null) produces "Sem título".
        val dbLibrary = libraryItem ?: container.database.libraryDao().getById(mediaId)
        val dbProgress = currentProgress ?: container.database.progressDao().getByMediaId(mediaId)
        var effectiveCatalog = cachedCatalog
        if (effectiveCatalog == null && (mediaId.startsWith("al-anime-") || mediaId.startsWith("mal-anime-"))) {
            val fetched = withTimeoutOrNull(6000) {
                container.catalogRepo.fetchAniListById(mediaId)
            }
            if (fetched != null) {
                vm.fetchedCatalog = fetched
                effectiveCatalog = fetched
            }
        }
        val effectiveSubtype = dbLibrary?.subtype ?: effectiveCatalog?.subtype ?: externalDetail?.subtype
            ?: when {
                mediaId.startsWith("al-anime-") || mediaId.startsWith("mal-anime-") || mediaId.startsWith("kitsu-anime-") -> VideoSubtype.ANIME
                mediaId.startsWith("appletv-series-") -> VideoSubtype.SERIES
                !dbProgress?.episodeId.isNullOrBlank() && dbProgress?.episodeId?.contains(':') == true -> VideoSubtype.SERIES
                else -> VideoSubtype.MOVIE
            }
        val effectiveFormat = effectiveCatalog?.format ?: externalDetail?.format
        val effectiveAnimeIsMovie = effectiveSubtype == VideoSubtype.ANIME &&
            effectiveFormat.equals("MOVIE", ignoreCase = true)
        val effectiveStremioType = if (effectiveSubtype == VideoSubtype.MOVIE || effectiveAnimeIsMovie) "movie" else "series"
        val effectiveTitle = effectiveCatalog?.title
            ?: externalDetail?.title
            ?: dbLibrary?.title
            ?: dbProgress?.title
        val effectiveAliases = effectiveCatalog?.takeIf { effectiveSubtype == VideoSubtype.ANIME }?.alternateTitles.orEmpty()
        val expectedYear = effectiveCatalog?.year ?: dbLibrary?.year

        if (vm.resolvedImdbId == null && effectiveTitle.isNullOrBlank()) {
            vm.videoMetaLoaded = true
            loadingMeta = false
            return@LaunchedEffect
        }

        val names = if (effectiveSubtype == VideoSubtype.ANIME && !effectiveTitle.isNullOrBlank()) {
            com.tsumugi.app.data.extensions.AnimeNames(effectiveTitle, effectiveAliases, isMovie = effectiveAnimeIsMovie)
        } else null
        val preferredKind = when {
            effectiveSubtype == VideoSubtype.MOVIE -> "movie"
            effectiveAnimeIsMovie -> "movie"
            effectiveSubtype == VideoSubtype.SERIES -> "series"
            effectiveFormat != null -> "series"
            else -> null
        }
        val resolvedPair: Pair<String, String>? = vm.resolvedImdbId?.let { existingId ->
            existingId to (preferredKind ?: effectiveStremioType)
        } ?: if (names != null) {
            withTimeoutOrNull(7000) {
                container.catalogRepo.resolveAnimeId(names, preferredKind = preferredKind, year = expectedYear)
            }
        } else if (!effectiveTitle.isNullOrBlank()) {
            container.catalogRepo.resolveImdbIdByTitle(effectiveTitle, effectiveStremioType)
                ?.let { it to effectiveStremioType }
        } else null
        if (resolvedPair != null) {
            val (imdb, resolvedKind) = resolvedPair
            vm.resolvedImdbId = imdb
            val fallbackKind = if (resolvedKind == "movie") "series" else "movie"
            val detail = container.catalogRepo.fetchCinemetaMeta(resolvedKind, imdb)
                ?: if (preferredKind == null || (effectiveSubtype == VideoSubtype.MOVIE && resolvedKind == "movie")) {
                    container.catalogRepo.fetchCinemetaMeta(fallbackKind, imdb)
                } else null
            vm.videoMeta = detail
        } else if (vm.resolvedImdbId == null && !dbLibrary?.imdbId.isNullOrBlank()) {
            vm.resolvedImdbId = dbLibrary?.imdbId
        }
        val resolvedAsMovie = effectiveAnimeIsMovie || vm.videoMeta?.mediaKind.equals("movie", ignoreCase = true)
        if (names != null && !resolvedAsMovie) {
            val wanted = names.season
            val episodes = vm.videoMeta?.episodes.orEmpty()
            if (episodes.isEmpty() || (wanted != null && episodes.none { it.season == wanted })) {
                val fallback = withTimeoutOrNull(14000) {
                    container.externalRepoEngine.fallbackEpisodes(names, settings.hideNsfwExtensions)
                }.orEmpty()
                if (fallback.isNotEmpty()) {
                    vm.videoMeta = VideoMetaDetail(
                        id = mediaId,
                        tmdbId = null,
                        title = effectiveTitle.orEmpty(),
                        description = effectiveCatalog?.description ?: dbLibrary?.description,
                        coverUrl = effectiveCatalog?.coverUrl ?: dbLibrary?.coverUrl,
                        backdropUrl = effectiveCatalog?.backdropUrl ?: dbLibrary?.backdropUrl,
                        year = expectedYear,
                        rating = effectiveCatalog?.rating ?: dbLibrary?.rating,
                        runtime = null,
                        genres = effectiveCatalog?.genres.orEmpty(),
                        episodes = fallback,
                        mediaKind = "series"
                    )
                }
            }
        }
        vm.videoMetaLoaded = true
        loadingMeta = false
    }

    // Hydrate saved AniList/MAL manga metadata (genres, format, isWebtoon, aliases) when opened from Library/History
    LaunchedEffect(mediaType, mediaId) {
        if (mediaType != MediaType.MANGA) return@LaunchedEffect
        if (cachedCatalog == null && (mediaId.startsWith("al-manga-") || mediaId.startsWith("mal-manga-"))) {
            val fetched = withTimeoutOrNull(6000) {
                container.catalogRepo.fetchAniListById(mediaId)
            }
            if (fetched != null) vm.fetchedCatalog = fetched
        }
    }

    val isDirectManga = container.externalJarEngine.isExternalJarMediaId(mediaId) ||
        container.externalRepoEngine.isRepoMangaMediaId(mediaId) ||
        libraryItem?.source == "local-cbz"

    // Load manga chapters:
    // - Local .cbz or direct external .jar / repo item -> load directly
    // - Catalog item (e.g. Home/AniList) -> probe all enabled .jar + repo sources in parallel
    val chaptersSig = remember(mediaType, mediaId, title, isDirectManga, enabledExternalSources, enabledRepoManga) {
        if (isDirectManga) "$mediaType|$mediaId|$title|direct"
        else "$mediaType|$mediaId|$title|${enabledExternalSources.map { it.key }}|${enabledRepoManga.map { it.key }}"
    }
    val aliasesForManga = cachedCatalog?.alternateTitles.orEmpty()
    LaunchedEffect(chaptersSig, chapterRetry, aliasesForManga) {
        if (mediaType != MediaType.MANGA || title == "Sem título") return@LaunchedEffect
        if (vm.chaptersLoadedSignature == chaptersSig && (vm.directMangaChapters.isNotEmpty() || vm.chaptersBySource.isNotEmpty())) {
            return@LaunchedEffect
        }
        chapterErrors.clear()
        loadingDirectChapters = false
        probingRemaining = 0
        if (libraryItem?.source == "local-cbz" && !libraryItem.localUri.isNullOrBlank()) {
            vm.directMangaChapters = listOf(
                MangaChapter(
                    id = "$mediaId-ch1",
                    title = title,
                    chapterNumber = "1",
                    sourceKind = "local-cbz",
                    sourceName = "Arquivo .cbz"
                )
            )
            vm.chaptersLoadedSignature = chaptersSig
            return@LaunchedEffect
        }
        if (container.externalRepoEngine.isRepoMangaMediaId(mediaId)) {
            loadingDirectChapters = true
            vm.directMangaChapters = emptyList()
            val (detail, chs) = runCatching {
                withTimeoutOrNull(40_000) { container.externalRepoEngine.fetchMangaDetailsAndChapters(mediaId) }
                    ?: throw java.net.SocketTimeoutException()
            }.onFailure { chapterFailure(title, it) }.getOrDefault(null to emptyList())
            if (detail != null) {
                vm.externalDetail = detail
                container.catalogRepo.rememberItem(detail)
            }
            vm.directMangaChapters = chs
            vm.chaptersLoadedSignature = chaptersSig
            loadingDirectChapters = false
            return@LaunchedEffect
        }
        if (container.externalJarEngine.isExternalJarMediaId(mediaId)) {
            loadingDirectChapters = true
            vm.directMangaChapters = emptyList()
            val (detail, chs) = runCatching { container.externalJarEngine.fetchDetailsAndChapters(mediaId) }
                .onFailure { chapterFailure(title, it) }
                .getOrDefault(null to emptyList())
            if (detail != null) {
                vm.externalDetail = detail
                container.catalogRepo.rememberItem(detail)
            }
            if (chs.isNotEmpty()) {
                vm.directMangaChapters = chs
            } else {
                val src = container.externalJarEngine.sourceFromMediaId(mediaId)
                if (src != null) {
                    vm.directMangaChapters = runCatching {
                        container.externalJarEngine.fetchChaptersByTitle(src, title)
                    }.getOrDefault(emptyList())
                }
            }
            vm.chaptersLoadedSignature = chaptersSig
            loadingDirectChapters = false
            return@LaunchedEffect
        }

        chaptersBySource.clear()
        vm.activeMangaSourceKey = null
        val jarTargets = enabledExternalSources
        val repoTargets = enabledRepoManga
        val jarGate = kotlinx.coroutines.sync.Semaphore(4)
        val totalProbes = jarTargets.size + repoTargets.size
        probingRemaining = totalProbes
        if (totalProbes == 0) {
            vm.chaptersLoadedSignature = chaptersSig
            return@LaunchedEffect
        }

        val remainingAtomic = java.util.concurrent.atomic.AtomicInteger(totalProbes)
        val probeScope = this
        fun markProbeDone() {
            if (!probeScope.isActive) return
            val left = remainingAtomic.decrementAndGet().coerceAtLeast(0)
            probingRemaining = left
            if (left == 0) {
                vm.chaptersLoadedSignature = chaptersSig
            }
        }

        jarTargets.forEach { src ->
            launch {
                try {
                    val chs = runCatching {
                        jarGate.withPermit {
                            withTimeoutOrNull(28_000) {
                                lookupChapters(title, aliasesForManga) {
                                    container.externalJarEngine.fetchChaptersByTitle(src, it)
                                }
                            } ?: throw java.net.SocketTimeoutException()
                        }
                    }.onFailure { chapterFailure(src.title, it) }.getOrNull().orEmpty()
                    if (chs.isNotEmpty()) {
                        chaptersBySource[src.key] = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { ChapterGuide(chs) }
                        if (vm.activeMangaSourceKey == null) {
                            vm.activeMangaSourceKey = src.key
                        }
                    }
                } finally {
                    markProbeDone()
                }
            }
        }
        repoTargets.forEach { ext ->
            launch {
                try {
                    val chs = runCatching {
                        lookupChapters(title, aliasesForManga) {
                            container.externalRepoEngine.fetchMangaChaptersByTitle(ext, it)
                        }
                    }.onFailure { chapterFailure(ext.name, it) }.getOrNull().orEmpty()
                    if (chs.isNotEmpty()) {
                        chaptersBySource[ext.key] = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { ChapterGuide(chs) }
                        if (vm.activeMangaSourceKey == null) {
                            vm.activeMangaSourceKey = ext.key
                        }
                    }
                } finally {
                    markProbeDone()
                }
            }
        }
    }

    val offlineFallbackEpisodes = remember(allDownloads, mediaType) {
        if (mediaType != MediaType.VIDEO) emptyList()
        else {
            val idRe = Regex("^[^:]+:(\\d+):(\\d+)$")
            val labelRe = Regex("(?i)\\b[TS](\\d+)\\s*[·•\\-]?\\s*E(\\d+)")
            allDownloads
                .filter { it.status == DownloadStatus.COMPLETED && !it.localPath.isNullOrBlank() }
                .mapNotNull { dl ->
                    val m = idRe.find(dl.unitId) ?: labelRe.find(dl.unitLabel)
                    if (m == null) null
                    else EpisodeItem(
                        id = dl.unitId,
                        title = dl.unitLabel,
                        season = m.groupValues[1].toIntOrNull() ?: 1,
                        episode = m.groupValues[2].toIntOrNull() ?: 1
                    )
                }
                .sortedWith(compareBy<EpisodeItem> { it.season }.thenBy { it.episode })
        }
    }
    val effectiveEpisodes = videoMeta?.episodes?.takeIf { it.isNotEmpty() } ?: offlineFallbackEpisodes
    val guide = remember(effectiveEpisodes) { EpisodeGuide(effectiveEpisodes) }
    val allEpisodes = guide.ordered
    val seasons = remember(guide) { guide.bySeason.keys.toList() }
    val requestedSeason = remember(subtype, title, aliases) {
        if (subtype == VideoSubtype.ANIME) com.tsumugi.app.data.extensions.AnimeNames(title, aliases).season else null
    }
    val selectedSeason = chosenSeason?.takeIf { it in guide.bySeason }
        ?: remember(guide, requestedSeason, currentProgress?.episodeId) {
            guide.initialSeason(requestedSeason, currentProgress?.episodeId)
        }
    val seasonEpisodes = guide.bySeason[selectedSeason].orEmpty()

    val offlineFallbackChapters = remember(allDownloads, mediaType) {
        if (mediaType != MediaType.MANGA) emptyList()
        else {
            val numRe = Regex("(?i)(?:cap\\.?|ch\\.?|chapter|capítulo|#)\\s*(\\d+(?:\\.\\d+)?)")
            allDownloads
                .filter { it.status == DownloadStatus.COMPLETED && !it.localPath.isNullOrBlank() }
                .sortedByDescending { dl ->
                    numRe.find(dl.unitLabel)?.groupValues?.getOrNull(1)?.toFloatOrNull() ?: dl.createdAt.toFloat()
                }
                .map { dl ->
                    MangaChapter(
                        id = dl.unitId,
                        title = dl.unitLabel.ifBlank { dl.title },
                        chapterNumber = numRe.find(dl.unitLabel)?.groupValues?.getOrNull(1),
                        sourceKind = dl.sourceKind ?: "offline",
                        sourceName = dl.sourceName
                    )
                }
        }
    }
    val repoNameCounts = remember(enabledRepoManga) {
        enabledRepoManga.groupingBy { it.name }.eachCount()
    }
    val allMangaChipSources: List<Pair<String, String>> =
        enabledExternalSources.map { it.key to it.title } +
            enabledRepoManga.map { ext ->
                val label = if ((repoNameCounts[ext.name] ?: 0) > 1) {
                    "${ext.name} · ${ext.lang.uppercase(java.util.Locale.ROOT)}"
                } else {
                    ext.name
                }
                ext.key to label
            }
    val sourcesWithChapters = allMangaChipSources.filter { (k, _) -> k in chaptersBySource }
    val manualSource = vm.manualSource
    LaunchedEffect(mediaId, sourcesWithChapters.size, currentProgress?.chapterId, libraryItem?.preferredSourceKey) {
        if (!isDirectManga && !manualSource) {
            val previous = currentProgress?.chapterId
            val matching = if (previous != null) chaptersBySource.entries.firstOrNull { (_, chapters) -> chapters.editions.any { it.id == previous } }?.key else null
            val preferred = libraryItem?.preferredSourceKey?.takeIf { it in chaptersBySource }
            vm.activeMangaSourceKey = matching ?: preferred ?: vm.activeMangaSourceKey
        }
    }
    val directGuide = remember(directMangaChapters) { ChapterGuide(directMangaChapters) }
    val offlineGuide = remember(offlineFallbackChapters) { ChapterGuide(offlineFallbackChapters) }
    val chapterGuide = when {
        isDirectManga -> if (directMangaChapters.isNotEmpty()) directGuide else offlineGuide
        else -> chaptersBySource[activeMangaSourceKey]
            ?: if (directMangaChapters.isNotEmpty()) directGuide else offlineGuide
    }
    val filteredChapters = remember(chapterGuide, currentProgress?.chapterId, completedUnitIds, downloadsByUnit.keys) {
        chapterGuide.chapters(currentProgress?.chapterId, completedUnitIds, downloadsByUnit.keys)
    }
    var showEditions by remember(mediaId, activeMangaSourceKey) { mutableStateOf(false) }
    val chaptersInOrder = filteredChapters.asReversed()
    val loadingChapters = loadingDirectChapters || (probingRemaining > 0 && filteredChapters.isEmpty())

    fun isInternalVideoId(id: String?): Boolean = id.isNullOrBlank() ||
        id.startsWith("al-") || id.startsWith("mal-") || id.startsWith("appletv-") ||
        id.startsWith("lb-") || id.startsWith("ext-") || id.startsWith("yz-")

    suspend fun fetchAllVideoStreams(ep: EpisodeItem?): List<StreamSource> {
        if (ep?.id?.startsWith("ext-ep|") == true || ep?.id?.startsWith("yz-ep|") == true) {
            return runCatching { container.externalRepoEngine.fetchStreamsForRepoEpisode(ep.id) }
                .getOrDefault(emptyList())
        }
        val baseId = resolvedImdbId ?: mediaId
        val targetId = ep?.id ?: baseId
        val kind = if (ep != null) "series" else stremioType
        val nuvioKind = if (kind == "movie") "movie" else "tv"
        val tmdb = videoMeta?.tmdbId ?: cachedCatalog?.tmdbId
        val validImdb = (resolvedImdbId ?: baseId).takeUnless(::isInternalVideoId)
        val stremioStreams = if (!isInternalVideoId(targetId)) {
            runCatching {
                container.stremioService.fetchStreams(extensions, kind, targetId)
            }.getOrDefault(emptyList())
        } else emptyList()
        val nuvioStreams = if (!tmdb.isNullOrBlank() || validImdb != null) {
            runCatching {
                container.nuvioJsEngine.fetchStreams(
                    extensions = extensions,
                    tmdbId = tmdb,
                    imdbId = validImdb,
                    mediaType = nuvioKind,
                    season = ep?.season,
                    episode = ep?.episode
                )
            }.getOrDefault(emptyList())
        } else emptyList()
        val repoStreams = if (enabledRepoAnime.isNotEmpty() && subtype == VideoSubtype.ANIME) {
            runCatching {
                container.externalRepoEngine.fetchAnimeStreamsByTitle(
                    title, ep?.episode, ep?.season, settings.hideNsfwExtensions, aliases = aliases, isMovie = isAnimeMovie
                )
            }.getOrDefault(emptyList())
        } else emptyList()
        return (repoStreams + stremioStreams + nuvioStreams)
            .filterNot { it.isExternalLink }
            .distinctBy { it.url }
    }

    fun openStreamPicker(ep: EpisodeItem?) {
        val baseId = resolvedImdbId ?: mediaId
        val targetId = ep?.id ?: baseId
        val label = ep?.let { "T${it.season} · E${it.episode.toString().padStart(2, '0')} · ${it.title}" } ?: title
        val kind = if (ep != null) "series" else stremioType
        val nuvioKind = if (kind == "movie") "movie" else "tv"
        val tmdb = videoMeta?.tmdbId ?: cachedCatalog?.tmdbId
        val validImdb = (resolvedImdbId ?: baseId).takeUnless(::isInternalVideoId)

        streamJob?.cancel()
        activeEpisodeItem = ep
        activeEpTarget = targetId to label
        streams = emptyList()
        loadingStreams = true
        showStreamDialog = true

        // Direct external repo episode stream lookup
        if (ep?.id?.startsWith("ext-ep|") == true || ep?.id?.startsWith("yz-ep|") == true) {
            streamJob = scope.launch {
                val res = runCatching { container.externalRepoEngine.fetchStreamsForRepoEpisode(ep.id) }
                    .getOrDefault(emptyList())
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                streams = res
                loadingStreams = false
            }
            return
        }

        // Progressive parallel stream lookup: External repo sources (anime only) + Stremio addons + JS providers
        val probeRepo = enabledRepoAnime.isNotEmpty() && subtype == VideoSubtype.ANIME
        val probeStremio = !isInternalVideoId(targetId)
        val probeNuvio = !tmdb.isNullOrBlank() || validImdb != null
        val totalProbes = (if (probeRepo) 1 else 0) + (if (probeStremio) 1 else 0) + (if (probeNuvio) 1 else 0)
        if (totalProbes == 0) {
            loadingStreams = false
            return
        }
        streamJob = scope.launch {
            val request = kotlinx.coroutines.currentCoroutineContext()
            var remaining = totalProbes
            fun appendStreams(incoming: List<StreamSource>) {
                if (request.isActive && incoming.isNotEmpty()) {
                    streams = (streams + incoming).distinctBy { it.sourceName to it.url }
                }
            }
            if (probeRepo) {
                launch {
                    try {
                        runCatching {
                            container.externalRepoEngine.fetchAnimeStreamsByTitle(
                                title, ep?.episode, ep?.season, settings.hideNsfwExtensions, ::appendStreams, aliases, isMovie = isAnimeMovie
                            )
                        }
                    } finally {
                        remaining--
                        if (request.isActive && remaining <= 0) loadingStreams = false
                    }
                }
            }
            if (probeStremio) {
                launch {
                    try {
                        container.stremioService.fetchStreams(extensions, kind, targetId, ::appendStreams)
                    } finally {
                        remaining--
                        if (request.isActive && remaining <= 0) loadingStreams = false
                    }
                }
            }
            if (probeNuvio) {
                launch {
                    try {
                        container.nuvioJsEngine.fetchStreams(
                            extensions = extensions,
                            tmdbId = tmdb,
                            imdbId = validImdb,
                            mediaType = nuvioKind,
                            season = ep?.season,
                            episode = ep?.episode,
                            onFound = ::appendStreams
                        )
                    } finally {
                        remaining--
                        if (request.isActive && remaining <= 0) loadingStreams = false
                    }
                }
            }
        }
    }

    fun launchStream(stream: StreamSource, candidateStreams: List<StreamSource>? = null) {
        if (stream.isExternalLink) {
            streamJob?.cancel()
            showStreamDialog = false
            platformOpenExternalUrl(context, stream.url)
            return
        }
        if (settings.preferExternalVideoPlayer) {
            streamJob?.cancel()
            showStreamDialog = false
            platformOpenExternalVideo(context, stream.url, title, stream.headers)
            return
        }
        val ep = activeEpisodeItem
        val baseId = resolvedImdbId ?: mediaId
        val targetId = ep?.id ?: baseId
        val saved = unitStates.firstOrNull { it.unitId == targetId }
        val resumeMs = when {
            saved?.completed == true -> 0L
            saved != null -> saved.position * 1000L
            currentProgress != null && currentProgress.percent < 92 && (ep == null || currentProgress.episodeId == ep.id) -> currentProgress.position * 1000L
            else -> 0L
        }
        val kind = if (ep != null) "series" else stremioType

        container.videoSession = ActiveVideoSession(
            mediaId = mediaId,
            title = title,
            subtitle = subtitle,
            coverUrl = coverUrl,
            backdropUrl = backdropUrl,
            episodeId = targetId,
            episodeLabel = activeEpTarget?.second,
            stremioType = kind,
            stremioVideoId = targetId,
            episodes = allEpisodes,
            currentEpisode = ep,
            stream = stream,
            allStreams = (candidateStreams ?: streams).ifEmpty { listOf(stream) },
            startPositionMs = resumeMs,
            fetchStreamsForEpisode = if (allEpisodes.isNotEmpty()) { nextEp -> fetchAllVideoStreams(nextEp) } else null
        )
        streamJob?.cancel()
        showStreamDialog = false
        onOpenVideoPlayer()
    }

    fun launchOfflineVideoIfAvailable(ep: EpisodeItem?): Boolean {
        val targetId = ep?.id ?: (resolvedImdbId ?: mediaId)
        val dl = downloadsByUnit[targetId]
            ?: (if (ep == null) downloadsByUnit[mediaId] ?: allDownloads.firstOrNull { it.status == DownloadStatus.COMPLETED && !it.localPath.isNullOrBlank() } else null)
            ?: return false
        if (dl.status != DownloadStatus.COMPLETED || dl.localPath.isNullOrBlank()) return false
        val localFile = java.io.File(dl.localPath)
        if (!localFile.exists()) return false
        val localSub = dl.localSubtitlePath?.let { java.io.File(it) }?.takeIf { it.exists() }
        val offlineSub = localSub?.let {
            ExternalSubtitle(
                id = "offline-sub-${dl.id}",
                url = Uri.fromFile(it).toString(),
                language = dl.subtitleLang ?: "pt-BR",
                label = "Legenda offline (${(dl.subtitleLang ?: "PT-BR").uppercase()})"
            )
        }
        val offlineStream = StreamSource(
            id = "offline-${dl.id}",
            sourceName = "Offline",
            title = "Download local · ${dl.sourceName}",
            url = Uri.fromFile(localFile).toString(),
            subtitles = listOfNotNull(offlineSub)
        )
        activeEpisodeItem = ep
        activeEpTarget = dl.unitId to (ep?.let { "T${it.season} · E${it.episode.toString().padStart(2, '0')} · ${it.title}" } ?: title)
        launchStream(offlineStream, candidateStreams = listOf(offlineStream))
        return true
    }

    fun openMangaChapter(chapter: MangaChapter) {
        val orderedAsc = chapterGuide.readingOrder(filteredChapters, chapter)
        container.mangaSession = ActiveMangaSession(
            mediaId = mediaId,
            title = title,
            subtitle = subtitle,
            coverUrl = coverUrl,
            chapter = chapter,
            chapters = orderedAsc.ifEmpty { listOf(chapter) },
            startPageIndex = unitStates.firstOrNull { it.unitId == chapter.id }?.let { if (it.completed) 0 else it.position.toInt() }
                ?: if (currentProgress?.chapterId == chapter.id) currentProgress.position.toInt() else 0,
            readingSubtype = readingSubtype,
            isWebtoon = cachedCatalog?.isWebtoon == true || com.tsumugi.app.data.model.ReadingSubtype.isWebtoonLike(
                subtype = readingSubtype,
                genres = cachedCatalog?.genres.orEmpty(),
                format = cachedCatalog?.format,
                subtitle = subtitle
            ),
            loadPages = { ch ->
                val offline = container.downloadManager.resolveLocalMangaPages(mediaId, ch.id)
                if (!offline.isNullOrEmpty()) {
                    offline
                } else {
                    when {
                        ch.sourceKind == "local-cbz" && !libraryItem?.localUri.isNullOrBlank() -> {
                            LocalMediaReaders.extractCbz(context, requireNotNull(libraryItem?.localUri).toUri(), mediaId)
                        }
                        ch.sourceKind.startsWith("extjar:") -> {
                            container.externalJarEngine.fetchPages(ch.id)
                        }
                        ch.sourceKind.startsWith("extrepo-manga:") -> {
                            container.externalRepoEngine.fetchMangaPages(ch.id)
                        }
                        else -> emptyList()
                    }
                }
            }
        )
        onOpenMangaReader()
    }

    var pendingHomeAction by androidx.compose.runtime.saveable.rememberSaveable(mediaId) { mutableStateOf(homeAction) }
    LaunchedEffect(pendingHomeAction, videoMeta, loadingMeta, chaptersInOrder, probingRemaining, currentProgress, unitStates, subtype) {
        val action = pendingHomeAction ?: return@LaunchedEffect
        if (action == "similar") {
            showRelated = true
            pendingHomeAction = null
            return@LaunchedEffect
        }
        if (mediaType == MediaType.MANGA && chaptersInOrder.isEmpty()) return@LaunchedEffect
        if (mediaType == MediaType.VIDEO && (loadingMeta || !vm.videoMetaLoaded || title == "Sem título")) return@LaunchedEffect
        val progress = container.database.progressDao().getByMediaId(mediaId)
        if (progress != currentProgress) return@LaunchedEffect
        val done = container.database.unitStateDao().getFor(mediaId).filter { it.completed }.map { it.unitId }.toSet()
        val next = action == "next"
        if (mediaType == MediaType.MANGA) {
            val index = chaptersInOrder.indexOfFirst { it.id == progress?.chapterId }
            if (index < 0 && progress?.chapterId != null && probingRemaining > 0) return@LaunchedEffect
            pendingHomeAction = null
            val target = when {
                index < 0 && progress?.chapterId != null -> null
                next -> chaptersInOrder.drop(index + 1).firstOrNull { it.id !in done }
                else -> resumeTarget(chaptersInOrder, progress?.chapterId, done) { it.id }
            }
            if (target == null) downloadFeedback = s.noResults
            else if (next) scope.launch {
                container.downloadManager.enqueueMangaChapter(mediaId, title, coverUrl, target)
                downloadFeedback = null
            } else openMangaChapter(target)
        } else {
            pendingHomeAction = null
            val movie = subtype == VideoSubtype.MOVIE || isAnimeMovie
            // A direct Continue action may explicitly resume a special from history.
            val last = allEpisodes.firstOrNull { it.id == progress?.episodeId }
            val startSeason = last?.season ?: selectedSeason
            val queue = guide.playbackQueue(startSeason)
            val index = queue.indexOfFirst { it.id == progress?.episodeId }
            val target = if (next) queue.drop(index + 1).firstOrNull { it.id !in done }
                else guide.resume(startSeason, progress?.episodeId, done)
            if ((progress?.episodeId != null && index < 0 && !movie) ||
                target == null && (next || allEpisodes.isNotEmpty() || !movie)) {
                downloadFeedback = s.noResults
            } else {
                if (target != null) vm.chosenSeason = target.season
                if (next || !launchOfflineVideoIfAvailable(target)) openStreamPicker(target)
            }
        }
    }

    if (showRelated) {
        RecommendationsSheet(container, title, when {
            !canSuggest -> s.disabledSource
            isAniTitle -> s.recommendedBy
            else -> s.relatedGenre
        }, relatedLoading, relatedItems, { relatedVersion++ }, { showRelated = false }, onOpenDetails)
    }

    val chapterRows = if (showEditions) chapterGuide.editions else filteredChapters
    val readCount = remember(chapterRows, completedUnitIds) { chapterRows.count { it.id in completedUnitIds } }
    val displayedChapters = if (chaptersAscending) chapterRows.asReversed() else chapterRows

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 40.dp),
            verticalArrangement = Arrangement.Top
        ) {
            // Full-Bleed Cinematic Backdrop + Poster + Title Header
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(290.dp)
                ) {
                    val heroImg = backdropUrl ?: poster
                    if (!heroImg.isNullOrBlank()) {
                        AsyncImage(
                            model = heroImg,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize().background(palette.surface))
                    }
                    // Multi-stop gradient melting seamlessly into palette.bg
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color(0x70111211),
                                    0.40f to Color(0x28111211),
                                    0.78f to palette.bg.copy(alpha = 0.88f),
                                    1.0f to palette.bg
                                )
                            )
                    )

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Box(
                            modifier = Modifier
                                .width(102.dp)
                                .aspectRatio(2f / 3f)
                                .shadow(12.dp, RoundedCornerShape(TsumugiRadius.md))
                                .clip(RoundedCornerShape(TsumugiRadius.md))
                                .background(palette.surface)
                                .clickable(onClickLabel = s.viewCover) { showCover = true },
                            contentAlignment = Alignment.Center
                        ) {
                            if (!poster.isNullOrBlank()) {
                                AsyncImage(
                                    model = poster,
                                    contentDescription = title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(mediaTypeIcon(mediaType), null, tint = palette.labelTertiary, modifier = Modifier.size(28.dp))
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(bottom = 4.dp)
                        ) {
                            Text(
                                text = when {
                                    mediaType == MediaType.MANGA -> s.kickerManga
                                    subtype == VideoSubtype.ANIME -> s.kickerAnime
                                    subtype == VideoSubtype.SERIES -> s.kickerSeries
                                    else -> s.kickerMovie
                                },
                                style = TsumugiType.micro,
                                color = palette.accent
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = title,
                                style = TsumugiType.largeTitle,
                                color = palette.label,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = subtitle,
                                    style = TsumugiType.subhead,
                                    color = palette.labelSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Primary Action Row (Warm Amber CTA + Library pill)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(palette.accent)
                            .clickable {
                                when (mediaType) {
                                    MediaType.VIDEO -> {
                                        if (allEpisodes.isNotEmpty()) {
                                            val resumeEp = guide.resume(selectedSeason, currentProgress?.episodeId, completedUnitIds) ?: return@clickable
                                            vm.chosenSeason = resumeEp.season
                                            if (!launchOfflineVideoIfAvailable(resumeEp)) openStreamPicker(resumeEp)
                                        } else {
                                            if (!launchOfflineVideoIfAvailable(null)) openStreamPicker(null)
                                        }
                                    }
                                    MediaType.MANGA -> {
                                        val target = resumeTarget(chaptersInOrder, currentProgress?.chapterId, completedUnitIds) { it.id }
                                        if (target != null) openMangaChapter(target)
                                    }
                                }
                            }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (mediaType == MediaType.VIDEO) Icons.Outlined.PlayArrow else Icons.AutoMirrored.Outlined.MenuBook,
                            contentDescription = null,
                            tint = palette.accentText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (currentProgress != null) {
                                if (mediaType == MediaType.VIDEO) s.continueWatching else s.continueReading
                            } else if (mediaType == MediaType.VIDEO) s.watch else s.read,
                            style = TsumugiType.subheadMedium,
                            color = palette.accentText
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (libraryItem != null) palette.accentSoft else palette.surface)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                scope.launch {
                                    if (libraryItem != null) {
                                        container.removeFavorites(listOf(mediaId))
                                    } else {
                                        container.saveFavorite(
                                            LibraryEntity(
                                                id = mediaId,
                                                type = mediaType,
                                                subtype = if (mediaType == MediaType.VIDEO) subtype else null,
                                                source = cachedCatalog?.source ?: "catalog",
                                                title = title,
                                                subtitle = subtitle,
                                                description = description,
                                                coverUrl = coverUrl,
                                                backdropUrl = backdropUrl,
                                                year = cachedCatalog?.year ?: videoMeta?.year,
                                                rating = cachedCatalog?.rating ?: videoMeta?.rating,
                                                preferredSourceKey = activeMangaSourceKey,
                                                imdbId = resolvedImdbId,
                                                readingSubtype = readingSubtype
                                            )
                                        )
                                    }
                                }
                            }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (libraryItem != null) Icons.Outlined.Check else Icons.Outlined.Add,
                            contentDescription = null,
                            tint = if (libraryItem != null) palette.accent else palette.label,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (libraryItem != null) s.saved else s.save,
                            style = TsumugiType.subheadMedium,
                            color = if (libraryItem != null) palette.accent else palette.label
                        )
                    }

                    // Direct Collections shortcut pill (auto-saves to Archive if needed)
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (assignedCategories.isNotEmpty()) palette.accentSoft else palette.surface)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch {
                                    if (libraryItem == null) {
                                        container.saveFavorite(
                                            LibraryEntity(
                                                id = mediaId,
                                                type = mediaType,
                                                subtype = if (mediaType == MediaType.VIDEO) subtype else null,
                                                source = cachedCatalog?.source ?: "catalog",
                                                title = title,
                                                subtitle = subtitle,
                                                description = description,
                                                coverUrl = coverUrl,
                                                backdropUrl = backdropUrl,
                                                year = cachedCatalog?.year ?: videoMeta?.year,
                                                rating = cachedCatalog?.rating ?: videoMeta?.rating,
                                                preferredSourceKey = activeMangaSourceKey,
                                                imdbId = resolvedImdbId,
                                                readingSubtype = readingSubtype
                                            )
                                        )
                                    }
                                    showCollectionsSheet = true
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Label,
                            contentDescription = s.collectionsLabel,
                            tint = if (assignedCategories.isNotEmpty()) palette.accent else palette.label,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Quick assigned collection chips (when user has organized this title)
            if (assignedCategories.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        assignedCategories.forEach { cat ->
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(palette.accentSoft)
                                    .clickable { showCollectionsSheet = true }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(cat.name, style = TsumugiType.caption, color = palette.accent)
                            }
                        }
                    }
                }
            }

            item(key = "workActions") {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.TextButton(onClick = { showRelated = true }) { Text(s.similarTitles) }
                }
            }
            if (!description.isNullOrBlank()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 18.dp)
                            .clip(RoundedCornerShape(TsumugiRadius.lg))
                            .background(palette.surface)
                            .clickable { vm.synopsisExpanded = !vm.synopsisExpanded }
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = description,
                            style = TsumugiType.body,
                            color = palette.labelSecondary,
                            maxLines = if (synopsisExpanded) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (description.length > 170) {
                            Text(
                                text = if (synopsisExpanded) s.readLess else s.readMore,
                                style = TsumugiType.caption,
                                color = palette.accent
                            )
                        }
                    }
                }
            }

            if (currentProgress != null) {
                item {
                    Column(
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.5.dp)
                                .clip(CircleShape)
                                .background(palette.fill)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((currentProgress.percent / 100f).coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .background(palette.accent)
                            )
                        }
                        Text(currentProgress.unitLabel, style = TsumugiType.caption, color = palette.labelSecondary)
                    }
                }
            }

            // Video Episodes
            if (mediaType == MediaType.VIDEO && loadingMeta) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(top = 18.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accent, strokeWidth = 2.dp)
                    }
                }
            } else if (mediaType == MediaType.VIDEO && seasons.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                SectionHeader(title = s.episodes, count = seasonEpisodes.size)
                            }
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(palette.accent)
                                    .clickable(enabled = !batchSeasonBusy) {
                                        requestNotifPermissionIfNeeded()
                                        batchSeasonBusy = true
                                        downloadFeedback = "Buscando fontes para T$selectedSeason..."
                                        scope.launch {
                                            var queued = 0
                                            for (ep in seasonEpisodes) {
                                                if (downloadsByUnit[ep.id]?.status == DownloadStatus.COMPLETED) continue
                                                val epStreams = fetchAllVideoStreams(ep)
                                                val best = epStreams.firstOrNull {
                                                    !it.isExternalLink && it.url.startsWith("http") && !it.url.endsWith(".torrent", true)
                                                } ?: continue
                                                val subs = runCatching {
                                                    container.stremioService.fetchSubtitles(extensions, "series", ep.id)
                                                }.getOrDefault(emptyList())
                                                val label = "T${ep.season} · E${ep.episode.toString().padStart(2, '0')} · ${ep.title}"
                                                val err = container.downloadManager.enqueueVideo(
                                                    mediaId = mediaId,
                                                    title = title,
                                                    coverUrl = coverUrl,
                                                    unitId = ep.id,
                                                    unitLabel = label,
                                                    stream = best,
                                                    subtitle = subs.firstOrNull()
                                                )
                                                if (err == null) queued++
                                            }
                                            batchSeasonBusy = false
                                            downloadFeedback = if (queued > 0) null else {
                                                "Nenhum stream HTTP/HLS encontrado para baixar T$selectedSeason."
                                            }
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (batchSeasonBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = palette.accentText)
                                } else {
                                    Icon(Icons.Outlined.Download, null, tint = palette.accentText, modifier = Modifier.size(16.dp))
                                }
                                Text(
                                    text = if (batchSeasonBusy) "${s.queue}..." else "${s.download} T$selectedSeason",
                                    style = TsumugiType.caption,
                                    color = palette.accentText
                                )
                            }
                        }
                        if (!downloadFeedback.isNullOrBlank()) {
                            Text(downloadFeedback!!, style = TsumugiType.caption, color = palette.accent)
                        }
                        if (seasons.size > 1) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberRestorableScrollState(vm.seasonsScrollAnchor)),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                seasons.forEach { s ->
                                    val active = s == selectedSeason
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (active) palette.accent else palette.surface)
                                            .clickable { vm.chosenSeason = s }
                                            .padding(horizontal = 14.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = if (s == 0) "Especiais" else "T$s",
                                            style = TsumugiType.caption,
                                            color = if (active) palette.accentText else palette.labelSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                itemsIndexed(
                    items = seasonEpisodes,
                    key = { index, ep -> "episode|$selectedSeason|$index|${ep.id}" },
                    contentType = { _, _ -> "episode" }
                ) { index, ep ->
                    val epDl = downloadsByUnit[ep.id]
                    val epWatched = ep.id in completedUnitIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = if (index == 0) 12.dp else 8.dp)
                            .clip(RoundedCornerShape(TsumugiRadius.lg))
                            .background(palette.surface)
                            .clickable {
                                if (!launchOfflineVideoIfAvailable(ep)) {
                                    openStreamPicker(ep)
                                }
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(102.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(TsumugiRadius.md))
                                .background(palette.surfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!ep.thumbnail.isNullOrBlank()) {
                                AsyncImage(
                                    model = ep.thumbnail,
                                    contentDescription = ep.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Outlined.PlayArrow, null, tint = palette.labelTertiary)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = buildString {
                                    append("T${ep.season} · E${ep.episode.toString().padStart(2, '0')}")
                                    if (epWatched) append(" · Visto")
                                },
                                style = TsumugiType.micro,
                                color = if (epWatched) palette.labelTertiary else palette.accent
                            )
                            Text(
                                text = ep.title,
                                style = TsumugiType.bodyMedium,
                                color = if (epWatched) palette.labelSecondary else palette.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (epDl?.status == DownloadStatus.RUNNING || epDl?.status == DownloadStatus.QUEUED) {
                                Text(
                                    text = if (epDl.status == DownloadStatus.RUNNING) {
                                        "${s.downloading} · ${epDl.progress}%"
                                    } else s.queue,
                                    style = TsumugiType.micro,
                                    color = palette.accent,
                                    maxLines = 1
                                )
                            }
                        }
                        val epResolving = ep.id in resolvingEpisodeIds
                        DownloadUnitButton(
                            status = epDl?.status,
                            progress = epDl?.progress ?: 0,
                            busy = epResolving,
                            contentDescription = s.download,
                            onStart = {
                                requestNotifPermissionIfNeeded()
                                if (ep.id in resolvingEpisodeIds) return@DownloadUnitButton
                                resolvingEpisodeIds = resolvingEpisodeIds + ep.id
                                scope.launch {
                                    try {
                                        val epStreams = fetchAllVideoStreams(ep)
                                        val best = epStreams.firstOrNull {
                                            !it.isExternalLink && it.url.startsWith("http") && !it.url.endsWith(".torrent", true)
                                        }
                                        if (best == null) {
                                            downloadFeedback = "Nenhum stream HTTP/HLS encontrado para E${ep.episode}."
                                        } else {
                                            val subs = runCatching {
                                                container.stremioService.fetchSubtitles(extensions, "series", ep.id)
                                            }.getOrDefault(emptyList())
                                            val label = "T${ep.season} · E${ep.episode.toString().padStart(2, '0')} · ${ep.title}"
                                            val err = container.downloadManager.enqueueVideo(
                                                mediaId = mediaId,
                                                title = title,
                                                coverUrl = coverUrl,
                                                unitId = ep.id,
                                                unitLabel = label,
                                                stream = best,
                                                subtitle = subs.firstOrNull()
                                            )
                                            downloadFeedback = err
                                        }
                                    } finally {
                                        resolvingEpisodeIds = resolvingEpisodeIds - ep.id
                                    }
                                }
                            },
                            onPause = { epDl?.let { container.downloadManager.pause(it.id) } },
                            onResume = {
                                requestNotifPermissionIfNeeded()
                                epDl?.let { container.downloadManager.resume(it.id) }
                            },
                            onCompletedTap = {
                                epDl?.let { pendingDeleteDownload = it.id to it.unitLabel }
                            }
                        )
                    }
                }
            }

            // Manga Chapters (Header + Source Picker + Controls + Virtualized FULL chapter list!)
            if (mediaType == MediaType.MANGA) {
                item {
                    Column(
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                Column {
                                    SectionHeader(title = s.chapters, count = chapterRows.size.takeUnless { loadingChapters })
                                    if (chapterRows.isNotEmpty()) Text(
                                        if (s.code == "pt") "$readCount lidos · ${chapterRows.size - readCount} não lidos"
                                        else "$readCount read · ${chapterRows.size - readCount} unread",
                                        style = TsumugiType.caption, color = palette.labelSecondary
                                    )
                                }
                            }
                            if (probingRemaining > 0 && filteredChapters.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(12.dp),
                                        strokeWidth = 1.6.dp,
                                        color = palette.labelTertiary
                                    )
                                    Text(
                                        text = "Verificando fontes...",
                                        style = TsumugiType.caption,
                                        color = palette.labelTertiary
                                    )
                                }
                            }
                        }
                        if (!loadingChapters && chapterErrors.isNotEmpty()) {
                            Text(s.loadError + " · " + chapterErrors.values.joinToString(), style = TsumugiType.caption,
                                color = palette.labelSecondary)
                            androidx.compose.material3.TextButton(onClick = {
                                vm.chaptersLoadedSignature = null
                                chapterRetry++
                            }) { Text(if (s.code == "pt") "Tentar novamente" else "Retry") }
                        }
                        if (!isDirectManga && sourcesWithChapters.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberRestorableScrollState(vm.sourcesScrollAnchor)),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                sourcesWithChapters.forEach { (srcKey, srcTitle) ->
                                    val active = activeMangaSourceKey == srcKey
                                    val count = chaptersBySource[srcKey]?.count ?: 0
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (active) palette.accent else palette.surface)
                                            .clickable { vm.manualSource = true; vm.activeMangaSourceKey = srcKey }
                                            .padding(horizontal = 14.dp, vertical = 7.dp)
                                    ) {
                                        Text(
                                            text = "$srcTitle · $count",
                                            style = TsumugiType.caption,
                                            color = if (active) palette.accentText else palette.labelSecondary
                                        )
                                    }
                                }
                            }
                        }
                        if (loadingChapters) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = palette.labelSecondary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = if (probingRemaining > 0) {
                                        s.loadingChapters
                                    } else {
                                        s.loadingChapters
                                    },
                                    style = TsumugiType.caption,
                                    color = palette.labelSecondary
                                )
                            }
                        } else if (filteredChapters.isEmpty()) {
                            val hasAnyMangaSource = enabledExternalSources.isNotEmpty() || enabledRepoManga.isNotEmpty()
                            GroupedCard {
                                GroupedRow(
                                    title = if (!hasAnyMangaSource && !isDirectManga) {
                                        s.noMangaSourcesTitle
                                    } else {
                                        if (chapterErrors.isEmpty()) s.noChapters else s.sources
                                    },
                                    subtitle = if (!hasAnyMangaSource && !isDirectManga) {
                                        s.readHint
                                    } else {
                                        if (chapterErrors.isEmpty()) s.noResults else s.rowSourcesTitle
                                    },
                                    showChevron = true,
                                    onClick = onOpenExtensions
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (chaptersAscending) palette.accentSoft else palette.surface)
                                            .clickable {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                vm.chaptersAscending = !vm.chaptersAscending
                                            }
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = if (s.code == "pt") {
                                                if (chaptersAscending) "Mais antigos ↑" else "Mais novos ↓"
                                            } else {
                                                if (chaptersAscending) "Oldest ↑" else "Newest ↓"
                                            },
                                            style = TsumugiType.caption,
                                            color = if (chaptersAscending) palette.accent else palette.label
                                        )
                                    }
                                    if (chapterGuide.editions.size > chapterGuide.count) {
                                        com.tsumugi.app.ui.components.TsumugiFilterPill(
                                            label = s.chapterEditions + " · " + chapterGuide.editions.size,
                                            selected = showEditions,
                                            onClick = { showEditions = !showEditions }
                                        )
                                    }
                                }
                                if (libraryItem?.source != "local-cbz") {
                                    val unreadAsc = remember(filteredChapters, completedUnitIds) {
                                        chaptersInOrder.filter { it.id !in completedUnitIds }
                                    }
                                    if (unreadAsc.isNotEmpty()) {
                                        Spacer(Modifier.width(8.dp))
                                        Box {
                                            Row(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(palette.accent)
                                                    .clickable {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        showMangaDownloadMenu = true
                                                    }
                                                    .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Download,
                                                    contentDescription = null,
                                                    tint = palette.accentText,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = s.download,
                                                    style = TsumugiType.caption,
                                                    color = palette.accentText
                                                )
                                                Icon(
                                                    Icons.Outlined.ArrowDropDown,
                                                    contentDescription = null,
                                                    tint = palette.accentText,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = showMangaDownloadMenu,
                                                onDismissRequest = { showMangaDownloadMenu = false },
                                                containerColor = palette.surfaceElevated,
                                                shape = RoundedCornerShape(TsumugiRadius.md)
                                            ) {
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = if (s.code == "pt") "Próximos 5 capítulos" else "Next 5 chapters",
                                                            style = TsumugiType.bodyMedium,
                                                            color = palette.label
                                                        )
                                                    },
                                                    onClick = {
                                                        showMangaDownloadMenu = false
                                                        requestNotifPermissionIfNeeded()
                                                        val next5 = unreadAsc.take(5)
                                                        if (next5.isNotEmpty()) {
                                                            scope.launch {
                                                                container.downloadManager.enqueueMangaChapters(mediaId, title, coverUrl, next5)
                                                                downloadFeedback = null
                                                            }
                                                        }
                                                    }
                                                )
                                                if (unreadAsc.size > 5) {
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                text = if (s.code == "pt") "Próximos 10 capítulos" else "Next 10 chapters",
                                                                style = TsumugiType.bodyMedium,
                                                                color = palette.label
                                                            )
                                                        },
                                                        onClick = {
                                                            showMangaDownloadMenu = false
                                                            requestNotifPermissionIfNeeded()
                                                            val next10 = unreadAsc.take(10)
                                                            if (next10.isNotEmpty()) {
                                                                scope.launch {
                                                                    container.downloadManager.enqueueMangaChapters(mediaId, title, coverUrl, next10)
                                                                    downloadFeedback = null
                                                                }
                                                            }
                                                        }
                                                    )
                                                }
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = if (s.code == "pt") "Todos não lidos (${unreadAsc.size})" else "All unread (${unreadAsc.size})",
                                                            style = TsumugiType.bodyMedium,
                                                            color = palette.label
                                                        )
                                                    },
                                                    onClick = {
                                                        showMangaDownloadMenu = false
                                                        requestNotifPermissionIfNeeded()
                                                        scope.launch {
                                                            container.downloadManager.enqueueMangaChapters(mediaId, title, coverUrl, unreadAsc)
                                                            downloadFeedback = null
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (!downloadFeedback.isNullOrBlank()) {
                                Text(downloadFeedback!!, style = TsumugiType.caption, color = palette.accent)
                            }
                        }
                    }
                }

                // Virtualized chapter rows — renders ALL chapters (even 1,000+) at 120fps!
                if (!loadingChapters && displayedChapters.isNotEmpty()) {
                    val lastIdx = displayedChapters.lastIndex
                    itemsIndexed(
                        items = displayedChapters,
                        key = { idx, ch -> "ch_${ch.id}_$idx" }
                    ) { idx, ch ->
                        val shape = when {
                            lastIdx == 0 -> RoundedCornerShape(TsumugiRadius.lg)
                            idx == 0 -> RoundedCornerShape(topStart = TsumugiRadius.lg, topEnd = TsumugiRadius.lg)
                            idx == lastIdx -> RoundedCornerShape(bottomStart = TsumugiRadius.lg, bottomEnd = TsumugiRadius.lg)
                            else -> RoundedCornerShape(0.dp)
                        }
                        val chDl = downloadsByUnit[ch.id]
                        val chRead = ch.id in completedUnitIds
                        val savedChapter = statesByChapter[ch.id]
                        val position = savedChapter?.position ?: currentProgress?.takeIf { it.chapterId == ch.id }?.position
                        val pt = s.code == "pt"
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(shape)
                                .background(palette.surface)
                        ) {
                            if (idx > 0) GroupedDivider()
                            val chSubtitle = if (chDl?.status == DownloadStatus.RUNNING) {
                                "${s.downloading} · ${chDl.progress}%"
                            } else if (chDl?.status == DownloadStatus.QUEUED) {
                                s.queue
                            } else {
                                listOfNotNull(
                                    ch.sourceName,
                                    ch.language?.uppercase(),
                                    ch.scanlator,
                                    ch.pagesCount?.let { "${s.page} · $it" },
                                ).joinToString(" · ")
                            }
                            GroupedRow(
                                title = ch.title,
                                subtitle = chSubtitle,
                                muted = chRead,
                                value = when {
                                    chRead -> if (pt) "Lido" else "Read"
                                    position != null && (position > 0 || (currentProgress?.chapterId == ch.id &&
                                        currentProgress.updatedAt >= (savedChapter?.updatedAt ?: 0L))) ->
                                        if (pt) "Lendo · Pág. ${position + 1}" else "Reading · p. ${position + 1}"
                                    else -> null
                                },
                                leading = {
                                    androidx.compose.material3.IconButton(onClick = {
                                        scope.launch {
                                            container.database.unitStateDao().upsert(
                                                UnitStateEntity(mediaId, ch.id, completed = !chRead,
                                                    position = if (chRead) 0L else position ?: 0L)
                                            )
                                        }
                                    }) {
                                        Icon(
                                            if (chRead) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                            if (chRead) {
                                                if (pt) "Marcar como não lido" else "Mark unread"
                                            } else if (pt) "Marcar como lido" else "Mark read",
                                            tint = if (chRead) palette.labelSecondary else palette.accentText,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                },
                                trailing = if (ch.sourceKind != "local-cbz") {
                                    {
                                        DownloadUnitButton(
                                            status = chDl?.status,
                                            progress = chDl?.progress ?: 0,
                                            busy = false,
                                            contentDescription = s.download,
                                            onStart = {
                                                requestNotifPermissionIfNeeded()
                                                scope.launch {
                                                    container.downloadManager.enqueueMangaChapter(mediaId, title, coverUrl, ch)
                                                    downloadFeedback = null
                                                }
                                            },
                                            onPause = { chDl?.let { container.downloadManager.pause(it.id) } },
                                            onResume = {
                                                requestNotifPermissionIfNeeded()
                                                chDl?.let { container.downloadManager.resume(it.id) }
                                            },
                                            onCompletedTap = {
                                                chDl?.let { pendingDeleteDownload = it.id to it.unitLabel }
                                            }
                                        )
                                    }
                                } else null,
                                showChevron = false,
                                onClick = { openMangaChapter(ch) }
                            )
                        }
                    }
                }
            }

            // Library Categories & Remove
            if (libraryItem != null) {
                item {
                    GroupedCard(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)) {
                        GroupedRow(
                            title = s.collectionsLabel,
                            subtitle = if (assignedCategories.isEmpty()) s.add else assignedCategories.joinToString(" · ") { it.name },
                            icon = Icons.AutoMirrored.Outlined.Label,
                            showChevron = true,
                            onClick = { showCollectionsSheet = true }
                        )
                        GroupedDivider()
                        GroupedRow(
                            title = s.removeLibrary,
                            icon = Icons.Outlined.DeleteOutline,
                            destructive = true,
                            onClick = {
                                scope.launch { container.removeFavorites(listOf(mediaId)) }
                            }
                        )
                    }
                }
            }

            // "Parecidos com este" Related Recommendations Shelf
            if (relatedItems.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.padding(top = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = TsumugiSpacing.screen),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            SectionHeader(title = s.similarTitles)
                            Text(if (isAniTitle) s.recommendedBy else s.relatedGenre, style = TsumugiType.caption, color = palette.labelSecondary)
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(relatedItems, key = { "rel|${it.id}" }) { item ->
                                val tag = when {
                                    item.type == MediaType.MANGA -> s.singularManga
                                    item.subtype == VideoSubtype.ANIME -> s.singularAnime
                                    item.subtype == VideoSubtype.SERIES -> s.singularSeries
                                    else -> s.singularMovie
                                }
                                PosterTile(
                                    title = item.title,
                                    categoryTag = tag,
                                    metaRight = item.year,
                                    coverUrl = CoverFiles.display(item.id, item.coverUrl),
                                    mediaType = item.type,
                                    width = 118.dp,
                                    onClick = { onOpenDetails(item.type, item.id) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Floating translucent circular Back button pinned over the full-bleed backdrop
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .size(40.dp)
                .clip(CircleShape)
                .background(palette.badgeBg)
                .clickable { onBack() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = s.back,
                tint = palette.onMedia,
                modifier = Modifier.size(19.dp)
            )
        }
    }

    // Video Stream Picker ModalBottomSheet (replaces cramped AlertDialog)
    if (showStreamDialog) {
        val groups = remember(streams) { streams.groupBy { it.sourceName.trim().ifBlank { s.source } } }
        val dismiss = { streamJob?.cancel(); showStreamDialog = false }
        val targetOfflineId = activeEpTarget?.first ?: (resolvedImdbId ?: mediaId)
        val localReady = downloadsByUnit[targetOfflineId]?.status == DownloadStatus.COMPLETED
        var expanded by remember(targetOfflineId) { mutableStateOf<String?>(null) }
        androidx.compose.ui.window.Dialog(
            onDismissRequest = dismiss,
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(Modifier.fillMaxSize().background(palette.bg).statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(s.sourcesTitle + " · " + groups.size, style = TsumugiType.headline, color = palette.label)
                        Text(activeEpTarget?.second ?: title, style = TsumugiType.caption, color = palette.labelSecondary)
                    }
                    androidx.compose.material3.IconButton(onClick = {
                        expanded = null
                        openStreamPicker(activeEpisodeItem)
                    }) { Icon(Icons.Outlined.Refresh, s.retry, tint = palette.accent) }
                    androidx.compose.material3.IconButton(onClick = dismiss) {
                        Icon(Icons.Outlined.Close, s.close, tint = palette.label)
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (loadingStreams) androidx.compose.material3.LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(), color = palette.accent, trackColor = palette.surface
                ) else Spacer(Modifier.height(4.dp))
                val downloadLabel = s.download
                LazyColumn(Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp)) {
                    if (localReady) item {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(TsumugiRadius.md))
                            .background(palette.accentSoft).clickable {
                                dismiss()
                                launchOfflineVideoIfAvailable(activeEpisodeItem)
                            }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(s.downloaded, Modifier.weight(1f), style = TsumugiType.bodyMedium, color = palette.accent)
                            Icon(Icons.Outlined.PlayArrow, null, tint = palette.accent)
                        }
                    }
                    if (!downloadFeedback.isNullOrBlank()) item {
                        Text(downloadFeedback.orEmpty(), style = TsumugiType.caption, color = palette.accent)
                    }
                    if (!loadingStreams && groups.isEmpty()) item {
                        Text(s.noStreamsFound, style = TsumugiType.body, color = palette.labelSecondary)
                    }
                    groups.forEach { (name, options) ->
                        val open = expanded == name
                        item(key = "source:$name") {
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(TsumugiRadius.md))
                                .background(if (open) palette.accentSoft else palette.surface)
                                .clickable { expanded = if (open) null else name }
                                .padding(horizontal = 16.dp, vertical = 15.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(name, Modifier.weight(1f), style = TsumugiType.bodyMedium, color = palette.label)
                                Text(options.size.toString(), style = TsumugiType.caption, color = palette.accent)
                                Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = palette.labelSecondary)
                            }
                        }
                        if (open) itemsIndexed(options) { index, s ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(TsumugiRadius.md))
                                    .background(palette.bg)
                                    .border(1.dp, palette.border, RoundedCornerShape(TsumugiRadius.md))
                                    .clickable { launchStream(s) }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("#" + (index + 1), style = TsumugiType.micro, color = palette.accent)
                                    Text(s.title, style = TsumugiType.subheadMedium, color = palette.label)
                                    if (!s.description.isNullOrBlank()) {
                                        Text(s.description, style = TsumugiType.caption, color = palette.labelSecondary)
                                    }
                                }
                                if (!s.isExternalLink) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(palette.fill)
                                            .clickable {
                                                requestNotifPermissionIfNeeded()
                                                val targetId = activeEpTarget?.first ?: (resolvedImdbId ?: mediaId)
                                                val targetLabel = activeEpTarget?.second ?: title
                                                val kind = if (activeEpisodeItem != null) "series" else stremioType
                                                scope.launch {
                                                    val sub = s.subtitles.firstOrNull() ?: runCatching {
                                                        container.stremioService.fetchSubtitles(extensions, kind, targetId).firstOrNull()
                                                    }.getOrNull()
                                                    val err = container.downloadManager.enqueueVideo(
                                                        mediaId = mediaId,
                                                        title = title,
                                                        coverUrl = coverUrl,
                                                        unitId = targetId,
                                                        unitLabel = targetLabel,
                                                        stream = s,
                                                        subtitle = sub
                                                    )
                                                    downloadFeedback = err
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Outlined.Download, downloadLabel, tint = palette.labelSecondary, modifier = Modifier.size(18.dp))
                                    }
                                    Icon(Icons.Outlined.PlayArrow, null, tint = palette.accent)
                                } else {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.OpenInNew,
                                        null,
                                        tint = palette.accent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Direct Collections Picker & Quick-Create Sheet
    if (showCollectionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCollectionsSheet = false },
            containerColor = palette.surface,
            contentColor = palette.label
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = TsumugiSpacing.sheet, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(s.collectionsLabel, style = TsumugiType.headline, color = palette.label)
                if (categories.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        categories.forEach { cat ->
                            val isAssigned = cat.id in assignedCategoryIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isAssigned) palette.accentSoft else palette.surfaceElevated)
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val next = if (isAssigned) assignedCategoryIds - cat.id else assignedCategoryIds + cat.id
                                        scope.launch {
                                            container.database.categoryDao().setCategories(listOf(mediaId), next.toList())
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = cat.name,
                                    style = TsumugiType.bodyMedium,
                                    color = if (isAssigned) palette.accent else palette.label
                                )
                                if (isAssigned) {
                                    Icon(Icons.Outlined.Check, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TsumugiTextField(
                        value = newCollectionName,
                        onValueChange = { newCollectionName = it },
                        placeholder = s.newCollection,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(if (newCollectionName.isNotBlank()) palette.accent else palette.surfaceElevated)
                            .clickable(enabled = newCollectionName.isNotBlank()) {
                                val clean = newCollectionName.trim()
                                if (clean.isNotEmpty()) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scope.launch {
                                        val newId = container.database.categoryDao().upsert(
                                            CategoryEntity(name = clean, sortOrder = categories.size)
                                        )
                                        val next = (assignedCategoryIds + newId).toList()
                                        container.database.categoryDao().setCategories(listOf(mediaId), next)
                                        newCollectionName = ""
                                    }
                                }
                            }
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = s.add,
                            style = TsumugiType.subheadMedium,
                            color = if (newCollectionName.isNotBlank()) palette.accentText else palette.labelTertiary
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    pendingDeleteDownload?.let { (dlId, dlLabel) ->
        AlertDialog(
            onDismissRequest = { pendingDeleteDownload = null },
            containerColor = palette.surface,
            titleContentColor = palette.label,
            textContentColor = palette.labelSecondary,
            title = {
                Text(
                    if (s.code == "pt") "Remover download?" else "Delete download?",
                    style = TsumugiType.headline
                )
            },
            text = {
                Text(
                    if (s.code == "pt") "Apagar o arquivo offline de \"$dlLabel\"?" else "Delete the offline file for \"$dlLabel\"?",
                    style = TsumugiType.body
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        container.downloadManager.cancelAndDelete(dlId)
                        pendingDeleteDownload = null
                    }
                ) {
                    Text(s.remove, color = palette.destructive, style = TsumugiType.bodyMedium)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDownload = null }) {
                    Text(s.cancel, color = palette.labelSecondary, style = TsumugiType.bodyMedium)
                }
            }
        )
    }
}

@Composable
private fun DownloadUnitButton(
    status: DownloadStatus?,
    progress: Int,
    busy: Boolean,
    contentDescription: String,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCompletedTap: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val haptics = LocalHapticFeedback.current
    when {
        busy -> {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = palette.accent,
                    strokeWidth = 2.2.dp
                )
            }
        }
        status == DownloadStatus.COMPLETED -> {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCompletedTap()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = "Baixado",
                    tint = palette.accentText,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        status == DownloadStatus.RUNNING || status == DownloadStatus.QUEUED -> {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceElevated)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPause()
                    },
                contentAlignment = Alignment.Center
            ) {
                if (status == DownloadStatus.RUNNING && progress > 0) {
                    CircularProgressIndicator(
                        progress = { (progress / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier.size(34.dp),
                        color = palette.accent,
                        trackColor = palette.fill,
                        strokeWidth = 2.6.dp
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(34.dp),
                        color = palette.accent,
                        strokeWidth = 2.4.dp
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.Pause,
                    contentDescription = "Pausar",
                    tint = palette.accent,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        status == DownloadStatus.PAUSED -> {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceElevated)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onResume()
                    },
                contentAlignment = Alignment.Center
            ) {
                if (progress > 0) {
                    CircularProgressIndicator(
                        progress = { (progress / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier.size(34.dp),
                        color = palette.labelTertiary,
                        trackColor = palette.fill,
                        strokeWidth = 2.2.dp
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = "Retomar",
                    tint = palette.accent,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
        status == DownloadStatus.FAILED -> {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.destructive.copy(alpha = 0.14f))
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onResume()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "Tentar novamente",
                    tint = palette.destructive,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        else -> {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceElevated)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onStart()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Download,
                    contentDescription = contentDescription,
                    tint = palette.labelSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
