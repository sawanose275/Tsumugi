package com.tsumugi.app.ui.screens

import com.tsumugi.app.ui.theme.tsumugiSwitchColors
import com.tsumugi.app.ui.theme.TsumugiSpacing
import com.tsumugi.app.ui.rememberRestorableLazyListState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.rememberLazyListState
import com.tsumugi.app.ui.components.SlidingSegmentedControl
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.extensions.sourceLanguage
import com.tsumugi.app.data.extensions.DetectedUrlResult
import com.tsumugi.app.data.extensions.ExternalMangaSource
import com.tsumugi.app.data.extensions.RepoExtensionItem
import com.tsumugi.app.data.model.ExtensionKind
import com.tsumugi.app.data.local.ExtensionEntity
import com.tsumugi.app.ui.components.TsumugiFilterPill
import com.tsumugi.app.ui.components.TsumugiTextField
import com.tsumugi.app.ui.components.TsumugiTopBar
import com.tsumugi.app.ui.components.GroupedCard
import com.tsumugi.app.ui.components.GroupedDivider
import com.tsumugi.app.ui.components.GroupedRow
import com.tsumugi.app.ui.components.OrganicIconButton
import com.tsumugi.app.ui.components.QuietEmptyState
import com.tsumugi.app.ui.components.SearchBarField
import com.tsumugi.app.ui.components.SectionHeader
import com.tsumugi.app.ui.theme.TsumugiMotion
import com.tsumugi.app.ui.theme.TsumugiRadius
import com.tsumugi.app.ui.theme.TsumugiType
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.LocalTsumugiStrings
import kotlinx.coroutines.launch
import org.koitharu.kotatsu.parsers.model.ContentType
import java.util.Locale

private fun normalizeLangCode(raw: String): String {
    val clean = raw.trim().lowercase(Locale.ROOT)
    return when {
        clean.isBlank() || clean == "all" || clean == "multi" -> "all"
        clean.startsWith("pt") -> "pt"
        clean.startsWith("en") -> "en"
        clean.startsWith("es") -> "es"
        clean.startsWith("ja") || clean == "jp" -> "ja"
        clean.startsWith("ko") || clean == "kr" -> "ko"
        clean.startsWith("zh") || clean == "cn" -> "zh"
        clean.startsWith("fr") -> "fr"
        clean.startsWith("it") -> "it"
        clean.startsWith("de") -> "de"
        clean.startsWith("ru") -> "ru"
        clean.startsWith("id") -> "id"
        clean.startsWith("vi") -> "vi"
        clean.startsWith("tr") -> "tr"
        clean.startsWith("pl") -> "pl"
        clean.startsWith("ar") -> "ar"
        clean.startsWith("th") -> "th"
        clean.startsWith("uk") -> "uk"
        else -> clean.substringBefore("-").substringBefore("_")
    }
}

private fun languageShortCode(code: String): String = when (code) {
    "all" -> "Multi"
    "pt" -> "PT"
    else -> code.uppercase(Locale.ROOT)
}

