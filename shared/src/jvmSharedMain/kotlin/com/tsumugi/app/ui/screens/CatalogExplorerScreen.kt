package com.tsumugi.app.ui.screens

import com.tsumugi.app.data.local.CoverFiles
import com.tsumugi.app.ui.ScrollAnchor
import com.tsumugi.app.ui.rememberRestorableLazyListState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.extensions.*
import com.tsumugi.app.data.remote.CatalogExtra
import com.tsumugi.app.ui.theme.TsumugiStrings
import androidx.compose.runtime.key
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.foundation.lazy.items
import com.tsumugi.app.data.local.ExtensionEntity
import com.tsumugi.app.data.model.CatalogItem
import com.tsumugi.app.data.model.ExtensionKind
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.remote.StremioCatalogDescriptor
import com.tsumugi.app.ui.components.TsumugiTopBar
import com.tsumugi.app.ui.components.GroupedCard
import com.tsumugi.app.ui.components.GroupedDivider
import com.tsumugi.app.ui.components.GroupedRow
import com.tsumugi.app.ui.components.PosterTile
import com.tsumugi.app.ui.components.QuietEmptyState
import com.tsumugi.app.ui.components.SearchBarField
import com.tsumugi.app.ui.components.SectionHeader
import com.tsumugi.app.ui.components.SlidingSegmentedControl
import com.tsumugi.app.ui.theme.TsumugiRadius
import com.tsumugi.app.ui.theme.TsumugiType
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.LocalTsumugiStrings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koitharu.kotatsu.parsers.model.MangaState
import org.koitharu.kotatsu.parsers.model.SortOrder
import java.util.Locale

internal sealed interface ExplorerTarget {
    data class JarManga(val source: ExternalMangaSource) : ExplorerTarget
    data class RepoSource(val item: RepoExtensionItem) : ExplorerTarget
    data class StremioAddon(val ext: ExtensionEntity) : ExplorerTarget
    data class NuvioPlugin(val ext: ExtensionEntity) : ExplorerTarget
}

internal class FilterBrowserSession {
    var query by mutableStateOf("")
    var recent by mutableStateOf(false)
    var picks by mutableStateOf<Picks>(emptyMap())
    var lastRequestKey: String? = null
    var loadedPage: Int = 0
    var page by mutableIntStateOf(1)
    var offset by mutableIntStateOf(0)
    var results by mutableStateOf<List<CatalogItem>>(emptyList())
    var more by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var retry by mutableIntStateOf(0)
    val listAnchor = ScrollAnchor()
}

internal class CatalogExplorerViewModel : ViewModel() {
    var target by mutableStateOf<ExplorerTarget?>(null)
    var initializedForArg: String? = null
    var hubQuery by mutableStateOf("")
    val hubAnchor = ScrollAnchor()
    private val stremioSelectedCatalog = mutableMapOf<String, Int>()
    private val browsers = mutableMapOf<String, FilterBrowserSession>()

    fun stremioCatalogFor(extId: String): Int = stremioSelectedCatalog[extId] ?: 0
    fun setStremioCatalog(extId: String, index: Int) { stremioSelectedCatalog[extId] = index }
    fun browserFor(browserKey: String): FilterBrowserSession =
        browsers.getOrPut(browserKey) { FilterBrowserSession() }
}

private fun sortOrderLabel(order: SortOrder, s: TsumugiStrings): String = when (order) {
    SortOrder.POPULARITY -> s.sortPopular
    SortOrder.POPULARITY_TODAY -> "Em alta hoje"
    SortOrder.POPULARITY_WEEK -> "Semana"
    SortOrder.POPULARITY_MONTH -> "Mês"
    SortOrder.UPDATED -> s.latestFeed
    SortOrder.NEWEST -> s.shelfRecentReleases
    SortOrder.RATING -> s.sortScore
    SortOrder.ALPHABETICAL -> "A–Z"
    SortOrder.ALPHABETICAL_DESC -> "Z–A"
    SortOrder.RELEVANCE -> "Relevância"
    SortOrder.ADDED -> s.sortAdded
    else -> order.name.lowercase(Locale.ROOT).replace('_', ' ').replaceFirstChar { it.uppercase() }
}

