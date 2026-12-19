package com.tsumugi.app.ui.screens

import com.tsumugi.app.platform.platformDatabaseTransaction
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.MoreVert
import com.tsumugi.app.data.model.FavoriteLayout
import com.tsumugi.app.ui.theme.tsumugiSwitchColors
import com.tsumugi.app.ui.theme.TsumugiSpacing
import com.tsumugi.app.data.local.CoverFiles
import com.tsumugi.app.ui.rememberRestorableLazyListState
import com.tsumugi.app.ui.rememberRestorableScrollState
import android.net.Uri
import com.tsumugi.app.platform.PlatformBackHandler
import com.tsumugi.app.platform.platformDisplayName
import com.tsumugi.app.platform.rememberPlatformFileOpener
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import com.tsumugi.app.platform.LocalAppContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.tsumugi.app.ActiveMangaSession
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.local.CategoryEntity
import com.tsumugi.app.data.local.DownloadStatus
import com.tsumugi.app.data.local.LibraryEntity
import com.tsumugi.app.data.local.LocalMediaReaders
import com.tsumugi.app.data.model.LibrarySortBy
import com.tsumugi.app.data.model.LibraryViewMode
import com.tsumugi.app.data.model.MangaChapter
import com.tsumugi.app.data.model.MediaTabs
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.model.ReadingSubtype
import com.tsumugi.app.data.model.VideoSubtype
import com.tsumugi.app.data.workers.LibraryUpdateManager
import com.tsumugi.app.ui.components.TsumugiFilterPill
import com.tsumugi.app.ui.components.TsumugiPrimaryButton
import com.tsumugi.app.ui.components.TsumugiProgressBar
import com.tsumugi.app.ui.components.TsumugiSheetHeader
import com.tsumugi.app.ui.components.TsumugiSwitchRow
import com.tsumugi.app.ui.components.TsumugiTextField
import com.tsumugi.app.ui.components.CollapsibleCardStack
import com.tsumugi.app.ui.components.GroupedDivider
import com.tsumugi.app.ui.components.OrganicIconButton
import com.tsumugi.app.ui.components.OrganicScreenHeader
import com.tsumugi.app.ui.components.ShelfEmptyState
import com.tsumugi.app.ui.components.ShelfSection
import com.tsumugi.app.ui.components.SearchBarField
import com.tsumugi.app.ui.components.SectionHeader
import com.tsumugi.app.ui.components.SlidingSegmentedControl
import com.tsumugi.app.ui.components.StackCardData
import com.tsumugi.app.ui.components.tsumugiAmbientBackdrop
import com.tsumugi.app.ui.components.mediaTypeIcon
import com.tsumugi.app.ui.theme.TsumugiMotion
import com.tsumugi.app.ui.theme.TsumugiRadius
import com.tsumugi.app.ui.theme.TsumugiType
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.LocalTsumugiStrings
import com.tsumugi.app.ui.theme.tsumugiPressScale
import kotlinx.coroutines.launch

private enum class AddMediaChoice(val label: String, val type: MediaType, val subtype: VideoSubtype?) {
    MOVIE("Filme", MediaType.VIDEO, VideoSubtype.MOVIE),
    SERIES("Série", MediaType.VIDEO, VideoSubtype.SERIES),
    ANIME("Anime", MediaType.VIDEO, VideoSubtype.ANIME),
    MANGA("Mangá", MediaType.MANGA, null)
}

private enum class OrganizeTab(val label: String) {
    FILTER("Filtros"), SORT("Ordenação"), DISPLAY("Exibição")
}

private fun itemCategoryTag(item: LibraryEntity, s: com.tsumugi.app.ui.theme.TsumugiStrings): String = when {
    item.type == MediaType.MANGA -> s.singularManga
    item.subtype == VideoSubtype.ANIME -> s.singularAnime
    item.subtype == VideoSubtype.SERIES -> s.singularSeries
    else -> s.singularMovie
}

