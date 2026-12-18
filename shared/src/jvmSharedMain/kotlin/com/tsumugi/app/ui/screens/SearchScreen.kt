package com.tsumugi.app.ui.screens

import com.tsumugi.app.data.local.CoverFiles
import com.tsumugi.app.platform.PlatformBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import com.tsumugi.app.data.model.CatalogItem
import com.tsumugi.app.data.model.ExtensionKind
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.ui.components.TsumugiTopBar
import com.tsumugi.app.ui.components.PosterTile
import com.tsumugi.app.ui.components.QuietEmptyState
import com.tsumugi.app.ui.components.SearchBarField
import com.tsumugi.app.ui.components.SlidingSegmentedControl
import com.tsumugi.app.ui.theme.TsumugiRadius
import com.tsumugi.app.ui.theme.TsumugiType
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.LocalTsumugiStrings
import java.util.Locale


internal data class SearchTarget(
    val id: String,
    val title: String,
    val subtitle: String,
    val mediaType: MediaType,
    val fetchProgressive: suspend (query: String, onItemVerified: suspend (CatalogItem) -> Unit) -> List<CatalogItem>
)


@Composable
fun SearchScreen(
    container: TsumugiContainer,
    onBack: () -> Unit,
    onOpenDetails: (MediaType, String) -> Unit
) {
    val s = LocalTsumugiStrings.current

    val settings by container.settingsStore.settings.collectAsState()
    val hideNsfw = settings.hideNsfwExtensions
    val extensionsOrNull by container.extensionsState.collectAsState()
    val extensions = extensionsOrNull.orEmpty()
    val enabledJarKeys by container.externalJarEngine.enabledKeys.collectAsState()
    val availableJarSources by container.externalJarEngine.availableSources.collectAsState()
    val enabledRepoKeys by container.externalRepoEngine.enabledKeys.collectAsState()
    val availableRepoExts by container.externalRepoEngine.availableExtensions.collectAsState()

    val activeStreamExtensions = remember(extensions) {
        extensions.filter {
            it.enabled && (it.kind == ExtensionKind.STREMIO || it.kind == ExtensionKind.NUVIO_JS)
        }
    }

    // Restore persisted search query, tab, and results when returning from DetailsScreen!
    val saved = container.searchSession
    var query by remember { mutableStateOf(saved.query) }
    var scopeFilter by remember { mutableStateOf(saved.scopeFilter) }


    fun handleExitToHome() {
        container.searchSession.clear()
        container.searchMemory.filters = emptyMap()
        onBack()
    }

    PlatformBackHandler { handleExitToHome() }

    val targets = remember(scopeFilter, hideNsfw, enabledJarKeys, availableJarSources, enabledRepoKeys, availableRepoExts, activeStreamExtensions, s) {
        buildList {
            if (scopeFilter == "ALL" || scopeFilter == "MOVIE") {
                add(
                    SearchTarget(
                        id = "cinemeta-movie",
                        title = s.catMovies,
                        subtitle = if (activeStreamExtensions.isNotEmpty()) "IMDb · ${s.sources}" else "IMDb",
                        mediaType = MediaType.VIDEO,
                        fetchProgressive = { q, _ ->
                            container.catalogRepo.fetchCinemetaCatalog("movie", q)
                        }
                    )
                )
            }
            if (scopeFilter == "ALL" || scopeFilter == "SERIES") {
                add(
                    SearchTarget(
                        id = "cinemeta-series",
                        title = s.catSeries,
                        subtitle = if (activeStreamExtensions.isNotEmpty()) "IMDb · ${s.sources}" else "IMDb",
                        mediaType = MediaType.VIDEO,
                        fetchProgressive = { q, _ ->
                            container.catalogRepo.fetchCinemetaCatalog("series", q)
                        }
                    )
                )
            }
            if (scopeFilter == "ALL" || scopeFilter == "ANIME") {
                val enabledRepoAnime = container.externalRepoEngine.getEnabledAnimeExtensions(hideNsfw = hideNsfw)
                enabledRepoAnime.forEach { ext ->
                    val lang = ext.lang.ifBlank { "Multi" }.uppercase(Locale.ROOT)
                    add(
                        SearchTarget(
                            id = "ext-anime-${ext.key}",
                            title = ext.name,
                            subtitle = "${ext.repoName} · $lang",
                            mediaType = MediaType.VIDEO,
                            fetchProgressive = { q, _ ->
                                container.externalRepoEngine.browseAnime(ext, page = 1, query = q)
                            }
                        )
                    )
                }
                add(
                    SearchTarget(
                        id = "anilist-anime",
                        title = s.catAnime,
                        subtitle = when {
                            enabledRepoAnime.isNotEmpty() -> "AniList · ${s.sources}"
                            activeStreamExtensions.isNotEmpty() -> "AniList · ${s.sources}"
                            else -> "AniList"
                        },
                        mediaType = MediaType.VIDEO,
                        fetchProgressive = { q, _ ->
                            container.catalogRepo.fetchAniListCatalog("ANIME", q)
                        }
                    )
                )
            }
            if (scopeFilter != "MANGA") {
                activeStreamExtensions.filter { it.kind == ExtensionKind.STREMIO }.forEach { addon ->
                    add(SearchTarget("addon-${addon.id}-$scopeFilter", addon.name, "Stremio", MediaType.VIDEO) { q, _ ->
                        container.catalogRepo.searchAddon(container.stremioService, addon, q, scopeFilter)
                    })
                }
            }
            if (scopeFilter == "ALL" || scopeFilter == "MANGA") {
                val enabledManga = container.externalJarEngine.getEnabledSources()
                    .filter { !hideNsfw || it.contentType != org.koitharu.kotatsu.parsers.model.ContentType.HENTAI }
                enabledManga.forEach { src ->
                    val lang = if (src.locale.isBlank()) "Multi" else src.locale.uppercase(Locale.ROOT)
                    add(
                        SearchTarget(
                            id = "extjar-${src.key}",
                            title = src.title,
                            subtitle = "${src.packName} · $lang",
                            mediaType = MediaType.MANGA,
                            fetchProgressive = { q, _ ->
                                container.externalJarEngine.searchSource(src, q)
                            }
                        )
                    )
                }
                val enabledRepoManga = container.externalRepoEngine.getEnabledMangaExtensions(hideNsfw = hideNsfw)
                enabledRepoManga.forEach { ext ->
                    val lang = ext.lang.ifBlank { "Multi" }.uppercase(Locale.ROOT)
                    add(
                        SearchTarget(
                            id = "ext-manga-${ext.key}",
                            title = ext.name,
                            subtitle = "${ext.repoName} · $lang",
                            mediaType = MediaType.MANGA,
                            fetchProgressive = { q, _ ->
                                container.externalRepoEngine.browseManga(ext, page = 1, query = q)
                            }
                        )
                    )
                }
                run {
                    add(
                        SearchTarget(
                            id = "anilist-manga",
                            title = s.catManga,
                            subtitle = "AniList",
                            mediaType = MediaType.MANGA,
                            fetchProgressive = { q, _ ->
                                container.catalogRepo.fetchAniListCatalog("MANGA", q)
                            }
                        )
                    )
                }
            }
        }
    }

    Discovery(container,query,{ query=it; saved.query=it },scopeFilter,{ scopeFilter=it; saved.scopeFilter=it },targets,::handleExitToHome,onOpenDetails)
}