private fun mangaStateLabel(state: MangaState, s: TsumugiStrings): String = when (state) {
    MangaState.ONGOING -> s.inProgress
    MangaState.FINISHED -> s.completed
    MangaState.PAUSED -> "Hiato"
    MangaState.ABANDONED -> "Abandonado"
    MangaState.UPCOMING -> s.shelfUpcoming
    MangaState.RESTRICTED -> "Restrito"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogExplorerScreen(
    container: TsumugiContainer,
    initialExtensionId: String? = null,
    onBack: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenDetails: (MediaType, String) -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val vm: CatalogExplorerViewModel = viewModel()

    val extensionsOrNull by container.extensionsState.collectAsState()
    val extensions = extensionsOrNull.orEmpty()
    val availableJarSources by container.externalJarEngine.availableSources.collectAsState()
    val enabledJarKeys by container.externalJarEngine.enabledKeys.collectAsState()
    val availableRepoExts by container.externalRepoEngine.availableExtensions.collectAsState()
    val enabledRepoKeys by container.externalRepoEngine.enabledKeys.collectAsState()

    val target = vm.target
    val hubQuery = vm.hubQuery

    // If opened directly from an extension row in ExtensionsScreen, select it automatically
    LaunchedEffect(initialExtensionId, extensions, availableJarSources, availableRepoExts) {
        if (vm.initializedForArg == initialExtensionId || initialExtensionId.isNullOrBlank()) return@LaunchedEffect
        if (initialExtensionId.startsWith("extrepo:") || initialExtensionId.startsWith("yz:")) {
            val repoKey = initialExtensionId.removePrefix("extrepo:").removePrefix("yz:")
            val repoItem = availableRepoExts.firstOrNull { it.key == repoKey }
            if (repoItem != null) {
                vm.target = ExplorerTarget.RepoSource(repoItem)
                vm.initializedForArg = initialExtensionId
            }
            return@LaunchedEffect
        }
        val ext = extensions.firstOrNull { it.id == initialExtensionId }
        if (ext != null) {
            when (ext.kind) {
                ExtensionKind.STREMIO -> {
                    vm.target = ExplorerTarget.StremioAddon(ext)
                    vm.initializedForArg = initialExtensionId
                }
                ExtensionKind.NUVIO_JS -> {
                    vm.target = ExplorerTarget.NuvioPlugin(ext)
                    vm.initializedForArg = initialExtensionId
                }
                ExtensionKind.PARSER_JAR, ExtensionKind.ANIKKU_REPO, ExtensionKind.MIHON_REPO -> {
                    vm.hubQuery = ext.name
                    vm.initializedForArg = initialExtensionId
                }
            }
        } else {
            val jarSrc = availableJarSources.firstOrNull { it.key == initialExtensionId }
            if (jarSrc != null) {
                vm.target = ExplorerTarget.JarManga(jarSrc)
                vm.initializedForArg = initialExtensionId
            }
        }
    }

    when (val current = target) {
        null -> {
            ExplorerHub(
                extensions = extensions,
                jarSources = availableJarSources,
                enabledJarKeys = enabledJarKeys,
                repoSources = availableRepoExts,
                enabledRepoKeys = enabledRepoKeys,
                query = hubQuery,
                hubAnchor = vm.hubAnchor,
                onQueryChange = { vm.hubQuery = it },
                onBack = onBack,
                onOpenExtensions = onOpenExtensions,
                onSelectTarget = { vm.target = it }
            )
        }

        is ExplorerTarget.RepoSource -> {
            ExternalRepoSourceBrowser(
                container = container,
                vm = vm,
                source = current.item,
                onBack = {
                    if (initialExtensionId == "extrepo:${current.item.key}" || initialExtensionId == "yz:${current.item.key}") onBack() else vm.target = null
                },
                onOpenItem = { item ->
                    container.catalogRepo.rememberItem(item)
                    onOpenDetails(item.type, item.id)
                }
            )
        }

        is ExplorerTarget.JarManga -> {
            JarSourceBrowser(
                container = container,
                vm = vm,
                source = current.source,
                onBack = {
                    if (initialExtensionId == current.source.key) onBack() else vm.target = null
                },
                onOpenItem = { item ->
                    container.catalogRepo.rememberItem(item)
                    onOpenDetails(MediaType.MANGA, item.id)
                }
            )
        }

        is ExplorerTarget.StremioAddon -> {
            StremioAddonBrowser(
                container = container,
                vm = vm,
                ext = current.ext,
                onBack = {
                    if (initialExtensionId == current.ext.id) onBack() else vm.target = null
                },
                onOpenItem = { item ->
                    container.catalogRepo.rememberItem(item)
                    onOpenDetails(MediaType.VIDEO, item.id)
                }
            )
        }

        is ExplorerTarget.NuvioPlugin -> {
            Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
                TsumugiTopBar(
                    title = current.ext.name,
                    subtitle = "Plugin Nuvio JS",
                    onBack = {
                        if (initialExtensionId == current.ext.id) onBack() else vm.target = null
                    }
                )
                Box(modifier = Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                    QuietEmptyState(
                        icon = Icons.Outlined.Code,
                        title = "Provedor de streams sob demanda",
                        message = "Plugins Nuvio JS não possuem catálogo próprio — eles fornecem links de vídeo automaticamente quando você abre qualquer filme, série ou anime no Início ou na Busca.\n\nURL: ${current.ext.url}"
                    )
                }
            }
        }
    }
}

