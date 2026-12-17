package com.tsumugi.app.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.tsumugi.app.data.local.*
import com.tsumugi.app.data.model.*
import com.tsumugi.app.ui.theme.*

internal data class FavoriteTab(val key: String, val title: String, val ids: Set<String>)

internal fun LibraryEntity.mediaKey() = when {
    type == MediaType.MANGA -> MediaTabs.MANGA
    subtype == VideoSubtype.ANIME -> MediaTabs.ANIME
    subtype == VideoSubtype.SERIES -> MediaTabs.SERIES
    else -> MediaTabs.MOVIE
}

internal fun showFavoriteTabs(tabs: List<FavoriteTab>, prefs: AppSettings): Boolean =
    tabs.size > 1 || (tabs.size == 1 && prefs.libraryShowCategoryTabs &&
        (tabs.first().key != "favorites" || prefs.libraryShowDefaultTab))

internal fun favoriteTabs(
    library: List<LibraryEntity>, categories: List<CategoryEntity>, links: Map<Long, Set<String>>,
    progress: Map<String, ProgressEntity>, prefs: AppSettings, s: TsumugiStrings
): List<FavoriteTab> = buildList {
    val all = library.mapTo(hashSetOf()) { it.id }
    val enabled = prefs.favoriteExtraTabs
    val showDefault = prefs.libraryShowCategoryTabs && prefs.libraryShowDefaultTab
    fun addTab(key: String, name: String, ids: Set<String>) {
        if (!prefs.hideEmptyFavorites || ids.isNotEmpty()) add(FavoriteTab(key, name, ids))
    }
    if (MediaTabs.ALL in enabled) addTab(MediaTabs.ALL, s.catAll, all)
    if (prefs.libraryShowCategoryTabs && categories.isNotEmpty()) {
        val firstCategory = size
        val unfiled = all.toMutableSet()
        for (category in categories) {
            val ids = links[category.id].orEmpty().intersect(all)
            unfiled.removeAll(ids)
            addTab("cat:" + category.id, category.name, ids)
        }
        if (showDefault && unfiled.isNotEmpty()) add(firstCategory, FavoriteTab("unfiled", s.sortDefault, unfiled))
    } else if (MediaTabs.ALL !in enabled && (!prefs.libraryShowCategoryTabs || showDefault)) {
        addTab("favorites", if (showDefault) s.sortDefault else s.favorites, all)
    }

    for (key in MediaTabs.ALL_TABS.drop(1)) if (key in enabled) {
        addTab(key, s.tabLabel(key), library.filter { it.mediaKey() == key }.mapTo(hashSetOf()) { it.id })
    }
    if (isEmpty()) add(FavoriteTab("favorites", if (showDefault) s.sortDefault else s.favorites, all))
}

internal fun AppSettings.layoutFor(key: String): FavoriteLayout = favoriteLayouts[key] ?:
    FavoriteLayout(sort = librarySortBy, ascending = librarySortAscending,
        order = libraryManualOrder, mode = libraryViewMode, rows = libraryRows)

@Composable
internal fun FavoriteTabs(tabs: List<FavoriteTab>, index: Int, counts: Boolean, select: (Int) -> Unit) {
    val p = LocalTsumugiPalette.current
    val state = rememberLazyListState()
    LaunchedEffect(index, tabs) {
        val info = state.layoutInfo
        val visible = info.visibleItemsInfo.find { it.index == index }
        if (visible == null || visible.offset < 0 || visible.offset + visible.size > info.viewportEndOffset)
            state.animateScrollToItem(index)
    }
    LazyRow(Modifier.fillMaxWidth(), state = state) {
        items(tabs.size, key = { tabs[it].key }) { i ->
            val tab = tabs[i]
            val active = i == index
            Column(Modifier.selectable(active, role = Role.Tab) { select(i) }
                .padding(horizontal = 16.dp).width(IntrinsicSize.Max)) {
                Row(Modifier.heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tab.title, color = if (active) p.accent else p.labelSecondary,
                        style = TsumugiType.subheadMedium)
                    if (counts) Text(tab.ids.size.toString(), Modifier.padding(start = 6.dp),
                        style = TsumugiType.caption, color = p.labelSecondary)
                }
                Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape)
                    .background(if (active) p.accent else Color.Transparent))
            }
        }
    }
}
