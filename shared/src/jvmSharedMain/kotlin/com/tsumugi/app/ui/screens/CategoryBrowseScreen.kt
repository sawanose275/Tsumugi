package com.tsumugi.app.ui.screens

import com.tsumugi.app.ui.theme.TsumugiSpacing
import com.tsumugi.app.data.local.CoverFiles
import com.tsumugi.app.ui.ScrollAnchor
import com.tsumugi.app.ui.rememberRestorableLazyGridState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.model.CatalogItem
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.model.VideoSubtype
import com.tsumugi.app.ui.components.TsumugiFilterPill
import com.tsumugi.app.ui.components.TsumugiTopBar
import com.tsumugi.app.ui.theme.tsumugiPressScale
import com.tsumugi.app.ui.components.QuietEmptyState
import com.tsumugi.app.ui.components.SlidingSegmentedControl
import com.tsumugi.app.ui.components.mediaTypeIcon
import com.tsumugi.app.ui.theme.TsumugiRadius
import com.tsumugi.app.ui.theme.TsumugiType
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.LocalTsumugiStrings
import kotlinx.coroutines.launch

internal class CategoryBrowseViewModel : ViewModel() {
    var initializedKey: String? = null
    var sortMode by mutableStateOf("default")
    var selectedGenre by mutableStateOf<String?>(null)
    var availableGenres by mutableStateOf<List<String>>(emptyList())
    var items by mutableStateOf<List<CatalogItem>>(emptyList())
    var currentPage by mutableIntStateOf(1)
    var hasMore by mutableStateOf(false)
    var loadingInitial by mutableStateOf(true)
    var loadingMore by mutableStateOf(false)
    var errorMsg by mutableStateOf<String?>(null)
    var lastFetchSignature: String? = null
    var requestGen: Int = 0
    val gridAnchor = ScrollAnchor()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryBrowseScreen(
    container: TsumugiContainer,
    browseKey: String,
    title: String,
    onBack: () -> Unit,
    onOpenDetails: (MediaType, String) -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val scope = rememberCoroutineScope()
    val vm: CategoryBrowseViewModel = viewModel()
    if (vm.initializedKey != browseKey) {
        val initialSeed = container.catalogRepo.getCachedBrowseSeed(browseKey)
        vm.initializedKey = browseKey
        vm.sortMode = "default"
        vm.selectedGenre = null
        vm.availableGenres = emptyList()
        vm.items = initialSeed
        vm.currentPage = 1
        vm.hasMore = initialSeed.isNotEmpty()
        vm.loadingInitial = initialSeed.isEmpty()
        vm.loadingMore = false
        vm.errorMsg = null
        vm.lastFetchSignature = null
        vm.requestGen++
        vm.gridAnchor.reset()
    }
    val gridState = rememberRestorableLazyGridState(vm.gridAnchor, key = browseKey)

    val settings by container.settingsStore.settings.collectAsState()
    val extensionsOrNull by container.extensionsState.collectAsState()
    val libraryOrNull by container.libraryState.collectAsState()
    val historyOrNull by container.historyState.collectAsState()
    val extensions = extensionsOrNull.orEmpty()
    val library = libraryOrNull.orEmpty()
    val history = historyOrNull.orEmpty()

    val engine = remember(browseKey) { browseKey.substringBefore(":") }
    val supportsSort = engine == "cinemeta" || engine == "anilist" || (engine == "mal" && !browseKey.endsWith(":recs"))
    val sortOptions = remember(engine, s) {
        when (engine) {
            "mal" -> listOf("default" to s.sortDefault, "score" to s.sortScore, "popular" to s.sortPopular)
            else -> listOf("default" to s.sortFeatured, "score" to s.sortScore, "popular" to s.sortPopular, "recent" to s.sortRecent)
        }
    }

    val sortMode = vm.sortMode
    val selectedGenre = vm.selectedGenre
    val availableGenres = vm.availableGenres
    var showGenreSheet by remember { mutableStateOf(false) }

    val items = vm.items
    val currentPage = vm.currentPage
    val hasMore = vm.hasMore
    val loadingInitial = vm.loadingInitial
    val loadingMore = vm.loadingMore
    val errorMsg = vm.errorMsg

    suspend fun fetchPage(page: Int, append: Boolean) {
        val gen = if (append) vm.requestGen else ++vm.requestGen
        if (append) {
            if (vm.loadingMore || !vm.hasMore) return
            vm.loadingMore = true
        } else {
            val isDefaultView = vm.sortMode == "default" && vm.selectedGenre == null
            if (!isDefaultView) {
                vm.items = emptyList()
                vm.loadingInitial = true
            } else if (vm.items.isEmpty()) {
                vm.loadingInitial = true
            }
            vm.errorMsg = null
        }

        val res = try {
            Result.success(
                container.catalogRepo.loadBrowsePage(
                    browseKey = browseKey,
                    page = page,
                    sortMode = vm.sortMode,
                    genreFilter = vm.selectedGenre,
                    stremioService = container.stremioService,
                    extensions = extensions,
                    letterboxdLists = settings.letterboxdLists,
                    library = library,
                    history = history
                )
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }

        if (gen != vm.requestGen) return

        res.onSuccess { pageRes ->
            if (pageRes.availableGenres.isNotEmpty() && vm.availableGenres.isEmpty()) {
                vm.availableGenres = pageRes.availableGenres
            }
            if (pageRes.items.isNotEmpty() || vm.items.isEmpty() || vm.sortMode != "default" || vm.selectedGenre != null) {
                vm.items = if (append) {
                    (vm.items + pageRes.items).distinctBy { it.id }
                } else {
                    pageRes.items.distinctBy { it.id }
                }
            }
            vm.currentPage = page
            vm.hasMore = pageRes.hasMore && pageRes.items.isNotEmpty()
        }.onFailure { err ->
            if (!append && vm.items.isEmpty()) {
                vm.errorMsg = err.message ?: s.loadError
            }
            vm.hasMore = false
        }

        vm.loadingInitial = false
        vm.loadingMore = false
    }

    val fetchSignature = "$browseKey|$sortMode|$selectedGenre|${if (engine == "addon") extensions.size else 0}"
    LaunchedEffect(fetchSignature) {
        if (engine == "addon" && extensions.isEmpty()) return@LaunchedEffect
        if (vm.lastFetchSignature == fetchSignature && vm.items.isNotEmpty()) return@LaunchedEffect
        if (vm.lastFetchSignature != null && vm.lastFetchSignature != fetchSignature) {
            vm.gridAnchor.reset()
            gridState.scrollToItem(0)
        }
        vm.lastFetchSignature = fetchSignature
        fetchPage(page = 1, append = false)
    }

    // Infinite scroll trigger when within 6 items of the end
    val shouldLoadMore by remember {
        derivedStateOf {
            val layout = gridState.layoutInfo
            val total = layout.totalItemsCount
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 6
        }
    }

    LaunchedEffect(shouldLoadMore, hasMore, loadingInitial, loadingMore, fetchSignature) {
        if (shouldLoadMore && hasMore && !loadingInitial && !loadingMore && vm.lastFetchSignature == fetchSignature) {
            fetchPage(page = currentPage + 1, append = true)
        }
    }

    val subtitleText = buildString {
        if (items.isNotEmpty()) append("${items.size} ${s.titlesCount}")
        if (selectedGenre != null) {
            if (isNotEmpty()) append(" · ")
            append(s.translateGenre(selectedGenre!!))
        }
    }.ifBlank { null }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        TsumugiTopBar(
            title = title,
            subtitle = subtitleText,
            onBack = onBack,
            actions = {
                if (availableGenres.isNotEmpty()) {
                    TsumugiFilterPill(
                        label = selectedGenre?.let { s.translateGenre(it) } ?: s.genre,
                        selected = selectedGenre != null,
                        softActive = true,
                        icon = Icons.Outlined.FilterList,
                        onClick = { showGenreSheet = true }
                    )
                }
            }
        )

        if (supportsSort) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                SlidingSegmentedControl(
                    options = sortOptions,
                    selected = sortMode,
                    onSelect = { vm.sortMode = it },
                    compact = true
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                loadingInitial -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.accent, strokeWidth = 2.dp)
                    }
                }
                items.isEmpty() -> {
                    QuietEmptyState(
                        icon = Icons.Outlined.CloudOff,
                        title = if (errorMsg != null) s.loadError else s.noTitlesFound,
                        message = errorMsg ?: s.checkConnectionMsg,
                        actionLabel = s.retry,
                        onAction = { scope.launch { fetchPage(1, append = false) } }
                    )
                }
                else -> {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = if (supportsSort) 4.dp else 14.dp,
                            bottom = 32.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                    ) {
                        items(items, key = { it.id }) { item ->
                            BrowsePosterCard(
                                item = item,
                                onClick = { onOpenDetails(item.type, item.id) }
                            )
                        }

                        if (loadingMore) {
                            item(span = { GridItemSpan(3) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 18.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = palette.accent,
                                        strokeWidth = 2.dp
                                    )
                                }
                            }
                        } else if (hasMore) {
                            item(span = { GridItemSpan(3) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(palette.surface)
                                            .border(1.dp, palette.border, CircleShape)
                                            .clickable { scope.launch { fetchPage(currentPage + 1, append = true) } }
                                            .padding(horizontal = 16.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Outlined.Refresh, null, tint = palette.labelSecondary, modifier = Modifier.size(15.dp))
                                        Text(s.loadMore, style = TsumugiType.caption, color = palette.label)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGenreSheet) {
        ModalBottomSheet(
            onDismissRequest = { showGenreSheet = false },
            containerColor = palette.surface,
            contentColor = palette.label
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = TsumugiSpacing.sheet, vertical = 12.dp)
            ) {
                Text(
                    text = s.filterByGenre,
                    style = TsumugiType.headline,
                    color = palette.label,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        GenreChoiceRow(
                            label = s.allGenres,
                            selected = selectedGenre == null,
                            onClick = {
                                vm.selectedGenre = null
                                showGenreSheet = false
                            }
                        )
                    }
                    items(availableGenres) { g ->
                        GenreChoiceRow(
                            label = s.translateGenre(g),
                            selected = selectedGenre == g,
                            onClick = {
                                vm.selectedGenre = g
                                showGenreSheet = false
                            }
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun BrowsePosterCard(
    item: CatalogItem,
    onClick: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val shape = RoundedCornerShape(TsumugiRadius.md)
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .tsumugiPressScale(interaction)
            .clickable(interactionSource = interaction, indication = null) { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(palette.surface),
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
                Icon(
                    imageVector = mediaTypeIcon(item.type),
                    contentDescription = null,
                    tint = palette.labelTertiary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.title,
            style = TsumugiType.caption,
            color = palette.label,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        val kindLbl = when {
            item.type == MediaType.MANGA -> s.singularManga
            item.subtype == VideoSubtype.MOVIE -> s.singularMovie
            item.subtype == VideoSubtype.SERIES -> s.singularSeries
            item.subtype == VideoSubtype.ANIME -> s.singularAnime
            else -> s.singularMedia
        }
        val meta = listOfNotNull(item.year, kindLbl).joinToString(" · ")
        if (meta.isNotBlank()) {
            Text(
                text = meta,
                style = TsumugiType.micro,
                color = palette.labelTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GenreChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TsumugiRadius.md))
            .background(if (selected) palette.accentSoft else palette.fill)
            .border(
                1.dp,
                if (selected) palette.accent.copy(alpha = 0.45f) else palette.border,
                RoundedCornerShape(TsumugiRadius.md)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = TsumugiType.bodyMedium,
            color = if (selected) palette.accent else palette.label
        )
        if (selected) {
            Icon(Icons.Outlined.Check, null, tint = palette.accent, modifier = Modifier.size(18.dp))
        }
    }
}
