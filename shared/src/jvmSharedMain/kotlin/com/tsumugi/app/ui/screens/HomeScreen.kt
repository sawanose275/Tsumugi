package com.tsumugi.app.ui.screens

import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.BoxWithConstraints
import com.tsumugi.app.data.local.CoverFiles
import com.tsumugi.app.ui.rememberRestorableLazyListState
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.local.LibraryEntity
import com.tsumugi.app.data.model.CatalogShelf
import com.tsumugi.app.data.model.MediaTabs
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.model.ReadingSubtype
import com.tsumugi.app.data.model.VideoSubtype
import com.tsumugi.app.ui.components.TsumugiPrimaryButton
import com.tsumugi.app.ui.components.DiscoverBentoSkeleton
import com.tsumugi.app.ui.components.OrganicIconButton
import com.tsumugi.app.ui.components.OrganicScreenHeader
import com.tsumugi.app.ui.components.PosterTile
import com.tsumugi.app.ui.components.QuietEmptyState
import com.tsumugi.app.ui.components.SectionHeader
import com.tsumugi.app.ui.components.SlidingSegmentedControl
import com.tsumugi.app.ui.components.tsumugiAmbientBackdrop
import com.tsumugi.app.ui.theme.TsumugiMotion
import com.tsumugi.app.ui.theme.TsumugiRadius
import com.tsumugi.app.ui.theme.TsumugiSpacing
import com.tsumugi.app.ui.theme.TsumugiType
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.LocalTsumugiStrings
import com.tsumugi.app.ui.theme.tsumugiPressScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Garimpo (Discover) — Intentional discovery space in Forma 2:
 * Clean native header + concentric borderless spotlight bento card + curated shelves.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    container: TsumugiContainer,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenExplorer: () -> Unit = {},
    onOpenRecents: () -> Unit,
    onOpenDetails: (MediaType, String) -> Unit,
    onOpenCategory: (browseKey: String, title: String) -> Unit = { _, _ -> }
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val tabState = container.tabStateStore.discover
    val settings by container.settingsStore.settings.collectAsState()
    val libraryOrNull by container.libraryState.collectAsState()
    val historyOrNull by container.historyState.collectAsState()
    val extensionsOrNull by container.extensionsState.collectAsState()
    val inputsReady = libraryOrNull != null && historyOrNull != null && extensionsOrNull != null
    val library = libraryOrNull.orEmpty()
    val history = historyOrNull.orEmpty()
    val extensions = extensionsOrNull.orEmpty()

    val homeCategories = remember(s) {
        MediaTabs.ALL_TABS.map { key -> key to s.tabLabel(key) }
    }

    fun categorySingular(key: String): String = when (key) {
        MediaTabs.MOVIE -> s.singularMovie
        MediaTabs.SERIES -> s.singularSeries
        MediaTabs.ANIME -> s.singularAnime
        MediaTabs.MANGA -> s.singularManga
        else -> s.singularMedia
    }

    val category = tabState.category
    LaunchedEffect(homeCategories, category) {
        if (homeCategories.none { it.first == category }) {
            tabState.category = MediaTabs.ALL
        }
    }
    val shelvesByCategory = tabState.shelvesByCategory
    var loadingCategory by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var loadJob by remember { mutableStateOf<Job?>(null) }
    var requestGen by remember { mutableIntStateOf(0) }
    val pullRefreshState = rememberPullToRefreshState()

    // Guarantee PullToRefresh indicator always retracts cleanly when not refreshing or on tab switch
    LaunchedEffect(refreshing, category) {
        if (!refreshing) {
            runCatching { pullRefreshState.animateToHidden() }
        }
    }

    val hiddenGenres = container.catalogRepo.hiddenGenres
    val discoverySignature = remember(settings, extensions, inputsReady, history.isNotEmpty(), hiddenGenres) {
        listOf(
            inputsReady,
            extensions.hashCode(),
            settings.appLanguage.name,
            settings.discoverCinemeta,
            settings.discoverAniList,
            settings.discoverMal,
            settings.discoverRecommended && history.isNotEmpty(),
            settings.discoverStremioCatalogs,
            settings.letterboxdLists.hashCode(),
            hiddenGenres.hashCode()
        ).joinToString("|")
    }

    fun startLoad(targetCat: String, force: Boolean) {
        if (!inputsReady) {
            refreshing = false
            return
        }
        // Cancel any previous in-flight load cleanly so rapid refreshes NEVER wedge PullToRefreshState
        loadJob?.cancel()
        val myGen = ++requestGen

        val cached = if (!force) {
            shelvesByCategory[targetCat]?.takeIf { it.isNotEmpty() }
                ?: container.catalogRepo.getCachedCategoryShelves(targetCat, settings, extensions, library, history)
        } else null

        if (!cached.isNullOrEmpty()) {
            shelvesByCategory[targetCat] = cached
            loadingCategory = null
            refreshing = false
            return
        }

        val hadExisting = !shelvesByCategory[targetCat].isNullOrEmpty()
        refreshing = force
        loadingCategory = if (hadExisting) null else targetCat

        loadJob = scope.launch {
            try {
                var receivedAny = false
                val finalList = kotlinx.coroutines.withTimeoutOrNull(16_000L) {
                    container.catalogRepo.loadCategoryShelvesProgressive(
                        categoryKey = targetCat,
                        settings = settings,
                        extensions = extensions,
                        stremioService = container.stremioService,
                        library = library,
                        history = history,
                        force = force,
                        onUpdate = { partial ->
                            if (requestGen == myGen && partial.isNotEmpty()) {
                                // Only stream progressive partial updates on initial cold load;
                                // during pull-to-refresh, wait for the merged result to prevent flicker/shelf loss!
                                if (!force || !hadExisting) {
                                    shelvesByCategory[targetCat] = partial
                                    receivedAny = true
                                    if (loadingCategory == targetCat) loadingCategory = null
                                }
                            }
                        }
                    )
                }.orEmpty()
                if (requestGen == myGen) {
                    if (finalList.isNotEmpty()) {
                        shelvesByCategory[targetCat] = finalList
                    } else if (!receivedAny && !hadExisting) {
                        shelvesByCategory[targetCat] = emptyList()
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Keep previously loaded shelves intact on transient network or 429 failure
            } finally {
                if (requestGen == myGen) {
                    if (loadingCategory == targetCat) loadingCategory = null
                    refreshing = false
                }
            }
        }
    }

    LaunchedEffect(category, discoverySignature, inputsReady) {
        if (!inputsReady) return@LaunchedEffect
        tabState.syncSignature(discoverySignature)
        refreshing = false
        startLoad(targetCat = category, force = false)
    }

    val libraryIds = remember(library) { library.map { it.id }.toSet() }
    val categoryIndexMap = remember(homeCategories) {
        homeCategories.mapIndexed { idx, pair -> pair.first to idx }.toMap()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .tsumugiAmbientBackdrop()
            .padding(top = 6.dp)
    ) {
        OrganicScreenHeader(
            title = s.navDiscover,
            subtitle = if (history.isNotEmpty() && settings.discoverRecommended) s.discoverSubtitle else s.rowExploreTitle,
            modifier = Modifier.padding(horizontal = TsumugiSpacing.screen)
        ) {
            OrganicIconButton(
                icon = Icons.Outlined.Explore,
                contentDescription = s.rowExploreTitle,
                onClick = onOpenExplorer
            )
            OrganicIconButton(
                icon = Icons.Outlined.Search,
                contentDescription = s.search,
                onClick = onOpenSearch
            )
            OrganicIconButton(
                icon = Icons.Outlined.Settings,
                contentDescription = s.settingsTitle,
                onClick = onOpenSettings
            )
        }

        Spacer(Modifier.height(10.dp))
        SlidingSegmentedControl(
            options = homeCategories,
            selected = category,
            onSelect = { next ->
                if (next != category) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    tabState.category = next
                }
            },
            compact = true,
            modifier = Modifier.padding(horizontal = TsumugiSpacing.screen)
        )
        Spacer(Modifier.height(10.dp))

        PullToRefreshBox(
            isRefreshing = refreshing,
            state = pullRefreshState,
            onRefresh = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                startLoad(targetCat = category, force = true)
            },
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            AnimatedContent(
                targetState = category,
                transitionSpec = {
                    val fromIdx = categoryIndexMap[initialState] ?: 0
                    val toIdx = categoryIndexMap[targetState] ?: 0
                    TsumugiMotion.tabSwapSpec(forward = toIdx >= fromIdx)
                },
                label = "discoverCategoryTransition",
                modifier = Modifier.fillMaxSize()
            ) { tabCat ->
                val tabShelves = shelvesByCategory[tabCat].orEmpty().filterNot { shelf ->
                    (!settings.discoverRecommended || history.isEmpty()) &&
                        (shelf.id.startsWith("personalized-") || shelf.id.endsWith("-recs"))
                }
                val tabLoading = !inputsReady || (loadingCategory == tabCat && tabShelves.isEmpty())
                val featured = remember(tabShelves, libraryIds) {
                    tabShelves.firstNotNullOfOrNull { shelf ->
                        shelf.items.firstOrNull {
                            it.id !in libraryIds && !it.backdropUrl.isNullOrBlank() && it.backdropUrl != it.coverUrl
                        }
                    } ?: tabShelves.firstNotNullOfOrNull { shelf ->
                        shelf.items.firstOrNull { !it.backdropUrl.isNullOrBlank() && it.backdropUrl != it.coverUrl }
                    } ?: tabShelves.firstNotNullOfOrNull { shelf ->
                        shelf.items.firstOrNull { !it.backdropUrl.isNullOrBlank() || !it.coverUrl.isNullOrBlank() }
                    }
                }
                val visibleShelves = remember(tabShelves, featured) {
                    val fid = featured?.id ?: return@remember tabShelves
                    tabShelves.mapNotNull { shelf ->
                        val filtered = shelf.items.filterNot { it.id == fid }
                        if (filtered.isEmpty()) null else shelf.copy(items = filtered)
                    }
                }
                val isFeaturedSaved = featured != null && featured.id in libraryIds

                val listState = rememberRestorableLazyListState(tabState.listAnchorFor(tabCat), key = tabCat)
                @Composable
                fun ShelfBlock(shelf: CatalogShelf) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            SectionHeader(
                                title = shelf.title,
                                actionLabel = if (!shelf.browseKey.isNullOrBlank()) s.seeAll else null,
                                onAction = shelf.browseKey?.let { key ->
                                    { onOpenCategory(key, shelf.title) }
                                }
                            )
                            val badge = shelf.sourceBadge?.takeIf { it.isNotBlank() && !it.contains("stremio", ignoreCase = true) }
                            val subText = shelf.subtitle?.takeIf { it.isNotBlank() }
                            if (subText != null && badge != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = subText,
                                        style = TsumugiType.caption,
                                        color = palette.labelTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Text(
                                        text = " · $badge",
                                        style = TsumugiType.caption,
                                        color = palette.labelTertiary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            } else {
                                val singleSub = subText ?: badge
                                if (!singleSub.isNullOrBlank()) {
                                    Text(
                                        text = singleSub,
                                        style = TsumugiType.caption,
                                        color = palette.labelTertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        BoxWithConstraints(
                            Modifier.fillMaxWidth().padding(horizontal = TsumugiSpacing.screen).clipToBounds()
                        ) {
                            val gap = 10.dp
                            val tileWidth = with(LocalDensity.current) {
                                ((constraints.maxWidth - 2 * gap.roundToPx()) / 3).coerceAtLeast(1).toDp()
                            }
                            val shelfKey = "${tabCat}_${shelf.id}"
                            val row = rememberRestorableLazyListState(tabState.rowAnchorFor(shelfKey), key = shelfKey)
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                state = row,
                                flingBehavior = rememberSnapFlingBehavior(row, SnapPosition.Start),
                                horizontalArrangement = Arrangement.spacedBy(gap)
                            ) {
                                items(shelf.items, key = { "${shelf.id}|${it.id}" }) { item ->
                                    val itemCategory = when {
                                        item.type == MediaType.MANGA -> s.singularManga
                                        item.subtype == VideoSubtype.MOVIE -> s.singularMovie
                                        item.subtype == VideoSubtype.SERIES -> s.singularSeries
                                        item.subtype == VideoSubtype.ANIME -> s.singularAnime
                                        else -> categorySingular(shelf.categoryKey)
                                    }
                                    PosterTile(
                                        title = item.title,
                                        categoryTag = itemCategory,
                                        metaRight = item.year,
                                        coverUrl = CoverFiles.display(item.id, item.coverUrl),
                                        mediaType = item.type,
                                        width = tileWidth,
                                        onClick = { onOpenDetails(item.type, item.id) }
                                    )
                                }
                            }
                        }
                    }
                }

                @Composable
                fun FeaturedHeroCard(item: com.tsumugi.app.data.model.CatalogItem) {
                    val heroShape = RoundedCornerShape(TsumugiRadius.lg)
                    val heroInteraction = remember { MutableInteractionSource() }
                    val heroMeta = listOfNotNull(
                        item.year,
                        item.genres.take(2).joinToString(" · ").takeIf { it.isNotBlank() },
                        item.rating?.takeIf { it.isNotBlank() }?.let { "★ $it" }
                    ).joinToString(" · ")

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = TsumugiSpacing.screen)
                    ) {
                        val heroModifier = if (maxWidth > 520.dp) {
                            Modifier.fillMaxWidth().height(240.dp)
                        } else {
                            Modifier.fillMaxWidth().aspectRatio(16f / 11.0f)
                        }
                        Box(
                            modifier = heroModifier
                                .tsumugiPressScale(heroInteraction)
                                .clip(heroShape)
                                .background(palette.surface)
                                .clickable(interactionSource = heroInteraction, indication = null) {
                                    onOpenDetails(item.type, item.id)
                                }
                        ) {
                        val img = item.backdropUrl ?: CoverFiles.display(item.id, item.coverUrl)
                        if (!img.isNullOrBlank()) {
                            AsyncImage(
                                model = img,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color.Transparent,
                                        0.28f to palette.scrimSoft,
                                        0.64f to palette.badgeBg,
                                        1.0f to palette.scrimStrong.copy(.93f)
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = item.title,
                                    style = TsumugiType.headline,
                                    color = palette.onMedia,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (heroMeta.isNotBlank()) {
                                    Text(
                                        text = heroMeta,
                                        style = TsumugiType.caption,
                                        color = palette.onMediaMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TsumugiPrimaryButton(
                                    label = if (item.type == MediaType.VIDEO) s.watch else s.read,
                                    icon = if (item.type == MediaType.VIDEO) Icons.Outlined.PlayArrow else Icons.AutoMirrored.Outlined.MenuBook,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onOpenDetails(item.type, item.id) }
                                )

                                val saveInteraction = remember { MutableInteractionSource() }
                                Row(
                                    modifier = Modifier
                                        .weight(0.85f)
                                        .tsumugiPressScale(saveInteraction, pressedScale = 0.96f)
                                        .clip(CircleShape)
                                        .background(if (isFeaturedSaved) palette.accentOnDark.copy(alpha = 0.22f) else palette.onMedia.copy(.22f))
                                        .clickable(interactionSource = saveInteraction, indication = null) {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            scope.launch {
                                                if (isFeaturedSaved) {
                                                    container.removeFavorites(listOf(item.id))
                                                } else {
                                                    container.saveFavorite(
                                                        LibraryEntity(
                                                            id = item.id,
                                                            type = item.type,
                                                            subtype = item.subtype,
                                                            source = item.source,
                                                            title = item.title,
                                                            subtitle = item.subtitle,
                                                            description = item.description,
                                                            coverUrl = item.coverUrl,
                                                            backdropUrl = item.backdropUrl,
                                                            year = item.year,
                                                            rating = item.rating,
                                                            imdbId = item.imdbId,
                                                            readingSubtype = item.readingSubtype
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                        .height(44.dp)
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isFeaturedSaved) Icons.Outlined.Check else Icons.Outlined.Add,
                                        contentDescription = null,
                                        tint = if (isFeaturedSaved) palette.accentOnDark else palette.onMedia,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isFeaturedSaved) s.saved else s.save,
                                        style = TsumugiType.subheadMedium,
                                        color = if (isFeaturedSaved) palette.accentOnDark else palette.onMedia,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    }
                }

                val density = LocalDensity.current
                val revealDeadzonePx = with(density) { 6.dp.toPx() }
                val revealRangePx = with(density) { 54.dp.toPx() }
                val revealShiftPx = with(density) { 24.dp.toPx() }
                val topSliverPx = with(density) { 30.dp.toPx() }
                val verticalSnapProvider = remember(listState) {
                    val base = SnapLayoutInfoProvider(listState, SnapPosition.Start)
                    object : SnapLayoutInfoProvider by base {
                        override fun calculateApproachOffset(velocity: Float, decayOffset: Float): Float = 0f
                    }
                }
                val verticalSnapBehavior = rememberSnapFlingBehavior(verticalSnapProvider)

                LazyColumn(
                    state = listState,
                    flingBehavior = verticalSnapBehavior,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 87.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (featured != null) {
                        item(key = "featured_${tabCat}_${featured.id}") {
                            FeaturedHeroCard(featured)
                        }
                    }

                    // Curated Shelves
                    if (tabLoading) {
                        item {
                            DiscoverBentoSkeleton()
                        }
                    } else if (tabShelves.isEmpty()) {
                        item {
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                QuietEmptyState(
                                    icon = Icons.Outlined.CloudOff,
                                    title = s.catalogsUnavailable,
                                    message = s.checkConnectionMsg,
                                    actionLabel = s.refresh,
                                    onAction = { startLoad(targetCat = tabCat, force = true) }
                                )
                            }
                        }
                    } else {
                        items(visibleShelves.size, key = { idx -> "${tabCat}_${visibleShelves[idx].id}" }) { idx ->
                            val shelf = visibleShelves[idx]
                            val lazyIndex = if (featured != null) idx + 1 else idx
                            Box(
                                modifier = Modifier.graphicsLayer {
                                    val firstIdx = listState.firstVisibleItemIndex
                                    val firstOff = listState.firstVisibleItemScrollOffset
                                    val rel = lazyIndex - firstIdx
                                    if (rel == 0 && firstOff > 0) {
                                        val remaining = size.height - firstOff
                                        alpha = (remaining / topSliverPx).coerceIn(0f, 1f)
                                        translationY = 0f
                                        scaleX = 1f
                                        scaleY = 1f
                                    } else {
                                        val raw = when {
                                            rel <= 1 -> 1f
                                            rel == 2 -> ((firstOff - revealDeadzonePx) / revealRangePx).coerceIn(0f, 1f)
                                            else -> 0f
                                        }
                                        val eased = 1f - (1f - raw) * (1f - raw)
                                        alpha = eased
                                        translationY = revealShiftPx * (1f - eased)
                                        val sVal = 0.97f + 0.03f * eased
                                        scaleX = sVal
                                        scaleY = sVal
                                    }
                                }
                            ) {
                                ShelfBlock(shelf)
                            }
                        }
                    }
                }
            }
        }
    }
}