private fun friendlySourceName(source: String): String = when {
    source == "anilist" -> "AniList"
    source == "myanimelist" || source == "mal" -> "MyAnimeList"
    source == "kitsu" -> "Kitsu"
    source == "appletv" -> "Apple TV"
    source == "stremio" || source == "cinemeta" -> "IMDb"
    source.startsWith("extjar:") -> source.substringAfterLast(':')
    source == "local-cbz" -> "Local (.cbz)"
    source == "manual" -> "Manual"
    else -> source
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    container: TsumugiContainer,
    onOpenDetails: (MediaType, String) -> Unit,
    onOpenMangaReader: () -> Unit,
    onOpenDownloads: () -> Unit = {},
    onOpenExplorer: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val context = LocalAppContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val tabState = container.tabStateStore.library

    val libraryOrNull by container.libraryState.collectAsState()
    val library = libraryOrNull.orEmpty()
    val settings by container.settingsStore.settings.collectAsState()
    fun badgeFor(item: LibraryEntity): String? {
        val updates = item.newUnits.takeIf { settings.libraryShowNewBadge && it > 0 }?.let { "+$it" }
        return updates
    }
    val categoriesOrNull by container.categoriesState.collectAsState()
    val categories = categoriesOrNull.orEmpty()
    val categoryLinks by container.categoryLinksState.collectAsState()
    val progressList by container.progressState.collectAsState()
    val downloads by container.downloadSummaryState.collectAsState()
    val checkingUpdates by LibraryUpdateManager.isChecking.collectAsState()

    val progressByMedia = remember(progressList) { progressList.associateBy { it.mediaId } }
    val completedDownloadsByMedia = remember(downloads) {
        downloads.filter { it.status == DownloadStatus.COMPLETED }.groupingBy { it.mediaId }.eachCount()
    }
    val linksByCategory = remember(categoryLinks) {
        categoryLinks.groupBy({ it.categoryId }, { it.libraryId }).mapValues { it.value.toSet() }
    }

    val mediaTabOptions = remember(s) { MediaTabs.ALL_TABS.map { it to s.tabLabel(it) } }
    val tabs = remember(library, categories, linksByCategory, progressByMedia, settings.favoriteExtraTabs,
        settings.libraryShowCategoryTabs, settings.libraryShowDefaultTab, settings.hideEmptyFavorites, s) {
        favoriteTabs(library, categories, linksByCategory, progressByMedia, settings, s)
    }
    val keys = tabs.map { it.key }
    val pager = androidx.compose.runtime.key(keys) {
        androidx.compose.foundation.pager.rememberPagerState(
            initialPage = keys.indexOf(settings.favoriteLast).coerceAtLeast(0)
        ) { keys.size }
    }
    val currentIndex = pager.settledPage.coerceIn(keys.indices)
    val tab = keys[currentIndex]
    val layout = settings.layoutFor(tab)
    fun updateLayout(change: (FavoriteLayout) -> FavoriteLayout) {
        container.settingsStore.update { old ->
            old.copy(favoriteLayouts = old.favoriteLayouts + (tab to change(old.layoutFor(tab))))
        }
    }
    androidx.compose.runtime.LaunchedEffect(tab, categoriesOrNull != null, libraryOrNull != null) {
        if (categoriesOrNull != null && libraryOrNull != null && settings.favoriteLast != tab)
            container.settingsStore.update { it.copy(favoriteLast = tab) }
    }
    var showSearch by remember { mutableStateOf(tabState.query.isNotEmpty()) }
    var overflow by remember { mutableStateOf(false) }
    val mediaFilter = tabState.tab
    val filterDownloaded = tabState.filterDownloaded
    val filterUnread = tabState.filterUnread
    val filterStarted = tabState.filterStarted
    val filterCompleted = tabState.filterCompleted
    val query = tabState.query

    // Multi-selection & reorder state
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val inSelectionMode = selectedIds.isNotEmpty()
    val reorderMode = tabState.reorderMode

    // Sheets
    var showOrganize by remember { mutableStateOf(false) }
    val organizeTab = OrganizeTab.entries.getOrElse(tabState.organizeTabOrdinal) { OrganizeTab.FILTER }
    var showAddDialog by remember { mutableStateOf(false) }
    var showManageCategories by remember { mutableStateOf(false) }
    var showAssignCategories by remember { mutableStateOf(false) }
    var importFeedback by remember { mutableStateOf<String?>(null) }

    val activeFilterCount = remember(
        mediaFilter, filterDownloaded, filterUnread, filterStarted, filterCompleted
    ) {
        listOf(
            mediaFilter != MediaTabs.ALL,
            filterDownloaded,
            filterUnread,
            filterStarted,
            filterCompleted
        ).count { it }
    }

    val pickCbzFile = rememberPlatformFileOpener(
        mimeTypes = arrayOf("*/*"),
        extensions = listOf("cbz", "zip")
    ) { picked ->
        if (picked == null) return@rememberPlatformFileOpener
        val uri = Uri.parse(picked)
        scope.launch {
            runCatching {
                val fileName = platformDisplayName(context, picked) ?: "Arquivo local"
                val title = fileName.replace(Regex("\\.(cbz|zip)$", RegexOption.IGNORE_CASE), "")
                val id = "cbz-${System.currentTimeMillis()}"
                val meta = LocalMediaReaders.inspectCbzMetadata(context, picked, fileName)
                val pages = LocalMediaReaders.extractCbzPages(context, id, picked)
                val entity = LibraryEntity(
                    id = id,
                    type = MediaType.MANGA,
                    source = "local-cbz",
                    title = title,
                    subtitle = "${pages.size} páginas · .cbz",
                    coverUrl = pages.firstOrNull()?.url,
                    localUri = picked,
                    readingSubtype = meta.subtype
                )
                container.saveFavorite(entity)
                val ch = MangaChapter(
                    id = "$id-ch1",
                    title = title,
                    chapterNumber = "1",
                    pagesCount = pages.size,
                    sourceKind = "local-cbz",
                    sourceName = "Arquivo .cbz"
                )
                container.mangaSession = ActiveMangaSession(
                    mediaId = id,
                    title = title,
                    subtitle = entity.subtitle,
                    coverUrl = entity.coverUrl,
                    chapter = ch,
                    chapters = listOf(ch),
                    startPageIndex = 0,
                    readingSubtype = meta.subtype,
                    isWebtoon = meta.isWebtoon,
                    loadPages = { pages }
                )
                showAddDialog = false
                onOpenMangaReader()
            }.onFailure { importFeedback = it.message }
        }
    }

    fun filterForTab(page: FavoriteTab, layout: FavoriteLayout): List<LibraryEntity> {
        val q = query.trim().lowercase()
        val base = library.filter { item ->
            if (item.id !in page.ids) return@filter false
            val matchesTab = mediaFilter == MediaTabs.ALL || item.mediaKey() == mediaFilter
            val dlCount = completedDownloadsByMedia[item.id] ?: 0
            val prog = progressByMedia[item.id]
            val matchesDl = !filterDownloaded || dlCount > 0 || !item.localUri.isNullOrBlank()
            val matchesUnread = !filterUnread || (item.newUnits > 0 || prog == null || prog.percent < 95)
            val matchesStarted = !filterStarted || (prog != null && prog.percent in 1..94)
            val matchesCompleted = !filterCompleted || (prog?.percent ?: 0) >= 95
            val matchesQuery = q.isEmpty() ||
                item.title.contains(q, ignoreCase = true) ||
                item.subtitle.orEmpty().contains(q, ignoreCase = true) ||
                friendlySourceName(item.source).contains(q, ignoreCase = true)
            matchesTab &&
                matchesDl && matchesUnread && matchesStarted && matchesCompleted && matchesQuery
        }
        val sorted = when (layout.sort) {
            LibrarySortBy.MANUAL -> {
                val rank = layout.order.withIndex().associate { it.value to it.index }
                return base.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
            }
            LibrarySortBy.RECENT -> base.sortedByDescending { maxOf(it.lastUpdateAt, it.updatedAt) }
            LibrarySortBy.LAST_OPENED -> base.sortedByDescending {
                maxOf(it.lastOpenedAt, progressByMedia[it.id]?.updatedAt ?: 0L)
            }
            LibrarySortBy.ADDED -> base.sortedByDescending { it.addedAt }
            LibrarySortBy.TITLE -> base.sortedBy { it.title.lowercase() }
            LibrarySortBy.NEW_UNITS -> base.sortedByDescending { it.newUnits }
            LibrarySortBy.PROGRESS -> base.sortedByDescending { progressByMedia[it.id]?.percent ?: -1 }
            LibrarySortBy.RATING -> base.sortedByDescending { it.rating?.toDoubleOrNull() ?: -1.0 }
            LibrarySortBy.YEAR -> base.sortedByDescending { it.year?.toIntOrNull() ?: -1 }
        }
        return if (layout.ascending) {
            if (layout.sort == LibrarySortBy.TITLE) sorted else sorted.reversed()
        } else {
            if (layout.sort == LibrarySortBy.TITLE) sorted.reversed() else sorted
        }
    }

    // A page moves between the pager and the active selection as a swipe settles.
    // Reuse its completed result in either position, bounded to three tabs.
    val recentResults = remember(tabs, library, mediaFilter, filterDownloaded, filterUnread,
        filterStarted, filterCompleted, query, progressByMedia, completedDownloadsByMedia,
        settings.favoriteLayouts) { linkedMapOf<String, List<LibraryEntity>>() }

    @Composable
    fun resultsFor(page: FavoriteTab, pageLayout: FavoriteLayout): List<LibraryEntity>? {
        val request = remember(page, pageLayout, library, mediaFilter,
            filterDownloaded, filterUnread, filterStarted, filterCompleted, query,
            progressByMedia, completedDownloadsByMedia) {
            { filterForTab(page, pageLayout) }
        }
        if (library.size < 200 || reorderMode) return remember(request) { request() }
        // Keep results while typing, but never carry them across tabs.
        return androidx.compose.runtime.key(page.key) {
            val result by androidx.compose.runtime.produceState<List<LibraryEntity>?>(recentResults[page.key], request) {
                recentResults[page.key]?.let {
                    value = it
                    return@produceState
                }
                if (query.isNotBlank()) kotlinx.coroutines.delay(100)
                val computed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { request() }
                if (recentResults.size >= 3) recentResults.remove(recentResults.keys.first())
                recentResults[page.key] = computed
                value = computed
            }
            result
        }
    }

    val activeResults = resultsFor(tabs[currentIndex], layout)
    val filtered = activeResults.orEmpty()

    PlatformBackHandler(inSelectionMode || reorderMode || showSearch) {
        when {
            inSelectionMode -> selectedIds = emptySet()
            reorderMode -> tabState.reorderMode = false
            else -> { showSearch = false; tabState.query = "" }
        }
    }

    fun toggleSelect(id: String) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    fun handleItemTap(item: LibraryEntity) {
        if (inSelectionMode) {
            toggleSelect(item.id)
        } else {
            onOpenDetails(item.type, item.id)
        }
    }

    val paged = layout.mode == LibraryViewMode.GRID || layout.mode == LibraryViewMode.COMPACT
    val columns = layout.columns.coerceIn(1, 4)
    val rows = layout.rows.coerceIn(1, 4)
    val ordered = filtered
    androidx.compose.runtime.LaunchedEffect(paged, inSelectionMode) {
        if (!paged || inSelectionMode) tabState.reorderMode = false
    }

    val libPullState = rememberPullToRefreshState()
    androidx.compose.runtime.LaunchedEffect(checkingUpdates) {
        if (!checkingUpdates) runCatching { libPullState.animateToHidden() }
    }

    Box(modifier = Modifier.fillMaxSize().tsumugiAmbientBackdrop()) {
        PullToRefreshBox(
            isRefreshing = checkingUpdates,
            state = libPullState,
            onRefresh = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                LibraryUpdateManager.runNow(context)
            },
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 6.dp)
            ) {
                // Pinned Header (Normal vs Multi-Select — max 3 actions, matches Início & Explorar)
                Box(modifier = Modifier.padding(horizontal = TsumugiSpacing.screen)) {
                    if (inSelectionMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TsumugiRadius.lg))
                                .background(palette.surface)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = s.cancel,
                                    tint = palette.label,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clickable { selectedIds = emptySet() }
                                )
                                Text(
                                    text = "${s.selectCount} · ${selectedIds.size}",
                                    style = TsumugiType.headline,
                                    color = palette.label
                                )
                            }
                            TsumugiFilterPill(
                                label = s.catAll,
                                selected = selectedIds.size == filtered.size && filtered.isNotEmpty(),
                                icon = Icons.Outlined.SelectAll,
                                onSurface = true,
                                softActive = true,
                                onClick = {
                                    selectedIds = if (selectedIds.size == filtered.size) emptySet()
                                    else filtered.map { it.id }.toSet()
                                }
                            )
                        }
                    } else {
                        OrganicScreenHeader(title = s.navArchive) {
                            OrganicIconButton(icon = if (showSearch) Icons.Outlined.Close else Icons.Outlined.Search,
                                contentDescription = if (showSearch) s.close else s.search, onClick = {
                                    showSearch = !showSearch
                                    if (!showSearch) tabState.query = ""
                                })
                            OrganicIconButton(icon = Icons.Outlined.FilterList, contentDescription = s.sortAndDisplay,
                                highlighted = activeFilterCount > 0, onClick = { showOrganize = true })
                            Box {
                                OrganicIconButton(icon = Icons.Outlined.MoreVert, contentDescription = s.settingsTitle,
                                    onClick = { overflow = true })
                                androidx.compose.material3.DropdownMenu(
                                    expanded = overflow, onDismissRequest = { overflow = false },
                                    containerColor = palette.surface
                                ) {
                                    val actions = buildList<Pair<String, () -> Unit>> {
                                        add(s.manageCategories to { showManageCategories = true })
                                        add(s.addLibrary to { showAddDialog = true })
                                        if (paged) add((if (reorderMode) s.close else s.reorderLabel()) to {
                                            tabState.reorderMode = !reorderMode
                                        })
                                        add(s.checkNow to { LibraryUpdateManager.runNow(context); Unit })
                                        add(s.settingsTitle to onOpenSettings)
                                    }
                                    actions.forEach { (label, action) ->
                                        androidx.compose.material3.DropdownMenuItem(
                                            text = { Text(label, color = palette.label) },
                                            onClick = { overflow = false; action() }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (showSearch && !inSelectionMode) {
                    SearchBarField(value = query, onValueChange = { tabState.query = it },
                        placeholder = s.searchPlaceholder,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = TsumugiSpacing.screen, vertical = 6.dp))
                }
                if (!inSelectionMode && !reorderMode && showFavoriteTabs(tabs, settings)) {
                    if (tabs.size == 1) {
                        val tab = tabs.single()
                        ShelfSection(tab.title, tab.ids.size.takeIf { settings.favoriteCounts },
                            Modifier.padding(horizontal = TsumugiSpacing.screen, vertical = 6.dp))
                    } else {
                        FavoriteTabs(tabs, pager.currentPage.coerceIn(keys.indices), settings.favoriteCounts) { destination ->
                            scope.launch { pager.animateScrollToPage(destination) }
                        }
                        HorizontalDivider(color = palette.separator, thickness = 0.5.dp)
                    }
                }
                Spacer(Modifier.height(4.dp))

                AnimatedVisibility(
                    visible = reorderMode && paged,
                    enter = TsumugiMotion.PanelEnter,
                    exit = TsumugiMotion.PanelExit
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = TsumugiSpacing.screen, end = TsumugiSpacing.screen, top = 8.dp)
                            .clip(RoundedCornerShape(TsumugiRadius.md))
                            .background(palette.accentSoft)
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.DragIndicator, null, tint = palette.accent, modifier = Modifier.size(17.dp))
                            Text(s.reorderLabel(), style = TsumugiType.subheadMedium, color = palette.accent)
                        }
                        Text(
                            text = s.close,
                            style = TsumugiType.subheadMedium,
                            color = palette.accent,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { tabState.reorderMode = false }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (!importFeedback.isNullOrBlank()) {
                    Text(
                        text = importFeedback!!,
                        style = TsumugiType.caption,
                        color = palette.destructive,
                        modifier = Modifier.padding(horizontal = TsumugiSpacing.screen, vertical = 6.dp)
                    )
                }

                Spacer(Modifier.height(10.dp))

                androidx.compose.runtime.key(keys) {
                    androidx.compose.foundation.pager.HorizontalPager(
                        state = pager, modifier = Modifier.weight(1f).fillMaxWidth(),
                        userScrollEnabled = !inSelectionMode && !reorderMode,
                        key = { keys[it] }
                    ) { index ->
                        val page = tabs[index]
                        val activeTabKey = page.key
                        val pageLayout = settings.layoutFor(activeTabKey)
                        val columns = pageLayout.columns.coerceIn(1, 4)
                        val rows = pageLayout.rows.coerceIn(1, 4)
                        val results = if (index == currentIndex) activeResults else resultsFor(page, pageLayout)
                        val tabFiltered = results.orEmpty()
                        val tabSections = listOf("" to tabFiltered)
                        val tabOrdered = tabFiltered

                        if (results == null || libraryOrNull == null) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        } else if (tabFiltered.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = TsumugiSpacing.screen, vertical = 12.dp)
                            ) {
                                ShelfEmptyState(
                                    icon = Icons.AutoMirrored.Outlined.LibraryBooks,
                                    title = if (library.isEmpty()) s.libraryEmptyTitle else s.noResults,
                                    message = if (library.isEmpty()) s.libraryEmptyMsg else page.title,
                                    actionLabel = if (library.isEmpty()) s.explore else s.clear,
                                    onAction = {
                                        if (library.isEmpty()) {
                                            onOpenExplorer()
                                        } else {
                                            tabState.clearAllFilters()
                                        }
                                    }
                                )
                            }
                        } else if (paged && reorderMode) {
                            // Explicit 2D Paged Reorder Mode (drag handles only visible here!)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(start = TsumugiSpacing.screen, end = TsumugiSpacing.screen, bottom = 92.dp)
                            ) {
                                LibraryPages(
                                    modifier = Modifier.fillMaxSize(),
                                    entries = tabOrdered,
                                    columns = columns,
                                    rows = rows,
                                    canMove = true,
                                    initialPage = tabState.pagerPageFor(activeTabKey),
                                    onPageChanged = { page -> tabState.setPagerPage(activeTabKey, page) },
                                    didSignatureChange = { sig -> tabState.didPagerSignatureChange(activeTabKey, sig) },
                                    onOrder = { ids ->
                                        updateLayout { cur ->
                                            cur.copy(
                                                sort = LibrarySortBy.MANUAL,
                                                order = mergeOrder(cur.order, ids, library.map { it.id })
                                            )
                                        }
                                    }
                                ) { item, wide ->
                                    LibraryCoverCard(
                                        item = item,
                                        modifier = Modifier.fillMaxSize(),
                                        wide = wide,
                                        compact = true,
                                        dense = columns >= 3 || rows >= 3,
                                        status = null,
                                        progressPct = progressByMedia[item.id]?.percent?.takeIf { settings.favoriteProgress },
                                        downloadsCount = if (settings.libraryShowDownloadBadge) completedDownloadsByMedia[item.id] ?: 0 else 0,
                                        chapterBadge = badgeFor(item),
                                        selected = item.id in selectedIds,
                                        onClick = { handleItemTap(item) },
                                        onLongClick = { toggleSelect(item.id) }
                                    )
                                }
                            }
                        } else {
                            // Clean Continuous Vertical Scrolling (GRID, COMPACT, LIST, STACK)
                            val tabListState = rememberRestorableLazyListState(tabState.listAnchorFor(activeTabKey), key = activeTabKey)
                            LazyColumn(
                                state = tabListState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = TsumugiSpacing.screen,
                                    end = TsumugiSpacing.screen,
                                    top = 4.dp,
                                    bottom = if (inSelectionMode) 156.dp else 96.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                tabSections.forEach { (sectionTitle, sectionItems) ->
                                    when (pageLayout.mode) {
                                        LibraryViewMode.GRID, LibraryViewMode.COMPACT -> {
                                            val isCompact = pageLayout.mode == LibraryViewMode.COMPACT
                                            if (sectionTitle.isNotBlank()) {
                                                item(key = "hdr-$sectionTitle") {
                                                    SectionHeader(title = sectionTitle, count = sectionItems.size)
                                                }
                                            }
                                            items(
                                                count = (sectionItems.size + columns - 1) / columns,
                                                key = { idx -> "grid-$sectionTitle-${sectionItems[idx * columns].id}" },
                                                contentType = { "poster-row" }
                                            ) { rowIdx ->
                                                val start = rowIdx * columns
                                                val rowItems = sectionItems.subList(start, minOf(start + columns, sectionItems.size))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(if (columns >= 3) 12.dp else 14.dp)
                                                ) {
                                                    rowItems.forEach { item ->
                                                        LibraryGridPosterCard(
                                                            item = item,
                                                            modifier = Modifier.weight(1f),
                                                            compact = isCompact,
                                                            
                                                            progressPct = progressByMedia[item.id]?.percent?.takeIf { settings.favoriteProgress },
                                                            downloadsCount = if (settings.libraryShowDownloadBadge) completedDownloadsByMedia[item.id] ?: 0 else 0,
                                                            chapterBadge = badgeFor(item),
                                                            selected = item.id in selectedIds,
                                                            onClick = { handleItemTap(item) },
                                                            onLongClick = { toggleSelect(item.id) }
                                                        )
                                                    }
                                                    repeat(columns - rowItems.size) {
                                                        Spacer(Modifier.weight(1f))
                                                    }
                                                }
                                            }
                                        }

                                        LibraryViewMode.STACK -> {
                                            item(key = "sec-stack-$sectionTitle") {
                                                val stackKey = "$activeTabKey|$sectionTitle"
                                                CollapsibleCardStack(
                                                    title = sectionTitle.takeIf { it.isNotBlank() },
                                                    expandedState = tabState.stackExpanded[stackKey] ?: true,
                                                    onExpandedChange = { tabState.stackExpanded[stackKey] = it },
                                                    items = sectionItems.map { item ->
                                                        val prog = progressByMedia[item.id]
                                                        StackCardData(
                                                            id = item.id,
                                                            title = item.title,
                                                            metaLabel = listOfNotNull(
                                                                itemCategoryTag(item, LocalTsumugiStrings.current),
                                                                item.year,
                                                                badgeFor(item),
                                                                if (settings.libraryShowDownloadBadge) completedDownloadsByMedia[item.id]?.takeIf { it > 0 }?.let { "↓ $it" } else null
                                                            ).joinToString(" · "),
                                                            coverUrl = CoverFiles.display(item.id, item.coverUrl),
                                                            mediaType = item.type,
                                                            progressPercent = prog?.percent?.takeIf { settings.favoriteProgress },
                                                            onClick = { handleItemTap(item) }
                                                        )
                                                    }
                                                )
                                            }
                                        }

                                        LibraryViewMode.LIST -> {
                                            if (sectionTitle.isNotBlank()) {
                                                item(key = "sec-list-hdr-$sectionTitle") {
                                                    SectionHeader(title = sectionTitle, count = sectionItems.size)
                                                }
                                            }
                                            items(
                                                items = sectionItems,
                                                key = { item -> "sec-list-$sectionTitle-${item.id}" }
                                            ) { item ->
                                                LibraryListRow(
                                                    item = item,
                                                    progressPct = progressByMedia[item.id]?.percent?.takeIf { settings.favoriteProgress },
                                                    downloadsCount = if (settings.libraryShowDownloadBadge) {
                                                        completedDownloadsByMedia[item.id] ?: 0
                                                    } else 0,
                                                    chapterBadge = badgeFor(item),
                                                    selected = item.id in selectedIds,
                                                    onClick = { handleItemTap(item) },
                                                    onLongClick = { toggleSelect(item.id) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Multi-Select Floating Action Bar (animated cleanly above floating bottom capsule)
        AnimatedVisibility(
            visible = inSelectionMode,
            enter = TsumugiMotion.DockEnter,
            exit = TsumugiMotion.DockExit,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 84.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(TsumugiRadius.lg))
                    .background(palette.surfaceElevated)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BatchActionButton(
                    icon = Icons.AutoMirrored.Outlined.Label,
                    label = s.categories,
                    onClick = { if (categories.isEmpty()) showManageCategories = true else showAssignCategories = true }
                )
                BatchActionButton(
                    icon = Icons.Outlined.DeleteOutline,
                    label = s.remove,
                    destructive = true,
                    onClick = {
                        val ids = selectedIds.toList()
                        scope.launch {
                            container.removeFavorites(ids)
                            selectedIds = emptySet()
                        }
                    }
                )
            }
        }
    }

    // Forma 3 — Redesigned "Organizar biblioteca" 3-Tab Borderless Bottom Sheet
    if (showOrganize) {
        val sheetMaxHeight = with(androidx.compose.ui.platform.LocalDensity.current) {
            (androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp() * 0.74f)
                .coerceIn(420.dp, 640.dp)
        }
        ModalBottomSheet(
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
            onDismissRequest = { showOrganize = false },
            containerColor = palette.surface,
            contentColor = palette.label,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = sheetMaxHeight)
                    .navigationBarsPadding()
                    .padding(horizontal = TsumugiSpacing.sheet)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                TsumugiSheetHeader(
                    title = s.sortAndDisplay,
                    actionLabel = if (activeFilterCount > 0) s.clear else null,
                    onAction = { tabState.clearSheetFilters(); tabState.tab = MediaTabs.ALL }
                )

                SlidingSegmentedControl(
                    options = listOf(
                        OrganizeTab.FILTER to s.filter,
                        OrganizeTab.SORT to s.sort,
                        OrganizeTab.DISPLAY to s.readerDisplay
                    ),
                    selected = organizeTab,
                    onSelect = { next ->
                        if (next != organizeTab) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            tabState.organizeTabOrdinal = next.ordinal
                        }
                    },
                    onSurface = true
                )

                AnimatedContent(
                    targetState = organizeTab,
                    transitionSpec = {
                        TsumugiMotion.tabSwapSpec(forward = targetState.ordinal >= initialState.ordinal)
                    },
                    label = "organizeTabSwap",
                    modifier = Modifier.weight(1f, fill = false)
                ) { activeOrgTab ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (activeOrgTab) {
                            OrganizeTab.FILTER -> {
                                Text(s.mediaTabsLabel, style = TsumugiType.caption, color = palette.labelSecondary)
                                LibraryPillChoices(mediaTabOptions, mediaFilter) { tabState.tab = it }
                                val quick = listOf(
                                    Triple(s.filterDownloaded, filterDownloaded, Icons.Outlined.DownloadDone),
                                    Triple(s.filterUnread, filterUnread, Icons.Outlined.VisibilityOff),
                                    Triple(s.filterStarted, filterStarted, Icons.Outlined.PlayCircle),
                                    Triple(s.filterCompleted, filterCompleted, Icons.Outlined.CheckCircle)
                                )
                                Text(s.filter.uppercase(), style = TsumugiType.overline, color = palette.labelSecondary)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    quick.chunked(2).forEachIndexed { row, pair ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            pair.forEachIndexed { col, (name, active, icon) ->
                                                LibraryQuickTile(
                                                    title = name,
                                                    selected = active,
                                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                                    icon = icon,
                                                    role = androidx.compose.ui.semantics.Role.Checkbox
                                                ) {
                                                    when (row * 2 + col) {
                                                        0 -> tabState.filterDownloaded = !tabState.filterDownloaded
                                                        1 -> tabState.filterUnread = !tabState.filterUnread
                                                        2 -> tabState.filterStarted = !tabState.filterStarted
                                                        3 -> tabState.filterCompleted = !tabState.filterCompleted
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(TsumugiRadius.md))
                                        .background(palette.bg)
                                        .clickable {
                                            showOrganize = false
                                            showManageCategories = true
                                        }
                                        .padding(horizontal = 14.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.Label, null, tint = palette.accent, modifier = Modifier.size(20.dp))
                                    Text(s.manageCategories, Modifier.weight(1f), style = TsumugiType.bodyMedium, color = palette.label)
                                    Text(
                                        text = if (categories.isEmpty()) s.create else categories.size.toString(),
                                        style = TsumugiType.caption,
                                        color = palette.labelSecondary
                                    )
                                    Icon(Icons.Outlined.ChevronRight, null, tint = palette.labelTertiary, modifier = Modifier.size(18.dp))
                                }
                            }

                            OrganizeTab.SORT -> {
                                if (layout.sort != LibrarySortBy.MANUAL) {
                                    SlidingSegmentedControl(
                                        options = listOf(true to s.ascending, false to s.descending),
                                        selected = layout.ascending,
                                        onSelect = { ascending ->
                                            updateLayout { it.copy(ascending = ascending) }
                                        },
                                        onSurface = true
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(TsumugiRadius.md))
                                        .background(palette.bg)
                                ) {
                                    LibrarySortBy.entries.forEachIndexed { idx, option ->
                                        val active = layout.sort == option
                                        val rowBg by animateColorAsState(
                                            targetValue = if (active) palette.accentSoft else Color.Transparent,
                                            animationSpec = TsumugiMotion.ColorTween,
                                            label = "sortRowBg"
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(rowBg)
                                                .clickable {
                                                    updateLayout { cur ->
                                                        when {
                                                            option == LibrarySortBy.MANUAL -> cur.copy(
                                                                sort = option,
                                                                order = cur.order.ifEmpty { ordered.map { it.id } }
                                                            )
                                                            option == cur.sort -> cur
                                                            else -> cur.copy(
                                                                sort = option,
                                                                ascending = option == LibrarySortBy.TITLE
                                                            )
                                                        }
                                                    }
                                                }
                                                .padding(horizontal = 16.dp, vertical = 13.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = s.label(option),
                                                modifier = Modifier.weight(1f),
                                                style = TsumugiType.bodyMedium,
                                                color = if (active) palette.accent else palette.label
                                            )
                                            if (active) {
                                                Icon(Icons.Outlined.Check, null, tint = palette.accent, modifier = Modifier.size(19.dp))
                                            }
                                        }
                                        if (idx < LibrarySortBy.entries.lastIndex) {
                                            GroupedDivider()
                                        }
                                    }
                                }
                                if (paged && ordered.size > 1 && !inSelectionMode) {
                                    LibraryQuickTile(
                                        title = if (reorderMode) s.close else s.reorderLabel(),
                                        selected = reorderMode,
                                        modifier = Modifier.fillMaxWidth(),
                                        icon = Icons.Outlined.DragIndicator,
                                        onClick = {
                                            tabState.reorderMode = !tabState.reorderMode
                                            showOrganize = false
                                        }
                                    )
                                }
                            }

                            OrganizeTab.DISPLAY -> {
                                Text(s.viewMode.uppercase(), style = TsumugiType.overline, color = palette.labelSecondary)
                                LayoutChoices(layout.mode) { mode ->
                                    updateLayout { it.copy(mode = mode, columns = columns) }
                                }
                                if (paged) {
                                    GridControls(
                                        columns = columns,
                                        rows = rows,
                                        reorderMode = reorderMode,
                                        setColumns = { c -> updateLayout { it.copy(columns = c) } },
                                        setRows = { r -> updateLayout { it.copy(rows = r) } }
                                    )
                                }
                                Text(s.categories.uppercase(), style = TsumugiType.overline, color = palette.labelSecondary)
                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(TsumugiRadius.md)).background(palette.bg)) {
                                    TsumugiSwitchRow(s.categoryTabs, settings.libraryShowCategoryTabs) { v ->
                                        container.settingsStore.update { it.copy(libraryShowCategoryTabs = v) }
                                    }
                                    if (settings.libraryShowCategoryTabs) {
                                        GroupedDivider()
                                        TsumugiSwitchRow(s.showDefaultTab, settings.libraryShowDefaultTab) { show ->
                                            container.settingsStore.update { it.copy(libraryShowDefaultTab = show) }
                                        }
                                    }
                                    GroupedDivider()
                                    TsumugiSwitchRow(s.hideEmptyTabs, settings.hideEmptyFavorites) { v ->
                                        container.settingsStore.update { it.copy(hideEmptyFavorites = v) }
                                    }
                                    GroupedDivider()
                                    TsumugiSwitchRow(s.tabCounts, settings.favoriteCounts) { v ->
                                        container.settingsStore.update { it.copy(favoriteCounts = v) }
                                    }
                                }
                                if (categories.isNotEmpty()) {
                                    Text(s.defaultCategory, style = TsumugiType.subheadMedium, color = palette.label)
                                    LibraryPillChoices(
                                        options = listOf<Pair<Long?, String>>(null to s.noneLabel) + categories.map { it.id to it.name },
                                        selected = settings.favoriteDefault
                                    ) { id -> container.settingsStore.update { it.copy(favoriteDefault = id) } }
                                }
                                Text(s.mediaTabsLabel.uppercase(), style = TsumugiType.overline, color = palette.labelSecondary)
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    mediaTabOptions.forEach { (key, name) ->
                                        TsumugiFilterPill(
                                            label = name,
                                            selected = key in settings.favoriteExtraTabs,
                                            onSurface = true,
                                            onClick = {
                                                container.settingsStore.update { old ->
                                                    val tabs = old.favoriteExtraTabs
                                                    old.copy(favoriteExtraTabs = if (key in tabs) tabs - key else tabs + key)
                                                }
                                            }
                                        )
                                    }
                                }
                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(TsumugiRadius.md)).background(palette.bg)) {
                                    TsumugiSwitchRow(s.sortProgress, settings.favoriteProgress) { v ->
                                        container.settingsStore.update { it.copy(favoriteProgress = v) }
                                    }
                                    GroupedDivider()
                                    TsumugiSwitchRow(s.updateBadge, settings.libraryShowNewBadge) { show ->
                                        container.settingsStore.update { it.copy(libraryShowNewBadge = show) }
                                    }
                                    GroupedDivider()
                                    TsumugiSwitchRow(s.downloadBadge, settings.libraryShowDownloadBadge) { show ->
                                        container.settingsStore.update { it.copy(libraryShowDownloadBadge = show) }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "${filtered.size} ${s.titlesCount}",
                        modifier = Modifier.weight(1f),
                        style = TsumugiType.subhead,
                        color = palette.labelSecondary
                    )
                    TsumugiPrimaryButton(
                        label = s.apply,
                        onClick = { showOrganize = false }
                    )
                }
            }
        }
    }

    // Manage Categories Sheet (create, rename, reorder, delete)
    if (showManageCategories) {
        var newCatName by remember { mutableStateOf("") }
        var editingCat by remember { mutableStateOf<CategoryEntity?>(null) }
        var editingName by remember { mutableStateOf("") }

        ModalBottomSheet(
            onDismissRequest = { showManageCategories = false },
            containerColor = palette.surface,
            contentColor = palette.label
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = TsumugiSpacing.sheet, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(s.manageCategories, style = TsumugiType.headline, color = palette.label)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TsumugiTextField(
                        value = newCatName,
                        onValueChange = { newCatName = it },
                        placeholder = s.favorites,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .height(46.dp)
                            .clip(RoundedCornerShape(TsumugiRadius.md))
                            .background(if (newCatName.isNotBlank()) palette.accent else palette.fill)
                            .clickable(enabled = newCatName.isNotBlank()) {
                                val name = newCatName.trim()
                                newCatName = ""
                                scope.launch {
                                    container.database.categoryDao().upsert(
                                        CategoryEntity(name = name, sortOrder = categories.size)
                                    )
                                }
                            }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            s.create,
                            style = TsumugiType.subheadMedium,
                            color = if (newCatName.isNotBlank()) palette.accentText else palette.labelTertiary
                        )
                    }
                }

                if (categories.isEmpty()) {
                    Text(
                        s.createCategoryFirst,
                        style = TsumugiType.caption,
                        color = palette.labelSecondary
                    )
                } else {
                    categories.forEachIndexed { idx, cat ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TsumugiRadius.md))
                                .background(palette.surfaceElevated)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (editingCat?.id == cat.id) {
                                TsumugiTextField(
                                    value = editingName,
                                    onValueChange = { editingName = it },
                                    placeholder = s.newName,
                                    modifier = Modifier.weight(1f),
                                    minHeight = 38.dp
                                )
                                Icon(
                                    Icons.Outlined.Check,
                                    contentDescription = s.saveAction,
                                    tint = palette.accent,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clickable {
                                            val clean = editingName.trim()
                                            if (clean.isNotEmpty()) {
                                                scope.launch {
                                                    container.database.categoryDao().upsert(cat.copy(name = clean))
                                                }
                                            }
                                            editingCat = null
                                        }
                                )
                            } else {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cat.name, style = TsumugiType.bodyMedium, color = palette.label)
                                    val cnt = linksByCategory[cat.id]?.size ?: 0
                                    Text("$cnt ${s.titlesCount}", style = TsumugiType.caption, color = palette.labelSecondary)
                                }
                                if (idx > 0) {
                                    Icon(
                                        Icons.Outlined.KeyboardArrowUp,
                                        contentDescription = s.moveUp,
                                        tint = palette.labelSecondary,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clickable {
                                                val prev = categories[idx - 1]
                                                scope.launch {
                                                    container.database.categoryDao().upsert(cat.copy(sortOrder = idx - 1))
                                                    container.database.categoryDao().upsert(prev.copy(sortOrder = idx))
                                                }
                                            }
                                    )
                                }
                                if (idx < categories.lastIndex) {
                                    Icon(
                                        Icons.Outlined.KeyboardArrowDown,
                                        contentDescription = s.moveDown,
                                        tint = palette.labelSecondary,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clickable {
                                                val next = categories[idx + 1]
                                                scope.launch {
                                                    container.database.categoryDao().upsert(cat.copy(sortOrder = idx + 1))
                                                    container.database.categoryDao().upsert(next.copy(sortOrder = idx))
                                                }
                                            }
                                    )
                                }
                                Icon(
                                    Icons.Outlined.Edit,
                                    contentDescription = s.rename,
                                    tint = palette.labelSecondary,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable {
                                            editingCat = cat
                                            editingName = cat.name
                                        }
                                )
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = s.deleteLabel,
                                    tint = palette.destructive,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable {
                                            container.settingsStore.update { old -> old.copy(
                                                favoriteDefault = old.favoriteDefault?.takeUnless { it == cat.id },
                                                favoriteLayouts = old.favoriteLayouts - ("cat:" + cat.id)
                                            ) }
                                            scope.launch { container.database.categoryDao().delete(cat.id) }
                                        }
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    // Assign Categories Sheet (for multi-selected items)
    if (showAssignCategories) {
        val commonCats = remember(selectedIds, categoryLinks, categories) {
            val common = categories.filter { cat ->
                val members = linksByCategory[cat.id].orEmpty()
                selectedIds.isNotEmpty() && selectedIds.all { it in members }
            }.map { it.id }.toSet()
            common
        }
        var chosenCats by remember(commonCats) { mutableStateOf(commonCats) }
        var touched by remember(selectedIds) { mutableStateOf(emptySet<Long>()) }

        ModalBottomSheet(
            onDismissRequest = { showAssignCategories = false },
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
                Text("${s.categories} (${selectedIds.size})", style = TsumugiType.headline, color = palette.label)
                if (categories.isEmpty()) {
                    Text(s.createCategoryFirst, style = TsumugiType.subhead, color = palette.labelSecondary)
                } else {
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.forEach { cat ->
                        val active = cat.id in chosenCats
                        val partial = !active && cat.id !in touched && selectedIds.any { it in linksByCategory[cat.id].orEmpty() }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TsumugiRadius.md))
                                .background(if (active) palette.accentSoft else palette.surfaceElevated)
                                .clickable {
                                    touched = touched + cat.id
                                    chosenCats = if (active) chosenCats - cat.id else chosenCats + cat.id
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(cat.name, style = TsumugiType.bodyMedium, color = palette.label)
                            if (partial) Text("−", color = palette.accent)
                            else if (active) {
                                Icon(Icons.Outlined.Check, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(palette.accent)
                            .clickable {
                                val ids = selectedIds.toList()
                                val changes = touched.associateWith { it in chosenCats }
                                scope.launch {
                                    if (changes.isNotEmpty()) platformDatabaseTransaction(container.database) {
                                        val dao = container.database.categoryDao()
                                        ids.forEach { id ->
                                            val next = dao.categoriesOf(id).toMutableSet()
                                            changes.forEach { (cat, add) -> if (add) next.add(cat) else next.remove(cat) }
                                            dao.setCategories(listOf(id), next.toList())
                                        }
                                    }
                                    showAssignCategories = false
                                    selectedIds = emptySet()
                                }
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(s.apply, style = TsumugiType.subheadMedium, color = palette.accentText)
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    // Add / Import ModalBottomSheet
    if (showAddDialog) {
        var newTitle by remember { mutableStateOf("") }
        var newChoice by remember { mutableStateOf(AddMediaChoice.MANGA) }

        ModalBottomSheet(
            onDismissRequest = { showAddDialog = false },
            containerColor = palette.surface,
            contentColor = palette.label
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = TsumugiSpacing.sheet, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(s.addLibrary, style = TsumugiType.headline, color = palette.label)
                SlidingSegmentedControl(
                    options = listOf(AddMediaChoice.MOVIE to s.singularMovie, AddMediaChoice.SERIES to s.singularSeries, AddMediaChoice.ANIME to s.singularAnime, AddMediaChoice.MANGA to s.singularManga),
                    selected = newChoice,
                    onSelect = { newChoice = it },
                    compact = true
                )

                if (newChoice == AddMediaChoice.MANGA) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(TsumugiRadius.md))
                            .background(palette.surfaceElevated)
                            .clickable { pickCbzFile() }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Outlined.FolderOpen, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(s.importCbz, style = TsumugiType.subheadMedium, color = palette.label)
                    }
                }

                TsumugiTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    label = s.addManualTitle,
                    placeholder = s.titleLabel,
                    onSurface = true
                )

                TsumugiPrimaryButton(
                    label = s.addLibrary,
                    enabled = newTitle.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        scope.launch {
                            container.saveFavorite(
                                LibraryEntity(
                                    id = "${newChoice.name.lowercase()}-${System.currentTimeMillis()}",
                                    type = newChoice.type,
                                    subtype = newChoice.subtype,
                                    source = "manual",
                                    title = newTitle.trim()
                                )
                            )
                            showAddDialog = false
                        }
                    }
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryGridPosterCard(
    item: LibraryEntity,
    modifier: Modifier,
    compact: Boolean,
    progressPct: Int?,
    downloadsCount: Int,
    chapterBadge: String?,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val shape = RoundedCornerShape(10.dp)
    val interaction = remember { MutableInteractionSource() }
    val artwork = CoverFiles.display(item.id, item.coverUrl)

    Column(
        modifier = modifier
            .tsumugiPressScale(interaction)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(palette.surface)
                .then(if (selected) Modifier.border(2.dp, palette.accent, shape) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            if (!artwork.isNullOrBlank()) {
                AsyncImage(
                    model = artwork,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = mediaTypeIcon(item.type),
                        contentDescription = null,
                        tint = palette.labelTertiary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(itemCategoryTag(item, s).uppercase(), style = TsumugiType.overline, color = palette.labelTertiary)
                }
            }

            if (compact) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                0.35f to Color.Transparent,
                                1.0f to palette.scrimStrong
                            )
                        )
                )
                Text(
                    text = item.title,
                    style = TsumugiType.caption,
                    color = palette.onMedia,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 8.dp, end = 8.dp, bottom = if ((progressPct ?: 0) > 0) 9.dp else 7.dp)
                )
            }

            // Badge top-left: new units pill
            if (chapterBadge != null && !selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(chapterBadge, style = TsumugiType.micro, color = palette.accentText)
                }
            }

            // Badge top-right: subtle offline check pill
            if (downloadsCount > 0 && !selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(palette.badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Check, null, tint = palette.onMedia, modifier = Modifier.size(13.dp))
                }
            }

            // Thin bottom progress bar
            if (progressPct != null && progressPct > 0) {
                TsumugiProgressBar(
                    progress = progressPct / 100f,
                    height = 3.dp,
                    trackColor = palette.scrimSoft,
                    modifier = Modifier.align(Alignment.BottomStart)
                )
            }

            // Multi-select overlay
            if (selected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.accent.copy(alpha = 0.22f))
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(7.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(palette.accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Check, null, tint = palette.accentText, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        if (!compact) {
            Spacer(Modifier.height(7.dp))
            Text(
                text = item.title,
                style = TsumugiType.coverTitle,
                color = palette.label,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BatchActionButton(
    icon: ImageVector,
    label: String,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val tint = if (destructive) palette.destructive else palette.label
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(TsumugiRadius.xs))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Text(label, style = TsumugiType.micro, color = tint)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryCoverCard(
    item: LibraryEntity,
    modifier: Modifier,
    wide: Boolean,
    compact: Boolean,
    dense: Boolean,
    status: String?,
    progressPct: Int?,
    downloadsCount: Int,
    chapterBadge: String?,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val shape = RoundedCornerShape(if (dense) 10.dp else TsumugiRadius.md)

    Column(
        modifier = modifier
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxSize()
                .clip(shape)
                .background(palette.surface)
                .then(if (selected) Modifier.border(2.dp, palette.accent, shape) else Modifier)
        ) {
            val banner = item.backdropUrl?.takeIf { wide && it.isNotBlank() }
            val artwork = CoverFiles.display(item.id, banner ?: item.coverUrl)
            if (!artwork.isNullOrBlank()) {
                AsyncImage(
                    model = artwork,
                    contentDescription = item.title,
                    contentScale = if (wide && artwork != banner) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = mediaTypeIcon(item.type),
                        contentDescription = null,
                        tint = palette.labelTertiary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(itemCategoryTag(item, LocalTsumugiStrings.current).uppercase(), style = TsumugiType.micro, color = palette.labelTertiary)
                }
            }

            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to Color.Transparent, .45f to palette.scrimSoft.copy(.18f), 1f to palette.scrimStrong.copy(.92f)
            )))
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .wrapContentHeight(Alignment.Bottom)
                .then(if (compact) Modifier.background(palette.surface) else Modifier)
                .heightIn(max = if (dense) 76.dp else 200.dp)
                .padding(if (dense) 4.dp else if (compact) 6.dp else if (wide) 14.dp else 7.dp)
                .verticalScroll(rememberScrollState())) {
                Text(item.title, style = when {
                    dense -> TsumugiType.caption.copy(fontSize = 11.sp, lineHeight = 13.sp)
                    wide && !compact -> TsumugiType.subheadMedium
                    else -> TsumugiType.caption
                }, color = if (compact) palette.label else palette.onMedia)
                if ((!compact && !dense) || status != null) {
                    Text(listOfNotNull(status ?: itemCategoryTag(item, LocalTsumugiStrings.current), item.year?.takeIf { !dense && it.isNotBlank() }).joinToString(" · "),
                        style = TsumugiType.micro, color = if (compact) palette.labelSecondary else palette.onMediaMuted)
                }
            }

            // Badges top-left: new units
            if (chapterBadge != null && !selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.accent)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(chapterBadge, style = TsumugiType.micro, color = palette.accentText)
                }
            }

            // Badges top-right: downloads count
            if (downloadsCount > 0 && !selected) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = if (chapterBadge != null) 26.dp else 0.dp)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(palette.badgeBg)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(Icons.Outlined.DownloadDone, null, tint = palette.onMedia, modifier = Modifier.size(11.dp))
                    Text(downloadsCount.toString(), style = TsumugiType.micro, color = palette.onMedia)
                }
            }

            // Subtle progress bar at bottom edge
            if (progressPct != null && progressPct > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(palette.scrimSoft)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((progressPct / 100f).coerceIn(0f, 1f))
                            .height(3.dp)
                            .background(palette.accent)
                    )
                }
            }

            // Selection overlay
            if (selected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.accent.copy(alpha = 0.22f))
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(palette.accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Check, null, tint = palette.accentText, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryListRow(
    item: LibraryEntity,
    progressPct: Int?,
    downloadsCount: Int,
    chapterBadge: String?,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val thumbShape = RoundedCornerShape(TsumugiRadius.xs)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(TsumugiRadius.xs))
                .background(if (selected) palette.accentSoft else Color.Transparent)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(vertical = 10.dp, horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp, 60.dp)
                    .clip(thumbShape)
                    .background(palette.surface)
                    .then(if (selected) Modifier.border(1.5.dp, palette.accent, thumbShape) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                if (!CoverFiles.display(item.id, item.coverUrl).isNullOrBlank()) {
                    AsyncImage(
                        model = CoverFiles.display(item.id, item.coverUrl),
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(mediaTypeIcon(item.type), null, tint = palette.labelTertiary, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = TsumugiType.bodyMedium,
                    color = palette.label
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = listOfNotNull(
                        itemCategoryTag(item, LocalTsumugiStrings.current),
                        progressPct?.takeIf { it > 0 }?.let { "$it%" }
                    ).joinToString(" · "),
                    style = TsumugiType.caption,
                    color = palette.labelSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (chapterBadge != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.accent)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(chapterBadge, style = TsumugiType.micro, color = palette.accentText)
                }
                Spacer(Modifier.width(6.dp))
            }
            if (downloadsCount > 0) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.surfaceElevated)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Outlined.DownloadDone, null, tint = palette.labelSecondary, modifier = Modifier.size(12.dp))
                    Text(downloadsCount.toString(), style = TsumugiType.micro, color = palette.labelSecondary)
                }
            }
            if (selected) {
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Outlined.Check, null, tint = palette.accent, modifier = Modifier.size(18.dp))
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
    }
}