private fun languageSortRank(code: String): Int = when (code) {
    "pt" -> 0
    "all" -> 1
    "en" -> 2
    "es" -> 3
    "ja" -> 4
    "ko" -> 5
    "zh" -> 6
    else -> 10
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsScreen(
    installLink: String? = null,
    clearLink: () -> Unit = {},
    container: TsumugiContainer,
    onBack: () -> Unit,
    onOpenExplorer: (String?) -> Unit = {}
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val scope = rememberCoroutineScope()
    val tabState = container.tabStateStore.extensions

    val settings by container.settingsStore.settings.collectAsState()
    val extensionsOrNull by container.extensionsState.collectAsState()
    val extensions = extensionsOrNull.orEmpty()
    val availableJarSources by container.externalJarEngine.availableSources.collectAsState()
    val enabledJarKeys by container.externalJarEngine.enabledKeys.collectAsState()
    val loadedPackCounts by container.externalJarEngine.loadedPackCounts.collectAsState()
    val availableRepoExts by container.externalRepoEngine.availableExtensions.collectAsState()
    val enabledRepoKeys by container.externalRepoEngine.enabledKeys.collectAsState()
    val loadingRepoKeys by container.externalRepoEngine.loadingKeys.collectAsState()
    val repoErrors by container.externalRepoEngine.lastErrors.collectAsState()

    val activeTab = tabState.activeTab
    val searchQuery = tabState.queryFor(activeTab)
    var busyPackId by remember { mutableStateOf<String?>(null) }

    // Modals
    var addDialogOpen by remember { mutableStateOf(false) }
    var showPacksSheet by remember { mutableStateOf(false) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var inputUrl by remember { mutableStateOf("") }
    var inputName by remember { mutableStateOf("") }
    var detecting by remember { mutableStateOf(false) }
    var refreshError by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Silently clean up any duplicate URL rows in Room
    LaunchedEffect(extensions) {
        val seenUrls = mutableSetOf<String>()
        val duplicateIds = mutableListOf<String>()
        for (ext in extensions) {
            val norm = ext.url.trim().trimEnd('/').lowercase(Locale.ROOT)
            if (!seenUrls.add(norm)) duplicateIds.add(ext.id)
        }
        duplicateIds.forEach { container.database.extensionDao().deleteById(it) }
    }

    val jarPacks = remember(extensions) {
        extensions.filter { it.kind == ExtensionKind.PARSER_JAR }
            .distinctBy { it.url.trim().lowercase(Locale.ROOT) }
    }
    val streamAddons = remember(extensions) {
        extensions.filter { it.kind == ExtensionKind.STREMIO || it.kind == ExtensionKind.NUVIO_JS }
            .distinctBy { it.url.trim().lowercase(Locale.ROOT) }
            .sortedBy { it.kind != ExtensionKind.STREMIO }
    }
    val repoAnimeRepos = remember(extensions) {
        extensions.filter { it.kind == ExtensionKind.ANIKKU_REPO }
            .distinctBy { it.url.trim().lowercase(Locale.ROOT) }
    }
    val repoMangaRepos = remember(extensions) {
        extensions.filter { it.kind == ExtensionKind.MIHON_REPO }
            .distinctBy { it.url.trim().lowercase(Locale.ROOT) }
    }
    val reading = activeTab == "MANGA"
    val pt = s.code == "pt"
    val readingGuide = remember(s.code) { sourceGuide(true, s) }
    val videoGuide = remember(s.code) { sourceGuide(false, s) }
    val guide = if (reading) readingGuide else videoGuide
    val allExternalRepos = if (reading) repoMangaRepos else repoAnimeRepos
    val connectionCount = allExternalRepos.size + if (reading) jarPacks.size else 0
    val manageLabel = if (reading) s.packages else s.videoRepos
    fun openAdd() {
        errorMsg = null
        inputName = ""
        inputUrl = ""
        refreshError = null
        addDialogOpen = true
    }
    val incoming = remember(installLink) { installLink?.let { com.tsumugi.app.data.extensions.parseInstallLink(it) } }
    var preview by remember { mutableStateOf<com.tsumugi.app.data.extensions.InstallLink?>(null) }
    LaunchedEffect(incoming, detecting) {
        if (incoming != null && !detecting && preview != incoming) {
            showPacksSheet = false
            showLanguageSheet = false
            tabState.activeTab = if (incoming.video) "STREAM" else "MANGA"
            openAdd()
            inputUrl = incoming.url
            preview = incoming
        }
    }
    fun closeImport() {
        if (preview == incoming) clearLink()
        preview = null
        addDialogOpen = false
    }
    val clipboardContext = com.tsumugi.app.platform.LocalAppContext.current
    val layout = settings.sourceLayout.coerceIn(0, 2)
    val hideNsfw = settings.hideNsfwExtensions
    val allRepoAnimeExts = remember(availableRepoExts) {
        availableRepoExts.filter { it.isAnime }
    }
    val allRepoMangaExts = remember(availableRepoExts) {
        availableRepoExts.filter { !it.isAnime }
    }
    val repoAnimeExts = remember(allRepoAnimeExts, hideNsfw) {
        if (hideNsfw) allRepoAnimeExts.filter { !it.nsfw } else allRepoAnimeExts
    }
    val repoMangaExts = remember(allRepoMangaExts, hideNsfw) {
        if (hideNsfw) allRepoMangaExts.filter { !it.nsfw } else allRepoMangaExts
    }

    // Deduplicate manga sources across multiple .jar packs (preferring enabled ones)
    val allDeduplicatedJarSources = remember(availableJarSources, enabledJarKeys) {
        availableJarSources
            .sortedByDescending { it.key in enabledJarKeys }
            .distinctBy { "${it.title.trim().lowercase(Locale.ROOT)}|${normalizeLangCode(it.locale)}" }
    }
    val deduplicatedMangaSources = remember(allDeduplicatedJarSources, hideNsfw) {
        if (hideNsfw) allDeduplicatedJarSources.filter { it.contentType != ContentType.HENTAI } else allDeduplicatedJarSources
    }

    val hiddenNsfwCount = remember(activeTab, hideNsfw, allRepoAnimeExts, allRepoMangaExts, allDeduplicatedJarSources) {
        if (!hideNsfw) 0
        else if (activeTab == "STREAM") allRepoAnimeExts.count { it.nsfw }
        else allRepoMangaExts.count { it.nsfw } + allDeduplicatedJarSources.count { it.contentType == ContentType.HENTAI }
    }

    // Dynamic language breakdown with counts (tab-aware & NSFW-aware)
    val languageStats = remember(activeTab, deduplicatedMangaSources, repoMangaExts, repoAnimeExts) {
        val locales = if (activeTab == "STREAM") {
            repoAnimeExts.map { normalizeLangCode(it.lang) }
        } else {
            deduplicatedMangaSources.map { normalizeLangCode(it.locale) } +
                repoMangaExts.map { normalizeLangCode(it.lang) }
        }
        locales
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareBy<Map.Entry<String, Int>>({ languageSortRank(it.key) }, { -it.value }, { it.key }))
            .map { it.key to it.value }
    }

    val selectedLangs = remember(settings.extensionLanguages) { settings.extensionLanguages.toSet() }
    val allLanguagesActive = selectedLangs.isEmpty()
    val availableLangCodes = remember(languageStats) { languageStats.map { it.first }.toSet() }
    val matchingSelectedLangs = remember(selectedLangs, availableLangCodes) {
        selectedLangs.filter { it in availableLangCodes }.toSet()
    }

    val qLower = searchQuery.trim().lowercase(Locale.ROOT)

    val activeRepoAnime = remember(s.code, repoAnimeExts, enabledRepoKeys, qLower) {
        repoAnimeExts.filter {
            it.key in enabledRepoKeys && (qLower.isEmpty() || it.name.lowercase(Locale.ROOT).contains(qLower))
        }
    }
    val availableRepoAnime = remember(s.code, repoAnimeExts, enabledRepoKeys, qLower, selectedLangs) {
        repoAnimeExts.filter {
            it.key !in enabledRepoKeys &&
                (selectedLangs.isEmpty() || normalizeLangCode(it.lang) in selectedLangs) &&
                (qLower.isEmpty() || it.name.lowercase(Locale.ROOT).contains(qLower) ||
                    sourceLanguage(it.lang, s.code).lowercase(Locale.ROOT).contains(qLower))
        }
    }
    val activeRepoManga = remember(s.code, repoMangaExts, enabledRepoKeys, qLower) {
        repoMangaExts.filter {
            it.key in enabledRepoKeys && (qLower.isEmpty() || it.name.lowercase(Locale.ROOT).contains(qLower))
        }
    }
    val availableRepoManga = remember(s.code, repoMangaExts, enabledRepoKeys, qLower, selectedLangs) {
        repoMangaExts.filter {
            it.key !in enabledRepoKeys &&
                (selectedLangs.isEmpty() || normalizeLangCode(it.lang) in selectedLangs) &&
                (qLower.isEmpty() || it.name.lowercase(Locale.ROOT).contains(qLower) ||
                    sourceLanguage(it.lang, s.code).lowercase(Locale.ROOT).contains(qLower))
        }
    }

    val activeMangaSources = remember(s.code, deduplicatedMangaSources, enabledJarKeys, qLower) {
        deduplicatedMangaSources
            .filter { src ->
                src.key in enabledJarKeys &&
                    (qLower.isEmpty() || src.title.lowercase(Locale.ROOT).contains(qLower))
            }
            .sortedBy { it.title.lowercase(Locale.ROOT) }
    }

    val availableMangaSources = remember(s.code, deduplicatedMangaSources, enabledJarKeys, qLower, selectedLangs) {
        deduplicatedMangaSources
            .filter { src ->
                src.key !in enabledJarKeys &&
                    (selectedLangs.isEmpty() || normalizeLangCode(src.locale) in selectedLangs) &&
                    (qLower.isEmpty() || src.title.lowercase(Locale.ROOT).contains(qLower) ||
                        sourceLanguage(src.locale, s.code).lowercase(Locale.ROOT).contains(qLower))
            }
            .sortedWith(
                compareBy<ExternalMangaSource>(
                    { languageSortRank(normalizeLangCode(it.locale)) },
                    { it.title.lowercase(Locale.ROOT) }
                )
            )
    }

    val addons = remember(streamAddons, qLower) { visibleAddons(streamAddons, qLower) }
    val (activeStreamAddons, disabledStreamAddons) = remember(addons) {
        addons.partition { it.enabled }
    }

    val switchColors = tsumugiSwitchColors()

    val activeRepo = if (reading) activeRepoManga else activeRepoAnime
    val availableRepo = if (reading) availableRepoManga else availableRepoAnime
    val activeCount = activeRepo.size + if (reading) activeMangaSources.size else activeStreamAddons.size
    val availableCount = availableRepo.size + if (reading) availableMangaSources.size else disabledStreamAddons.size
    val activeByRepo = remember(activeRepo) { activeRepo.groupBy { it.repoId } }
    val availableByRepo = remember(availableRepo) { availableRepo.groupBy { it.repoId } }
    val repoIds = activeByRepo.keys + availableByRepo.keys
    var collapsed by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(listOf<String>()) }
    var more by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(listOf<String>()) }
    val searching = tabState.searching
    var menu by remember { mutableStateOf(false) }
    fun toggleAll(enabled: Boolean) {
        val repo = if (enabled) availableRepo else activeRepo
        container.externalRepoEngine.setExtensionsEnabled(repo.map { it.key }, enabled)
        if (reading) {
            val sources = if (enabled) availableMangaSources else activeMangaSources
            container.externalJarEngine.setManyEnabled(sources.map { it.key }, enabled)
        } else {
            val addons = if (enabled) disabledStreamAddons else activeStreamAddons
            scope.launch {
                addons.forEach { container.database.extensionDao().upsert(it.copy(enabled = enabled)) }
                if (addons.isNotEmpty()) container.catalogRepo.clearShelfCache()
            }
        }
    }
    com.tsumugi.app.platform.PlatformBackHandler(enabled = searching && !addDialogOpen && !showPacksSheet && !showLanguageSheet) {
        tabState.searching = false
        tabState.setQuery(activeTab, "")
    }
    Column(Modifier.fillMaxSize().background(palette.bg).navigationBarsPadding()) {
        TsumugiTopBar(title = s.sourcesTitle, onBack = onBack) {
            OrganicIconButton(
                icon = if (searching) Icons.Outlined.Close else Icons.Outlined.Search,
                contentDescription = if (searching) s.close else s.search,
                highlighted = searching,
                onClick = {
                    val next = !tabState.searching
                    tabState.searching = next
                    if (!next) tabState.setQuery(activeTab, "")
                }
            )
            Spacer(Modifier.width(8.dp))
            Box {
                OrganicIconButton(
                    icon = Icons.Outlined.MoreVert,
                    contentDescription = s.tools,
                    onClick = { menu = true }
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = palette.surfaceElevated) {
                    if (connectionCount > 0) DropdownMenuItem(text = { Text("$manageLabel ($connectionCount)", color = palette.label) },
                        onClick = { menu = false; showPacksSheet = true })
                    val choices = listOf(s.sourceList to Icons.AutoMirrored.Outlined.ViewList, s.sourceGrid to Icons.Outlined.GridView, s.sourceCards to Icons.Outlined.ViewAgenda)
                    choices.forEachIndexed { index, (label, icon) ->
                        val color = if (index == layout) palette.accent else palette.label
                        DropdownMenuItem(text = { Text(label, color = color) }, leadingIcon = { Icon(icon, null, tint = color) },
                            onClick = { menu = false; container.settingsStore.update { it.copy(sourceLayout = index) } })
                    }
                    if (availableCount > 0) DropdownMenuItem(text = { Text("${s.activateAll} ($availableCount)", color = palette.label) },
                        onClick = { menu = false; toggleAll(true) })
                    if (activeCount > 0) DropdownMenuItem(text = { Text("${s.disableAll} ($activeCount)", color = palette.destructive) },
                        onClick = { menu = false; toggleAll(false) })
                }
            }
            Spacer(Modifier.width(8.dp))
            OrganicIconButton(
                icon = Icons.Outlined.Add,
                contentDescription = s.addSourceTitle,
                accent = true,
                onClick = ::openAdd
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = TsumugiSpacing.screen, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SlidingSegmentedControl(
                options = listOf("MANGA" to readingGuide.tab, "STREAM" to videoGuide.tab),
                selected = activeTab,
                onSelect = { tabState.activeTab = it; refreshError = null },
                modifier = Modifier.weight(1f)
            )
            val langChipLabel = if (allLanguagesActive) languageShortCode("all")
            else selectedLangs.take(2).joinToString("·") { languageShortCode(it) }
            TsumugiFilterPill(
                label = langChipLabel,
                selected = !allLanguagesActive,
                softActive = true,
                icon = Icons.Outlined.Tune,
                onClick = { showLanguageSheet = true }
            )
        }
        AnimatedVisibility(
            visible = searching,
            enter = TsumugiMotion.PanelEnter,
            exit = TsumugiMotion.PanelExit
        ) {
            SearchBarField(
                value = searchQuery,
                onValueChange = { tabState.setQuery(activeTab, it) },
                placeholder = if (reading) s.searchMangaSourcePh else s.searchStreamSourcePh,
                modifier = Modifier.padding(horizontal = TsumugiSpacing.screen, vertical = 8.dp).fillMaxWidth()
            )
        }
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                TsumugiMotion.tabSwapSpec(forward = targetState == "STREAM")
            },
            label = "extensionsTabSwap",
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { tabKey ->
            val tabReading = tabKey == "MANGA"
            val tabQuery = tabState.queryFor(tabKey)
            val tabQLower = tabQuery.trim().lowercase(Locale.ROOT)
            val tabGuide = if (tabReading) readingGuide else videoGuide
            val tabExternalRepos = if (tabReading) repoMangaRepos else repoAnimeRepos
            val tabConnectionCount = tabExternalRepos.size + if (tabReading) jarPacks.size else 0
            val tabManageLabel = if (tabReading) s.packages else s.videoRepos

            val tabActiveRepo = remember(tabKey, s.code, repoMangaExts, repoAnimeExts, enabledRepoKeys, tabQLower) {
                val base = if (tabReading) repoMangaExts else repoAnimeExts
                base.filter { it.key in enabledRepoKeys && (tabQLower.isEmpty() || it.name.lowercase(Locale.ROOT).contains(tabQLower)) }
            }
            val tabAvailableRepo = remember(tabKey, s.code, repoMangaExts, repoAnimeExts, enabledRepoKeys, tabQLower, selectedLangs) {
                val base = if (tabReading) repoMangaExts else repoAnimeExts
                base.filter {
                    it.key !in enabledRepoKeys &&
                        (selectedLangs.isEmpty() || normalizeLangCode(it.lang) in selectedLangs) &&
                        (tabQLower.isEmpty() || it.name.lowercase(Locale.ROOT).contains(tabQLower) ||
                            sourceLanguage(it.lang, s.code).lowercase(Locale.ROOT).contains(tabQLower))
                }
            }
            val tabActiveManga = remember(tabKey, deduplicatedMangaSources, enabledJarKeys, tabQLower) {
                if (!tabReading) emptyList() else deduplicatedMangaSources
                    .filter { src -> src.key in enabledJarKeys && (tabQLower.isEmpty() || src.title.lowercase(Locale.ROOT).contains(tabQLower)) }
                    .sortedBy { it.title.lowercase(Locale.ROOT) }
            }
            val tabAvailableManga = remember(tabKey, s.code, deduplicatedMangaSources, enabledJarKeys, tabQLower, selectedLangs) {
                if (!tabReading) emptyList() else deduplicatedMangaSources
                    .filter { src ->
                        src.key !in enabledJarKeys &&
                            (selectedLangs.isEmpty() || normalizeLangCode(src.locale) in selectedLangs) &&
                            (tabQLower.isEmpty() || src.title.lowercase(Locale.ROOT).contains(tabQLower) ||
                                sourceLanguage(src.locale, s.code).lowercase(Locale.ROOT).contains(tabQLower))
                    }
                    .sortedWith(compareBy({ languageSortRank(normalizeLangCode(it.locale)) }, { it.title.lowercase(Locale.ROOT) }))
            }
            val tabAddons = remember(tabKey, streamAddons, tabQLower) {
                if (tabReading) emptyList() else visibleAddons(streamAddons, tabQLower)
            }
            val tabActiveAddonsCount = remember(tabAddons) { tabAddons.count { it.enabled } }
            val tabActiveByRepo = remember(tabActiveRepo) { tabActiveRepo.groupBy { it.repoId } }
            val tabAvailableByRepo = remember(tabAvailableRepo) { tabAvailableRepo.groupBy { it.repoId } }
            val tabRepoIds = tabActiveByRepo.keys + tabAvailableByRepo.keys
            val tabTotalCount = tabActiveRepo.size + tabAvailableRepo.size +
                if (tabReading) (tabActiveManga.size + tabAvailableManga.size) else tabAddons.size

            val listState = rememberRestorableLazyListState(tabState.listAnchorFor(tabKey), key = tabKey)
            val filterSig = "$tabQuery|${selectedLangs.sorted().joinToString(",")}|$hideNsfw|$layout"
            LaunchedEffect(tabKey, filterSig) {
                if (tabState.didFilterChange(tabKey, filterSig)) {
                    listState.scrollToItem(0)
                }
            }
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = TsumugiSpacing.screen, end = TsumugiSpacing.screen, top = 8.dp, bottom = 24.dp)) {
                if (!refreshError.isNullOrBlank()) item {
                    Text(refreshError.orEmpty(), color = palette.destructive, style = TsumugiType.caption,
                        modifier = Modifier.fillMaxWidth().clickable { refreshError = null }.padding(vertical = 12.dp))
                }
                fun heading(id: String, name: String, activeCount: Int, total: Int): Boolean {
                    val expanded = tabQLower.isNotEmpty() || id !in collapsed
                    item("heading:$id") {
                        Column {
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = tabQLower.isEmpty()) {
                                collapsed = if (expanded) collapsed + id else collapsed - id
                            }, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${name.uppercase()} · ${if (activeCount == total) "$total" else "$activeCount / $total"}",
                                    style = TsumugiType.overline,
                                    color = palette.labelSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                if (tabQLower.isEmpty()) Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    null, tint = palette.labelSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    return expanded
                }
                fun <T> rows(list: List<T>, prefix: String, keyOf: (T) -> String, cell: @Composable (T, Int) -> Unit) {
                    if (layout != 1) {
                        items(list, key = { "$prefix:${keyOf(it)}" }) { cell(it, layout) }
                    } else {
                        items(list.chunked(2), key = { "$prefix:${keyOf(it.first())}" }) { pair ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                pair.forEach { entry ->
                                    Box(Modifier.weight(1f)) { androidx.compose.runtime.key(keyOf(entry)) { cell(entry, if (pair.size == 1) 3 else layout) } }
                                }
                            }
                        }
                    }
                }
                fun <T> group(id: String, name: String, active: List<T>, available: List<T>,
                              keyOf: (T) -> String, content: @Composable (T, Boolean, Int) -> Unit) {
                    val total = active.size + available.size
                    if (total == 0) return
                    val expanded = heading(id, name, active.size, total)
                    val showAvailable = tabQLower.isNotEmpty() || id in more
                    if (!expanded) return
                    rows(active, id, keyOf) { entry, mode -> content(entry, true, mode) }
                    if (available.isNotEmpty() && tabQLower.isEmpty()) {
                        item("more:$id") {
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                                more = if (showAvailable) more - id else more + id
                            }, verticalAlignment = Alignment.CenterVertically) {
                                Text("${s.availableSection} · ${available.size}", color = palette.labelSecondary, style = TsumugiType.caption)
                                Icon(if (showAvailable) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    null, tint = palette.labelSecondary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    if (showAvailable) rows(available, id, keyOf) { entry, mode -> content(entry, false, mode) }
                }
                if (!tabReading) {
                    if (tabAddons.isNotEmpty() && heading("added", s.addedSources, tabActiveAddonsCount, tabAddons.size)) {
                        rows(tabAddons, "addon", { it.id }) { ext, mode ->
                            val enabled = ext.enabled
                            fun toggle(on: Boolean) {
                                scope.launch {
                                    container.database.extensionDao().upsert(ext.copy(enabled = on))
                                    container.catalogRepo.clearShelfCache()
                                }
                            }
                            SourceLine(ext.name, "", enabled, switchColors, logo = { StoredIcon(container, ext) },
                                layout = mode, onCopyLink = { copySourceLink(clipboardContext, ext.url, s.linkCopied) },
                                info = ext.name + ext.version?.let { " · v$it" }.orEmpty(), open = { if (enabled) onOpenExplorer(ext.id) else toggle(true) },
                                toggle = ::toggle, remove = {
                                    scope.launch {
                                        container.database.extensionDao().deleteById(ext.id)
                                        container.catalogRepo.clearShelfCache()
                                    }
                                })
                        }
                    }
                }
                for (repoId in tabRepoIds) {
                    val active = tabActiveByRepo[repoId].orEmpty()
                    val available = tabAvailableByRepo[repoId].orEmpty()
                    val repository = tabExternalRepos.firstOrNull { it.id == repoId }
                    val repoName = repository?.name
                        ?: (active.firstOrNull() ?: available.first()).repoName
                    group("repo:$repoId", repoName, active, available, { it.key }) { ext, enabled, mode ->
                        val busy = ext.key in loadingRepoKeys
                        val error = repoErrors[ext.key]
                        fun toggle(on: Boolean) {
                            container.externalRepoEngine.setExtensionEnabled(ext.key, on)
                            if (on) scope.launch { container.externalRepoEngine.preloadExtension(ext) }
                        }
                        SourceLine(ext.name, shortLanguage(ext.lang, s.code) +
                            (if (ext.nsfw) "  ·  18+" else ""), enabled, switchColors,
                            logo = { SourceIcon(ext.name, ext.iconUrl) },
                            layout = mode,
                            busy = busy, error = error, info = ext.name + " · v" + ext.version,
                            open = { if (enabled) onOpenExplorer("extrepo:${ext.key}") else toggle(true) },
                            toggle = ::toggle)
                    }
                }
                if (tabReading) {
                    for (pack in jarPacks) {
                        group("jar:${pack.id}", pack.name, tabActiveManga.filter { it.packId == pack.id },
                            tabAvailableManga.filter { it.packId == pack.id }, { it.key }) { src, enabled, mode ->
                            SourceLine(src.title, shortLanguage(src.locale, s.code), enabled, switchColors,
                                layout = mode, logo = { SourceIcon(src.title) }, info = src.title,
                                open = { onOpenExplorer(src.key) },
                                toggle = { container.externalJarEngine.setEnabled(src, it) })
                        }
                    }
                }
                if (tabConnectionCount > 0) item("repos") {
                    RepositoryLink(tabManageLabel, tabConnectionCount) { showPacksSheet = true }
                }
                if (tabTotalCount == 0) item {
                    if (tabQLower.isNotEmpty()) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(s.noResults, color = palette.label, style = TsumugiType.headline)
                            androidx.compose.material3.TextButton(onClick = { tabState.setQuery(tabKey, "") }) {
                                Text(s.clear, color = palette.accent)
                            }
                        }
                    } else {
                        QuietEmptyState(icon = Icons.Outlined.Extension, title = s.noActiveSources,
                            message = tabGuide.instruction, actionLabel = s.languagesTitle, onAction = { showLanguageSheet = true })
                    }
                }
            }
        }
    }

    if (showLanguageSheet) {
        val totalTabSources = languageStats.sumOf { it.second }
        val filteredTabSources = if (allLanguagesActive) totalTabSources else {
            languageStats.filter { it.first in selectedLangs }.sumOf { it.second }
        }
        ModalBottomSheet(
            onDismissRequest = { showLanguageSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.surface,
            contentColor = palette.label
        ) {
            val maxSheetHeight = 520.dp
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = TsumugiSpacing.sheet, vertical = 12.dp)
                    .heightIn(max = maxSheetHeight),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.languagesTitle, style = TsumugiType.headline, color = palette.label)
                        Text(
                            text = if (allLanguagesActive) {
                                "${s.sources} · $totalTabSources"
                            } else {
                                "${s.sources} · $filteredTabSources/$totalTabSources"
                            },
                            style = TsumugiType.caption,
                            color = palette.labelSecondary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.accentSoft)
                            .clickable { showLanguageSheet = false }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(s.markDone, style = TsumugiType.caption, color = palette.accent, maxLines = 1, softWrap = false)
                    }
                }

                // Quick presets row: Todos · PT-BR · EN · ES
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val presets = listOf(
                        s.catAll to emptyList(),
                        "PT + Multi" to listOf("pt", "all"),
                        "EN + Multi" to listOf("en", "all"),
                        "ES + Multi" to listOf("es", "all")
                    )
                    presets.forEach { (label, codes) ->
                        val active = if (codes.isEmpty()) allLanguagesActive else selectedLangs == codes.toSet()
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) palette.accent else palette.fill)
                                .clickable {
                                    container.settingsStore.update { it.copy(extensionLanguages = codes) }
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = label,
                                style = TsumugiType.caption,
                                color = if (active) palette.accentText else palette.label,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // NSFW toggle row right inside the filter sheet
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.bg)
                        .clickable {
                            container.settingsStore.update { it.copy(hideNsfwExtensions = !it.hideNsfwExtensions) }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.hideAdult, style = TsumugiType.bodyMedium, color = palette.label)
                        Text(
                            text = s.hideHint,
                            style = TsumugiType.caption,
                            color = palette.labelSecondary
                        )
                    }
                    Switch(
                        checked = hideNsfw,
                        onCheckedChange = { on ->
                            container.settingsStore.update { it.copy(hideNsfwExtensions = on) }
                        },
                        colors = switchColors
                    )
                }

                // Clean tonal language list with crisp circular check indicators
                if (languageStats.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (hideNsfw && hiddenNsfwCount > 0) {
                                s.hideHint
                            } else {
                                s.noResults
                            },
                            style = TsumugiType.caption,
                            color = palette.labelSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(languageStats, key = { it.first }) { (code, count) ->
                            val isSelected = !allLanguagesActive && code in matchingSelectedLangs
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(if (isSelected) palette.accentSoft else palette.bg)
                                    .clickable {
                                        val next = if (allLanguagesActive) {
                                            mutableSetOf(code)
                                        } else {
                                            val cur = matchingSelectedLangs.toMutableSet()
                                            if (code in cur) cur.remove(code) else cur.add(code)
                                            cur
                                        }
                                        container.settingsStore.update { it.copy(extensionLanguages = next.toList()) }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSelected) palette.accent else palette.fill)
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = languageShortCode(code),
                                        style = TsumugiType.micro,
                                        color = if (isSelected) palette.accentText else palette.labelSecondary,
                                        maxLines = 1
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sourceLanguage(code, s.code), style = TsumugiType.bodyMedium, color = palette.label)
                                    Text(
                                        text = "${s.sources} · $count",
                                        style = TsumugiType.caption,
                                        color = palette.labelTertiary
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) palette.accent else palette.fill),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = null,
                                            tint = palette.accentText,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    // -------------------------------------------------------------------------
    // Manage .jar Packs & External Repositories Sheet (opened from TOP card)
    // -------------------------------------------------------------------------
    if (showPacksSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPacksSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(manageLabel, style = TsumugiType.headline, color = palette.label)
                        Text(
                            text = s.refreshHint,
                            style = TsumugiType.caption,
                            color = palette.labelSecondary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.accentSoft)
                            .clickable {
                                showPacksSheet = false
                                openAdd()
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "+ " + s.add,
                            style = TsumugiType.caption,
                            color = palette.accent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (reading && jarPacks.isNotEmpty()) {
                    GroupedCard {
                        jarPacks.forEachIndexed { idx, pack ->
                            if (idx > 0) GroupedDivider()
                            val count = loadedPackCounts[pack.id] ?: 0
                            val isBusy = busyPackId == pack.id
                            GroupedRow(
                                title = pack.name,
                                leading = { StoredIcon(container, pack) },
                                subtitle = if (count > 0) ".jar · ${s.sources} · $count" else ".jar · ${s.refresh}",
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(modifier = Modifier.size(40.dp), onClick = { copySourceLink(clipboardContext, pack.url, s.linkCopied) }) {
                                            Icon(Icons.Outlined.ContentCopy, s.copyLink, tint = palette.labelSecondary, modifier = Modifier.size(20.dp))
                                        }
                                        if (isBusy) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.accent)
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.Refresh,
                                                contentDescription = s.refresh,
                                                tint = palette.labelSecondary,
                                                modifier = Modifier.size(40.dp).clip(CircleShape).clickable {
                                                    refreshError = null
                                                    busyPackId = pack.id
                                                    scope.launch {
                                                        runCatching {
                                                            container.externalJarEngine.downloadAndLoadPack(pack)
                                                        }.onFailure { err ->
                                                            refreshError = err.message ?: s.loadError
                                                        }
                                                        busyPackId = null
                                                    }
                                                }.padding(10.dp)
                                            )
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = s.remove,
                                                tint = palette.destructive,
                                                modifier = Modifier.size(40.dp).clip(CircleShape).clickable {
                                                    container.externalJarEngine.removePack(pack.id)
                                                    scope.launch {
                                                        container.database.extensionDao().deleteById(pack.id)
                                                    }
                                                    if (connectionCount <= 1) showPacksSheet = false
                                                }.padding(10.dp)
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                if (allExternalRepos.isNotEmpty()) {
                    GroupedCard {
                        allExternalRepos.forEachIndexed { idx, repo ->
                            if (idx > 0) GroupedDivider()
                            val count = container.externalRepoEngine.getRepoExtensionCount(repo.id)
                            val isBusy = busyPackId == repo.id
                            val kindTag = guide.tab
                            GroupedRow(
                                title = repo.name,
                                leading = { StoredIcon(container, repo) },
                                subtitle = "$kindTag · ${if (count > 0) "$count fontes" else repo.url.removePrefix("https://").take(45)}",
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(modifier = Modifier.size(40.dp), onClick = { copySourceLink(clipboardContext, repo.url, s.linkCopied) }) {
                                            Icon(Icons.Outlined.ContentCopy, s.copyLink, tint = palette.labelSecondary, modifier = Modifier.size(20.dp))
                                        }
                                        if (isBusy) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.accent)
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.Refresh,
                                                contentDescription = s.refresh,
                                                tint = palette.labelSecondary,
                                                modifier = Modifier.size(40.dp).clip(CircleShape).clickable {
                                                    refreshError = null
                                                    busyPackId = repo.id
                                                    scope.launch {
                                                        runCatching {
                                                            container.externalRepoEngine.refreshRepo(repo)
                                                        }.onFailure { err ->
                                                            refreshError = err.message ?: s.loadError
                                                        }
                                                        busyPackId = null
                                                    }
                                                }.padding(10.dp)
                                            )
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = s.remove,
                                                tint = palette.destructive,
                                                modifier = Modifier.size(40.dp).clip(CircleShape).clickable {
                                                    container.externalRepoEngine.removeRepo(repo.id)
                                                    scope.launch {
                                                        container.database.extensionDao().deleteById(repo.id)
                                                    }
                                                    if (connectionCount <= 1) showPacksSheet = false
                                                }.padding(10.dp)
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    // -------------------------------------------------------------------------
    // The selected tab determines the instructions. Detection still uses the submitted URL.
    if (addDialogOpen) {
        ModalBottomSheet(
            onDismissRequest = { if (!detecting) closeImport() },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.surface,
            contentColor = palette.label
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
                    .verticalScroll(rememberScrollState()).padding(horizontal = TsumugiSpacing.sheet, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(guide.add, style = TsumugiType.headline, color = palette.label)
                val request = preview
                if (request != null) {
                    Text(request.origin, style = TsumugiType.bodyMedium, color = palette.accent)
                    val path = request.url.substringBefore("?").substringAfter("://").substringAfter('/')
                    val source = if (request.origin == "raw.githubusercontent.com" || request.origin == "github.com")
                        path.split('/').take(2).joinToString("/") else path.substringAfterLast('/')
                    Text(source, style = TsumugiType.caption, color = palette.labelSecondary)
                } else {
                    Text(guide.instruction, style = TsumugiType.body, color = palette.labelSecondary)
                    TsumugiTextField(
                        value = inputUrl,
                        onValueChange = { if (!detecting) { inputUrl = it; errorMsg = null } },
                        label = s.sourceLinkLabel,
                        placeholder = guide.placeholder
                    )
                    TsumugiTextField(
                        value = inputName,
                        onValueChange = { if (!detecting) inputName = it },
                        label = s.optionalNameLabel,
                        placeholder = if (pt) "Usar o nome da fonte" else s.autoDetected
                    )
                    SourceHelp(guide, s.linksHelp)
                }
                Text(s.sourceNotice, style = TsumugiType.caption, color = palette.labelSecondary)
                if (!errorMsg.isNullOrBlank()) {
                    Text(errorMsg!!, style = TsumugiType.caption, color = palette.destructive)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(if (!detecting && inputUrl.isNotBlank()) palette.accent else palette.fill)
                        .clickable(enabled = !detecting && inputUrl.isNotBlank()) {
                            detecting = true
                            errorMsg = null
                            scope.launch {
                                try {
                                    val result = container.apkExtensions.detectAndBuild(inputUrl.trim(), inputName.trim())
                                    if (request != null) {
                                        when (result) {
                                            is DetectedUrlResult.SingleExtension -> require(
                                                if (request.repository) result.entity.kind in setOf(ExtensionKind.MIHON_REPO, ExtensionKind.ANIKKU_REPO)
                                                else result.entity.kind == ExtensionKind.STREMIO
                                            )
                                            is DetectedUrlResult.MultiExtensions -> require(request.allowProviders)
                                        }
                                    }
                                    when (result) {
                                        is DetectedUrlResult.SingleExtension -> {
                                            when (result.entity.kind) {
                                                ExtensionKind.PARSER_JAR -> {
                                                    container.externalJarEngine.downloadAndLoadPack(result.entity)
                                                    container.database.extensionDao().upsert(result.entity)
                                                    tabState.activeTab = "MANGA"
                                                }
                                                ExtensionKind.ANIKKU_REPO, ExtensionKind.MIHON_REPO -> {
                                                    container.externalRepoEngine.refreshRepo(result.entity)
                                                    container.database.extensionDao().upsert(result.entity)
                                                    tabState.activeTab = if (result.entity.kind == ExtensionKind.ANIKKU_REPO) "STREAM" else "MANGA"
                                                }
                                                else -> {
                                                    container.database.extensionDao().upsert(result.entity)
                                                    container.catalogRepo.clearShelfCache()
                                                    tabState.activeTab = "STREAM"
                                                }
                                            }
                                        }
                                        is DetectedUrlResult.MultiExtensions -> {
                                            result.entities.forEach {
                                                container.database.extensionDao().upsert(it)
                                            }
                                            tabState.activeTab = "STREAM"
                                        }
                                    }
                                    tabState.setQuery(tabState.activeTab, "")
                                    inputUrl = ""
                                    inputName = ""
                                    closeImport()
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    errorMsg = when (e) {
                                        is java.net.UnknownHostException, is java.net.SocketTimeoutException ->
                                            s.networkFailure
                                        else -> s.invalidLink
                                    }
                                } finally {
                                    detecting = false
                                }
                            }
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (detecting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.accentText)
                    } else {
                        Text(
                            text = s.addSourceTitle,
                            style = TsumugiType.subheadMedium,
                            color = if (inputUrl.isNotBlank()) palette.accentText else palette.labelTertiary
                        )
                    }
                }
                if (request != null) androidx.compose.material3.TextButton(
                    enabled = !detecting, onClick = { closeImport() }, modifier = Modifier.fillMaxWidth()
                ) { Text(s.cancel, color = palette.labelSecondary) }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun RepositoryLink(title: String, count: Int, open: () -> Unit) {
    val palette = LocalTsumugiPalette.current
    Row(Modifier.fillMaxWidth().clickable(onClick = open).padding(vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.width(36.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Inventory2, null, tint = palette.accent, modifier = Modifier.size(21.dp))
        }
        Text(title, style = TsumugiType.subheadMedium, color = palette.label, modifier = Modifier.weight(1f))
        Text(count.toString(), color = palette.labelSecondary, style = TsumugiType.caption)
        Icon(Icons.Outlined.ChevronRight, null, tint = palette.labelSecondary)
    }
}

@Composable
private fun SourceLine(
    title: String, detail: String, enabled: Boolean, colors: androidx.compose.material3.SwitchColors,
    logo: @Composable () -> Unit, info: String, open: () -> Unit, toggle: (Boolean) -> Unit,
    layout: Int,
    onCopyLink: (() -> Unit)? = null,
    busy: Boolean = false, error: String? = null, remove: (() -> Unit)? = null
) {
    val p = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    var menu by remember { mutableStateOf(false) }
    @Composable fun details() {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(sourceDisplayName(title), style = if (layout == 1) TsumugiType.subheadMedium else TsumugiType.bodyMedium, color = p.label)
            if (detail.isNotBlank()) Text(detail, style = TsumugiType.caption, color = p.labelSecondary)
            if (!error.isNullOrBlank()) Text(error, style = TsumugiType.caption, color = p.destructive)
        }
    }
    @Composable fun control() {
        if (busy) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.size(22.dp), color = p.accent, strokeWidth = 2.dp)
        } else Switch(checked = enabled, onCheckedChange = toggle, colors = colors)
    }
    @Composable fun actions() {
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, s.tools, tint = p.labelSecondary) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = p.surface) {
                Text(sourceDisplayName(info), modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), style = TsumugiType.caption, color = p.labelSecondary)
                if (enabled && !busy) DropdownMenuItem(text = { Text(s.explore, color = p.label) }, onClick = { menu = false; open() })
                if (onCopyLink != null) DropdownMenuItem(text = { Text(s.copyLink, color = p.label) },
                    onClick = { menu = false; onCopyLink() })
                if (remove != null) DropdownMenuItem(text = { Text(s.remove, color = p.destructive) },
                    onClick = { menu = false; remove() })
            }
        }
    }
    val base = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
    val surface = (if (layout == 0) base else base.background(p.surface))
        .clickable(enabled = !busy, onClick = open)
    if (layout == 1) {
        Column(surface.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 6.dp)) {
            Row(Modifier.fillMaxWidth().padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                logo()
                Spacer(Modifier.weight(1f))
                control()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { details() }
                actions()
            }
        }
    } else {
        val card = layout == 2
        Row(surface.heightIn(min = if (card) 74.dp else 60.dp)
            .padding(start = if (layout == 0) 0.dp else 14.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            logo()
            Box(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)) { details() }
            control()
            actions()
        }
        if (card) Spacer(Modifier.height(8.dp))
    }
}

private fun copySourceLink(context: android.content.Context, url: String, copied: String) {
    com.tsumugi.app.platform.platformCopyToClipboard(context, "Tsumugi", url)
    if (android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(context, copied, android.widget.Toast.LENGTH_SHORT).show()
}

@Composable
private fun StoredIcon(container: TsumugiContainer, source: com.tsumugi.app.data.local.ExtensionEntity) {
    val logo by androidx.compose.runtime.produceState<String?>(null, source) {
        value = container.externalRepoEngine.sourceIcons.lookup(source)
    }
    SourceIcon(source.name, logo)
}

@Composable
private fun SourceIcon(name: String, url: String? = null) {
    val palette = LocalTsumugiPalette.current
    val platformContext = coil3.compose.LocalPlatformContext.current
    val request = remember(url) {
        url?.takeIf { it.startsWith("https://", true) }?.let {
            coil3.request.ImageRequest.Builder(platformContext).data(it).size(112).build()
        }
    }
    val painter = request?.let { coil3.compose.rememberAsyncImagePainter(it) }
    val painterState = painter?.state?.collectAsState()?.value
    Box(Modifier.size(36.dp),
        contentAlignment = Alignment.Center) {
        if (painter != null && painterState !is coil3.compose.AsyncImagePainter.State.Error) {
            androidx.compose.foundation.Image(painter, null, modifier = Modifier.size(36.dp))
        }
        if (painterState !is coil3.compose.AsyncImagePainter.State.Success) {
            val initial = name.firstOrNull { it.isLetterOrDigit() }
            if (initial != null) Text(initial.uppercase(), color = palette.accent, style = TsumugiType.bodyMedium)
            else Icon(Icons.Outlined.Extension, null, tint = palette.accent, modifier = Modifier.size(19.dp))
        }
    }
}

private val providerTag = Regex("""(?i)(?:\[\s*aniyomi\s*]|\(\s*aniyomi\s*\)|\baniyomi\b)""")

internal fun sourceDisplayName(raw: String): String {
    if (!providerTag.containsMatchIn(raw)) return raw
    val name = raw.replace(providerTag, "").trim { it.isWhitespace() || it in ":/-–—·|" }
    return name.ifBlank { raw }
}

private fun shortLanguage(raw: String, language: String): String {
    val tag = raw.trim().replace("_", "-").uppercase(Locale.ROOT)
    return if (tag in listOf("", "MULTI", "ALL")) sourceLanguage(raw, language) else tag
}

internal fun visibleAddons(addons: List<ExtensionEntity>, query: String) =
    listOf(ExtensionKind.STREMIO, ExtensionKind.NUVIO_JS).flatMap { kind ->
        addons.filter { it.kind == kind && it.name.contains(query, ignoreCase = true) }
            .sortedWith(compareBy<ExtensionEntity> { it.addedAt }.thenBy { it.id })
    }
