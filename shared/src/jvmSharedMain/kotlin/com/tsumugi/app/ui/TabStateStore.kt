package com.tsumugi.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import com.tsumugi.app.data.model.CatalogShelf
import com.tsumugi.app.data.model.MediaTabs
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Pure value holder for list/grid scroll position so state survives leaving composition
 * without retaining Compose layout nodes or clashing during overlapping transitions.
 */
data class ScrollAnchor(
    var index: Int = 0,
    var offset: Int = 0
) {
    fun update(index: Int, offset: Int) {
        this.index = index.coerceAtLeast(0)
        this.offset = offset.coerceAtLeast(0)
    }

    fun reset() {
        index = 0
        offset = 0
    }
}

data class PixelScrollAnchor(
    var value: Int = 0
)

@Composable
fun rememberRestorableLazyListState(
    anchor: ScrollAnchor,
    key: Any = Unit
): LazyListState {
    val state = remember(anchor, key) {
        LazyListState(
            firstVisibleItemIndex = anchor.index,
            firstVisibleItemScrollOffset = anchor.offset
        )
    }
    LaunchedEffect(state, anchor) {
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (idx, off) -> anchor.update(idx, off) }
    }
    DisposableEffect(state, anchor) {
        onDispose {
            anchor.update(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
        }
    }
    return state
}

@Composable
fun rememberRestorableLazyGridState(
    anchor: ScrollAnchor,
    key: Any = Unit
): LazyGridState {
    val state = remember(anchor, key) {
        LazyGridState(
            firstVisibleItemIndex = anchor.index,
            firstVisibleItemScrollOffset = anchor.offset
        )
    }
    LaunchedEffect(state, anchor) {
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (idx, off) -> anchor.update(idx, off) }
    }
    DisposableEffect(state, anchor) {
        onDispose {
            anchor.update(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset)
        }
    }
    return state
}

@Composable
fun rememberRestorableScrollState(
    anchor: PixelScrollAnchor,
    key: Any = Unit
): ScrollState {
    val state = remember(anchor, key) { ScrollState(initial = anchor.value.coerceAtLeast(0)) }
    LaunchedEffect(state, anchor) {
        snapshotFlow { state.value }
            .distinctUntilChanged()
            .collect { v -> anchor.value = v.coerceAtLeast(0) }
    }
    DisposableEffect(state, anchor) {
        onDispose {
            anchor.value = state.value.coerceAtLeast(0)
        }
    }
    return state
}

class NowTabState {
    val listAnchor = ScrollAnchor()
    var booksShelfOffset by mutableFloatStateOf(0f)
    var videosShelfOffset by mutableFloatStateOf(0f)
    var lastAccentColor by mutableStateOf<Color?>(null)
}

class LibraryTabState {
    var tab by mutableStateOf(MediaTabs.ALL)
    var selectedCategoryId by mutableStateOf<Long?>(null)
    var filterDownloaded by mutableStateOf(false)
    var filterUnread by mutableStateOf(false)
    var filterStarted by mutableStateOf(false)
    var filterCompleted by mutableStateOf(false)
    var query by mutableStateOf("")
    var reorderMode by mutableStateOf(false)
    var organizeTabOrdinal by mutableIntStateOf(0)
    val categoryStripScroll = PixelScrollAnchor()
    val stackExpanded = mutableStateMapOf<String, Boolean>()

    private val listAnchors = mutableMapOf<String, ScrollAnchor>()
    private val pagerPages = mutableMapOf<String, Int>()
    private val pagerMemberships = mutableMapOf<String, String>()

    fun listAnchorFor(tabKey: String): ScrollAnchor =
        listAnchors.getOrPut(tabKey) { ScrollAnchor() }

    fun pagerPageFor(tabKey: String): Int = pagerPages[tabKey] ?: 0

    fun setPagerPage(tabKey: String, page: Int) {
        pagerPages[tabKey] = page.coerceAtLeast(0)
    }

    /**
     * Returns true only when the layout/membership signature genuinely changed from a previous
     * value, preventing re-entry from resetting the current page back to 0.
     */
    fun didPagerSignatureChange(tabKey: String, signature: String): Boolean {
        val prev = pagerMemberships[tabKey]
        pagerMemberships[tabKey] = signature
        return prev != null && prev != signature
    }

    fun clearAllFilters() {
        query = ""
        selectedCategoryId = null
        tab = MediaTabs.ALL
        clearSheetFilters()
    }

    fun clearSheetFilters() {
        filterDownloaded = false
        filterUnread = false
        filterStarted = false
        filterCompleted = false
    }
}

class DiscoverTabState {
    var category by mutableStateOf(MediaTabs.ALL)
    val shelvesByCategory = mutableStateMapOf<String, List<CatalogShelf>>()
    var lastSignature: String? = null

    private val listAnchors = mutableMapOf<String, ScrollAnchor>()
    private val rowAnchors = mutableMapOf<String, ScrollAnchor>()

    fun listAnchorFor(categoryKey: String): ScrollAnchor =
        listAnchors.getOrPut(categoryKey) { ScrollAnchor() }

    fun rowAnchorFor(shelfKey: String): ScrollAnchor =
        rowAnchors.getOrPut(shelfKey) { ScrollAnchor() }

    /**
     * Clears cached shelves only when settings/extensions actually changed from a prior
     * known signature, not when re-entering the Discover tab.
     */
    fun syncSignature(signature: String): Boolean {
        val prev = lastSignature
        lastSignature = signature
        if (prev != null && prev != signature) {
            shelvesByCategory.clear()
            return true
        }
        return false
    }
}

class ExtensionsTabState {
    var activeTab by mutableStateOf("MANGA")
    var searching by mutableStateOf(false)
    val searchQueryByTab = mutableStateMapOf<String, String>()

    private val listAnchors = mutableMapOf<String, ScrollAnchor>()
    private val lastFilterSignature = mutableMapOf<String, String>()

    fun queryFor(tabKey: String): String = searchQueryByTab[tabKey].orEmpty()

    fun setQuery(tabKey: String, query: String) {
        searchQueryByTab[tabKey] = query
    }

    fun listAnchorFor(tabKey: String): ScrollAnchor =
        listAnchors.getOrPut(tabKey) { ScrollAnchor() }

    fun didFilterChange(tabKey: String, signature: String): Boolean {
        val prev = lastFilterSignature[tabKey]
        lastFilterSignature[tabKey] = signature
        return prev != null && prev != signature
    }
}

class UpdatesTabState {
    val listAnchor = ScrollAnchor()
    var filterKey by mutableStateOf(MediaTabs.ALL)
    var searching by mutableStateOf(false)
    var query by mutableStateOf("")
}

class HistoryTabState {
    val listAnchor = ScrollAnchor()
    var filterKey by mutableStateOf(MediaTabs.ALL)
    var searching by mutableStateOf(false)
    var query by mutableStateOf("")
}

class TabStateStore {
    val now = NowTabState()
    val library = LibraryTabState()
    val updates = UpdatesTabState()
    val history = HistoryTabState()
    val discover = DiscoverTabState()
    val extensions = ExtensionsTabState()
}