@Composable
private fun ExplorerHub(
    extensions: List<ExtensionEntity>,
    jarSources: List<ExternalMangaSource>,
    enabledJarKeys: Set<String>,
    repoSources: List<RepoExtensionItem>,
    enabledRepoKeys: Set<String>,
    query: String,
    hubAnchor: ScrollAnchor,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onOpenExtensions: () -> Unit,
    onSelectTarget: (ExplorerTarget) -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val q = query.trim().lowercase(Locale.ROOT)

    val stremioAddons = remember(extensions, q) {
        extensions.filter {
            it.enabled && it.kind == ExtensionKind.STREMIO &&
                (q.isEmpty() || it.name.lowercase().contains(q))
        }
    }
    val nuvioPlugins = remember(extensions, q) {
        extensions.filter {
            it.enabled && it.kind == ExtensionKind.NUVIO_JS &&
                (q.isEmpty() || it.name.lowercase().contains(q))
        }
    }
    val filteredRepoSources = remember(repoSources, enabledRepoKeys, q) {
        if (q.isEmpty()) {
            val enabled = repoSources.filter { it.key in enabledRepoKeys }
            if (enabled.isNotEmpty()) enabled else repoSources.take(25)
        } else {
            repoSources.filter {
                it.name.lowercase().contains(q) ||
                    it.repoName.lowercase().contains(q) ||
                    it.lang.lowercase().contains(q)
            }.take(50)
        }
    }
    val filteredJarSources = remember(jarSources, enabledJarKeys, q) {
        val base = if (q.isEmpty()) {
            val enabled = jarSources.filter { it.key in enabledJarKeys }
            if (enabled.isNotEmpty()) enabled else jarSources.take(40)
        } else {
            jarSources.filter {
                it.title.lowercase().contains(q) ||
                    it.packName.lowercase().contains(q) ||
                    it.locale.lowercase().contains(q)
            }.take(60)
        }
        base
    }

    val nothingInstalled = stremioAddons.isEmpty() && nuvioPlugins.isEmpty() && jarSources.isEmpty() && repoSources.isEmpty()

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        TsumugiTopBar(
            title = s.rowExploreTitle,
            subtitle = s.rowExploreSub,
            onBack = onBack
        )

        val hubListState = rememberRestorableLazyListState(hubAnchor)
        LazyColumn(
            state = hubListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                SearchBarField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = "Filtrar fontes, idiomas ou pacotes..."
                )
            }

            if (nothingInstalled) {
                item {
                    QuietEmptyState(
                        icon = Icons.Outlined.Explore,
                        title = "Nenhuma fonte adicionada",
                        message = "Adicione extensões de leitura ou vídeo em Fontes e extensões para explorar seus catálogos aqui.",
                        actionLabel = "Abrir Fontes e extensões",
                        onAction = onOpenExtensions
                    )
                }
            } else {
                if (filteredRepoSources.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val headerLabel = if (q.isEmpty() && enabledRepoKeys.isNotEmpty()) {
                                "Fontes externas ativas (in-app)"
                            } else {
                                "Fontes externas (in-app)"
                            }
                            SectionHeader(title = headerLabel, count = filteredRepoSources.size, grouped = true)
                            GroupedCard {
                                filteredRepoSources.forEachIndexed { idx, src ->
                                    if (idx > 0) GroupedDivider()
                                    val loc = src.lang.ifBlank { "Multi" }.uppercase(Locale.ROOT)
                                    val kindLabel = if (src.isAnime) "Vídeo / Anime" else "Leitura / Mangá"
                                    GroupedRow(
                                        title = src.name,
                                        subtitle = "${src.repoName} · $kindLabel · $loc",
                                        icon = if (src.isAnime) Icons.Outlined.Movie else Icons.AutoMirrored.Outlined.MenuBook,
                                        showChevron = true,
                                        onClick = { onSelectTarget(ExplorerTarget.RepoSource(src)) }
                                    )
                                }
                            }
                        }
                    }
                }

                if (stremioAddons.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeader(title = "Extensões de vídeo", count = stremioAddons.size, grouped = true)
                            GroupedCard {
                                stremioAddons.forEachIndexed { idx, ext ->
                                    if (idx > 0) GroupedDivider()
                                    GroupedRow(
                                        title = ext.name,
                                        subtitle = ext.description ?: ext.url,
                                        icon = Icons.Outlined.Movie,
                                        showChevron = true,
                                        onClick = { onSelectTarget(ExplorerTarget.StremioAddon(ext)) }
                                    )
                                }
                            }
                        }
                    }
                }

                if (filteredJarSources.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val headerLabel = if (q.isEmpty() && enabledJarKeys.isNotEmpty()) {
                                "Fontes de Mangá ativas (.jar)"
                            } else {
                                "Fontes de Mangá (.jar)"
                            }
                            SectionHeader(title = headerLabel, count = filteredJarSources.size, grouped = true)
                            GroupedCard {
                                filteredJarSources.forEachIndexed { idx, src ->
                                    if (idx > 0) GroupedDivider()
                                    val loc = src.locale.ifBlank { "Multi" }.uppercase(Locale.ROOT)
                                    GroupedRow(
                                        title = src.title,
                                        subtitle = "${src.packName} · $loc",
                                        icon = Icons.AutoMirrored.Outlined.MenuBook,
                                        showChevron = true,
                                        onClick = { onSelectTarget(ExplorerTarget.JarManga(src)) }
                                    )
                                }
                            }
                        }
                    }
                }

                if (nuvioPlugins.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeader(title = "Provedores Nuvio JS (Streams)", count = nuvioPlugins.size, grouped = true)
                            GroupedCard {
                                nuvioPlugins.forEachIndexed { idx, ext ->
                                    if (idx > 0) GroupedDivider()
                                    GroupedRow(
                                        title = ext.name,
                                        subtitle = "Fornece links de vídeo sob demanda (Filme / Série)",
                                        icon = Icons.Outlined.Code,
                                        showChevron = true,
                                        onClick = { onSelectTarget(ExplorerTarget.NuvioPlugin(ext)) }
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

private fun ExternalSourceBrowseOptions.fields(s: TsumugiStrings): List<FilterField> = buildList {
    val locale = Locale.forLanguageTag(s.code)
    fun select(key: String, label: String, choices: List<String>) {
        if (choices.isNotEmpty()) add(FilterField(key, label, FieldKind.SELECT, choices = choices))
    }
    fun group(key: String, name: String, entries: Collection<*>, label: (Any?) -> String = {
        it.toString().lowercase(locale).replace('_', ' ').replaceFirstChar(Char::uppercase)
    }) {
        if (entries.isNotEmpty()) add(FilterField(key, name, FieldKind.GROUP, children = entries.map {
            FilterField("$key/$it", label(it), FieldKind.CHECK, "false")
        }))
    }
    select("order", s.sortOrder, sortOrders.map { sortOrderLabel(it, s) })
    if (caps?.isMultipleTagsSupported == true && tags.isNotEmpty()) {
        val tri = caps.isTagsExclusionSupported
        add(FilterField("tag", s.genre, FieldKind.GROUP, children = tags.map {
            FilterField("tag/${it.key}", it.title, if (tri) FieldKind.TRI else FieldKind.CHECK, if (tri) "0" else "false")
        }))
    } else {
        select("genre", s.genre, tags.map { it.title })
        if (caps?.isTagsExclusionSupported == true && tags.isNotEmpty())
            add(FilterField("exclude", "✕ ${s.genre}", FieldKind.GROUP, children = tags.map {
                FilterField("exclude/${it.key}", it.title, FieldKind.CHECK, "false")
            }))
    }
    group("state", s.statusLabel, options?.availableStates.orEmpty()) { mangaStateLabel(it as MangaState, s) }
    group("type", s.mediaFormat, options?.availableContentTypes.orEmpty())
    group("demo", s.audience, options?.availableDemographics.orEmpty())
    group("rating", s.ageRating, options?.availableContentRating.orEmpty())
    select("language", s.languagesTitle, languages.map { it.getDisplayName(locale) })
    if (caps?.isOriginalLocaleSupported == true) select("original", s.originalLanguage, originals.map { it.getDisplayName(locale) })
    if (caps?.isAuthorSearchSupported == true) add(FilterField("author", s.authorLabel, FieldKind.TEXT))
    if (caps?.isYearSupported == true) add(FilterField("year", s.sortYear, FieldKind.YEAR))
    if (caps?.isYearRangeSupported == true) {
        add(FilterField("from", s.yearStart, FieldKind.YEAR))
        add(FilterField("to", s.yearEnd, FieldKind.YEAR))
    }
}

private fun StremioCatalogDescriptor.allExtras(): List<CatalogExtra> {
    val other = extras.filterNot { it.name == "genre" }
    val genre = extras.firstOrNull { it.name == "genre" }
    return if (genres.isNotEmpty()) listOf(genre?.copy(options = genres) ?: CatalogExtra("genre", genres, 1, false)) + other
        else extras
}

private fun CatalogExtra.field(s: TsumugiStrings): FilterField {
    val label = when (name) {
        "genre" -> s.genre
        "year" -> s.sortYear
        "sort" -> s.sortOrder
        else -> name.replace('_', ' ').replaceFirstChar(Char::uppercase)
    } + if (required) " *" else ""
    if (options.isEmpty()) return FilterField(name, label, FieldKind.TEXT)
    if (limit == 1) return FilterField(name, label, FieldKind.SELECT, choices = options)
    return FilterField(name, label, FieldKind.GROUP, children = options.mapIndexed { i, option ->
        FilterField("$name/$i", option, FieldKind.CHECK, "false")
    })
}

private fun CatalogExtra.selected(values: Picks): List<String> = when {
    options.isEmpty() -> listOfNotNull(values[name]?.trim()?.takeIf { it.isNotBlank() })
    limit == 1 -> listOfNotNull(values[name]?.toIntOrNull()?.let { options.getOrNull(it) })
    else -> options.filterIndexed { i, _ -> values["$name/$i"] == "true" }
}

@Composable
private fun ExternalRepoSourceBrowser(
    container: TsumugiContainer, vm: CatalogExplorerViewModel, source: RepoExtensionItem, onBack: () -> Unit, onOpenItem: (CatalogItem) -> Unit
) {
    val engine = container.externalRepoEngine
    var options by remember(source.key) { mutableStateOf<RepoOptions?>(null) }
    var version by remember(source.key) { mutableIntStateOf(0) }
    var failed by remember(source.key) { mutableStateOf(false) }
    LaunchedEffect(source.key, version) {
        failed = false
        try {
            val first = engine.browseOptions(source)
            options = first
            if (first.fields.none { it.kind != FieldKind.HEADER && it.kind != FieldKind.LINE }) {
                repeat(4) {
                    delay(650)
                    val updated = engine.browseOptions(source)
                    if (updated.fields.any { it.kind != FieldKind.HEADER && it.kind != FieldKind.LINE }) {
                        options = updated
                        return@LaunchedEffect
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Throwable) { failed = true }
    }
    key(source.key) {
        FilterBrowser(
            session = vm.browserFor("repo:${source.key}"),
            title = source.name,
            subtitle = "${source.repoName} · ${source.lang.uppercase(Locale.ROOT)}",
            onBack = onBack,
            onOpenItem = onOpenItem,
            fields = options?.fields.orEmpty(),
            popular = true,
            latest = options?.latest == true,
            retryOptions = if (failed) ({ version++ }) else null
        ) { page, _, query, latest, values ->
            engine.browsePage(source, page, query, latest, options, values)
        }
    }
}

@Composable
private fun JarSourceBrowser(
    container: TsumugiContainer, vm: CatalogExplorerViewModel, source: ExternalMangaSource, onBack: () -> Unit, onOpenItem: (CatalogItem) -> Unit
) {
    val s = LocalTsumugiStrings.current
    val engine = container.externalJarEngine
    var options by remember(source.key) { mutableStateOf<ExternalSourceBrowseOptions?>(null) }
    var version by remember(source.key) { mutableIntStateOf(0) }
    var failed by remember(source.key) { mutableStateOf(false) }
    LaunchedEffect(source.key, version) {
        failed = false
        try { options = engine.getBrowseOptions(source) }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Throwable) { failed = true }
    }
    val fields = remember(options, s) { options?.fields(s).orEmpty() }
    key(source.key) {
        FilterBrowser(
            session = vm.browserFor("jar:${source.key}"),
            title = source.title,
            subtitle = "${source.packName} · ${source.locale}",
            onBack = onBack,
            onOpenItem = onOpenItem,
            fields = fields,
            searchable = options?.caps?.isSearchSupported != false,
            separate = options?.caps?.isSearchWithFiltersSupported == false,
            retryOptions = if (failed) ({ version++ }) else null,
            valid = { picks ->
                val from = picks["from"]?.toIntOrNull() ?: 0
                val to = picks["to"]?.toIntOrNull() ?: Int.MAX_VALUE
                val genre = picks["genre"]?.toIntOrNull()?.let { options?.tags?.getOrNull(it) }
                from <= to && (genre == null || picks["exclude/${genre.key}"] != "true")
            }
        ) { _, offset, query, _, values ->
            val list = engine.browseSource(source, options, values, query, offset)
            SourcePage(list, list.isNotEmpty())
        }
    }
}

@Composable
private fun StremioAddonBrowser(
    container: TsumugiContainer, vm: CatalogExplorerViewModel, ext: ExtensionEntity, onBack: () -> Unit, onOpenItem: (CatalogItem) -> Unit
) {
    val s = LocalTsumugiStrings.current
    val p = LocalTsumugiPalette.current
    var catalogs by remember(ext.id) { mutableStateOf<List<StremioCatalogDescriptor>?>(null) }
    var selected by remember(ext.id) { mutableIntStateOf(vm.stremioCatalogFor(ext.id)) }
    var version by remember(ext.id) { mutableIntStateOf(0) }
    LaunchedEffect(ext.id, version) {
        catalogs = null
        catalogs = runCatching { container.stremioService.fetchAddonCatalogs(ext.url) }.getOrDefault(emptyList())
    }
    val cat = catalogs?.getOrNull(selected)
    if (cat == null) {
        Column(Modifier.fillMaxSize().background(p.bg)) {
            TsumugiTopBar(ext.name, onBack = onBack)
            if (catalogs == null) CircularProgressIndicator(Modifier.padding(24.dp), color = p.accent)
            else QuietEmptyState(icon = Icons.Outlined.Movie, title = s.catalogsUnavailable,
                message = s.checkConnectionMsg, actionLabel = s.retry, onAction = { version++ })
        }
        return
    }
    key(ext.id, selected) {
        val extras = remember(cat) { cat.allExtras() }
        val fields = remember(extras, s) { extras.map { it.field(s) } }
        FilterBrowser(
            session = vm.browserFor("stremio:${ext.id}:$selected"),
            title = ext.name,
            subtitle = cat.name,
            onBack = onBack,
            onOpenItem = onOpenItem,
            fields = fields,
            searchable = cat.supportsSearch,
            valid = { values -> extras.all {
                val size = it.selected(values).size
                (!it.required || size > 0) && (it.limit <= 0 || size <= it.limit)
            } },
            header = {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    catalogs.orEmpty().forEachIndexed { i, entry ->
                        ExplorerFilterPill("${entry.name} · ${entry.type}", selected == i) {
                            selected = i
                            vm.setStremioCatalog(ext.id, i)
                        }
                    }
                }
            }
        ) { _, offset, query, _, values ->
            val list = container.stremioService.fetchCatalogItems(ext.url, ext.name, cat, search = query,
                skip = offset, selections = extras.associate { it.name to it.selected(values).joinToString(",") })
            SourcePage(list, cat.supportsSkip && list.isNotEmpty())
        }
    }
}

@Composable
private fun FilterBrowser(
    session: FilterBrowserSession,
    title: String, subtitle: String, onBack: () -> Unit, onOpenItem: (CatalogItem) -> Unit,
    fields: List<FilterField>, popular: Boolean = false, latest: Boolean = false,
    searchable: Boolean = true, separate: Boolean = false, retryOptions: (() -> Unit)? = null,
    valid: (Picks) -> Boolean = { true }, header: @Composable () -> Unit = {},
    load: suspend (Int, Int, String, Boolean, Picks) -> SourcePage
) {
    val s = LocalTsumugiStrings.current
    val p = LocalTsumugiPalette.current
    var show by remember { mutableStateOf(false) }
    val query = session.query
    val recent = session.recent
    val picks = session.picks
    val allowed = valid(picks)
    val state = rememberRestorableLazyListState(session.listAnchor, key = session)
    val term = query.trim()
    val requestKey = remember(term, recent, picks, allowed) {
        "$term|$recent|$allowed|${picks.entries.sortedBy { it.key }.joinToString("&") { "${it.key}=${it.value}" }}"
    }
    if (session.lastRequestKey != requestKey) {
        session.lastRequestKey = requestKey
        session.loadedPage = 0
        session.page = 1
        session.offset = 0
        session.results = emptyList()
        session.more = false
        session.loading = allowed
        session.failed = false
        session.listAnchor.reset()
    }
    val page = session.page
    val results = session.results
    val more = session.more
    val loading = session.loading
    val failed = session.failed
    val retry = session.retry

    LaunchedEffect(requestKey, page, retry) {
        if (!allowed) return@LaunchedEffect
        if (session.loadedPage >= page && session.results.isNotEmpty() && !session.failed) {
            session.loading = false
            return@LaunchedEffect
        }
        session.loading = true
        session.failed = false
        if (page == 1) {
            state.scrollToItem(0)
            if (term.isNotEmpty()) delay(350)
        }
        try {
            val response = load(page, session.offset, term, recent, picks)
            val combined = (session.results + response.items).distinctBy { it.id }
            session.more = response.hasNext && combined.size > session.results.size
            session.offset += response.items.size
            session.results = combined
            session.loadedPage = page
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Throwable) { session.failed = true }
        finally { session.loading = false }
    }
    if (show) SourceFilterSheet(fields, picks, { show = false }, valid) {
        session.picks = it
        session.recent = false
        if (separate && it.isNotEmpty()) session.query = ""
        show = false
    }
    Column(Modifier.fillMaxSize().background(p.bg)) {
        TsumugiTopBar(title, subtitle, onBack, actions = {
            if (fields.isNotEmpty()) IconButton(onClick = { show = true }) {
                Icon(Icons.Outlined.Tune, s.filter, tint = if (picks.isEmpty()) p.label else p.accent)
            }
        })
        val window = androidx.compose.ui.platform.LocalWindowInfo.current
        val (columns, tileWidth) = with(androidx.compose.ui.platform.LocalDensity.current) {
            val screenWidthDp = window.containerSize.width.toDp()
            val cols = if (screenWidthDp >= 632.dp) 5 else 3
            val gap = 12.dp
            val contentWidth = (screenWidthDp - 32.dp).coerceAtLeast(180.dp)
            cols to ((contentWidth - gap * (cols - 1)) / cols)
        }
        LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    header()
                    if (searchable) SearchBarField(query, {
                        session.query = it
                        session.recent = false
                        if (separate && it.isNotBlank()) session.picks = emptyMap()
                    }, "${s.search} · $title")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (popular) ExplorerFilterPill(s.sortPopular, !recent && picks.isEmpty() && term.isEmpty()) {
                            session.recent = false; session.picks = emptyMap(); session.query = ""
                        }
                        if (latest) ExplorerFilterPill(s.latestFeed, recent) {
                            session.recent = true; session.picks = emptyMap(); session.query = ""
                        }
                        if (fields.isNotEmpty()) ExplorerFilterPill(
                            if (picks.isEmpty()) s.filter else "${s.filter} · ${picks.size}", picks.isNotEmpty()
                        ) { show = true }
                        if (picks.isNotEmpty()) ExplorerFilterPill(s.clear, false) { session.picks = emptyMap() }
                        if (retryOptions != null) ExplorerFilterPill("${s.filter} · ${s.retry}", false, retryOptions)
                    }
                    if (separate && searchable && (term.isNotEmpty() || picks.isNotEmpty()))
                        Text(s.filterOnly, color = p.labelSecondary, style = TsumugiType.caption)
                }
            }
            if (results.isNotEmpty()) {
                val rows = results.chunked(columns)
                items(
                    items = rows,
                    key = { row -> row.first().id }
                ) { row ->
                    ExplorerPosterRow(row, columns, tileWidth, onOpenItem)
                }
            }
            when {
                !allowed -> item { TextButton(onClick = { show = true }) { Text(s.filter) } }
                loading -> item { Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = p.accent, strokeWidth = 2.dp)
                } }
                failed -> item { QuietEmptyState(icon = Icons.Outlined.Movie, title = s.loadError,
                    message = s.checkConnectionMsg, actionLabel = s.retry, onAction = { session.retry++ }) }
                results.isEmpty() -> item { Text(s.noTitlesFound, color = p.labelSecondary) }
                more -> item { TextButton(onClick = { if (!session.loading) { session.loading = true; session.page++ } }, modifier = Modifier.fillMaxWidth()) {
                    Text(s.loadMore, color = p.accent)
                } }
            }
        }
    }
}

@Composable
private fun ExplorerPosterRow(
    rowItems: List<CatalogItem>,
    columns: Int,
    tileWidth: androidx.compose.ui.unit.Dp,
    onOpenItem: (CatalogItem) -> Unit
) {
    val gap = 12.dp
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(gap)
    ) {
        rowItems.forEach { item ->
            PosterTile(
                title = item.title,
                categoryTag = item.subtitle ?: item.source,
                metaRight = item.year,
                coverUrl = CoverFiles.display(item.id, item.coverUrl),
                mediaType = item.type,
                width = tileWidth,
                onClick = { onOpenItem(item) }
            )
        }
        repeat((columns - rowItems.size).coerceAtLeast(0)) {
            Spacer(Modifier.width(tileWidth))
        }
    }
}

@Composable
private fun ExplorerFilterPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (active) palette.accentSoft else palette.fill)
            .border(1.dp, if (active) palette.accent else palette.border, CircleShape)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = TsumugiType.caption,
            color = if (active) palette.accent else palette.labelSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
