package com.tsumugi.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import com.tsumugi.app.platform.LocalAppContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.local.CoverFiles
import com.tsumugi.app.data.local.HistoryEntity
import com.tsumugi.app.data.local.LibraryEntity
import com.tsumugi.app.data.local.UpdateEntity
import com.tsumugi.app.data.model.MediaTabs
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.model.VideoSubtype
import com.tsumugi.app.data.workers.LibraryUpdateManager
import com.tsumugi.app.ui.components.GroupedDivider
import com.tsumugi.app.ui.components.OrganicIconButton
import com.tsumugi.app.ui.components.OrganicScreenHeader
import com.tsumugi.app.ui.components.QuietEmptyState
import com.tsumugi.app.ui.components.SearchBarField
import com.tsumugi.app.ui.components.SlidingSegmentedControl
import com.tsumugi.app.ui.components.mediaTypeIcon
import com.tsumugi.app.ui.rememberRestorableLazyListState
import com.tsumugi.app.ui.theme.TsumugiRadius
import com.tsumugi.app.ui.theme.TsumugiSpacing
import com.tsumugi.app.ui.theme.TsumugiStrings
import com.tsumugi.app.ui.theme.TsumugiType
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.LocalTsumugiStrings
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val DAY_MS = 86_400_000L

private fun startOfDayMs(timestampMs: Long): Long = Calendar.getInstance().apply {
    timeInMillis = timestampMs
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private fun startOfTodayMs(): Long = startOfDayMs(System.currentTimeMillis())

private fun formatDayHeader(
    dayStartMs: Long,
    todayStartMs: Long,
    s: TsumugiStrings,
    fullDateFmt: SimpleDateFormat
): String {
    val diffDays = ((todayStartMs - dayStartMs + DAY_MS / 2L) / DAY_MS).toInt()
    return when {
        diffDays <= 0 -> s.today
        diffDays == 1 -> s.yesterday
        diffDays in 2..6 -> when {
            s.code.startsWith("pt") -> "$diffDays dias atrás"
            s.code.startsWith("es") -> "Hace $diffDays días"
            s.code.startsWith("fr") -> "Il y a $diffDays jours"
            s.code.startsWith("de") -> "Vor $diffDays Tagen"
            s.code.startsWith("ja") -> "${diffDays}日前"
            s.code.startsWith("zh") -> "${diffDays}天前"
            else -> "$diffDays days ago"
        }
        else -> fullDateFmt.format(Date(dayStartMs))
    }
}

private fun formatHistorySubtitle(entry: HistoryEntity, timeOnly: String): String {
    val raw = entry.unitLabel.removePrefix("${entry.title} · ").trim().ifBlank { entry.unitLabel.trim() }
    val finished = entry.percent >= 90
    if (entry.mediaType == MediaType.MANGA) {
        val pageMarker = " · Pág. "
        return if (raw.contains(pageMarker)) {
            val chapterPart = raw.substringBefore(pageMarker).trim()
            val pageCurrent = raw.substringAfter(pageMarker).substringBefore("/").trim()
            if (finished || pageCurrent.isBlank()) {
                "$chapterPart - $timeOnly"
            } else {
                "$chapterPart - $timeOnly · Pág. $pageCurrent"
            }
        } else {
            if (raw.isNotBlank()) "$raw - $timeOnly" else timeOnly
        }
    }
    // Video (Movie / Series / Anime)
    if (raw.contains(" / ")) {
        val beforeSlash = raw.substringBefore(" / ").trim()
        val hasEpisodePrefix = beforeSlash.contains(" · ")
        if (hasEpisodePrefix) {
            val epPart = beforeSlash.substringBeforeLast(" · ").trim()
            val posPart = beforeSlash.substringAfterLast(" · ").trim()
            return if (finished || posPart.isBlank()) {
                "$epPart - $timeOnly"
            } else {
                "$epPart - $timeOnly · $posPart"
            }
        }
        return if (finished) timeOnly else "$beforeSlash - $timeOnly"
    }
    return if (raw.isNotBlank() && !raw.equals(entry.title, ignoreCase = true)) {
        "$raw - $timeOnly"
    } else {
        timeOnly
    }
}

@Composable
private fun MihonDayHeader(label: String) {
    val palette = LocalTsumugiPalette.current
    Text(
        text = label,
        style = TsumugiType.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
        color = palette.labelSecondary,
        modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp)
    )
}

private fun resolveActivityVideoSubtype(
    container: TsumugiContainer,
    libraryById: Map<String, LibraryEntity>,
    mediaId: String,
    unitLabel: String
): VideoSubtype {
    libraryById[mediaId]?.subtype?.let { return it }
    container.catalogRepo.getCachedItem(mediaId)?.subtype?.let { return it }
    return when {
        mediaId.startsWith("ext-anime|") || mediaId.startsWith("yz-anime|") ||
            mediaId.startsWith("apka|") || mediaId.startsWith("anilist-anime") ||
            mediaId.startsWith("al-anime-") || mediaId.startsWith("mal-anime-") ||
            mediaId.startsWith("kitsu-anime-") -> VideoSubtype.ANIME
        mediaId.startsWith("appletv-series-") -> VideoSubtype.SERIES
        unitLabel.startsWith("T") && unitLabel.contains("· E") -> VideoSubtype.SERIES
        else -> VideoSubtype.MOVIE
    }
}

private fun matchesMediaFilter(
    container: TsumugiContainer,
    libraryById: Map<String, LibraryEntity>,
    filterKey: String,
    mediaId: String,
    mediaType: MediaType,
    unitLabel: String
): Boolean = when (filterKey) {
    MediaTabs.ALL -> true
    MediaTabs.MANGA -> mediaType == MediaType.MANGA
    MediaTabs.MOVIE -> mediaType == MediaType.VIDEO && resolveActivityVideoSubtype(container, libraryById, mediaId, unitLabel) == VideoSubtype.MOVIE
    MediaTabs.SERIES -> mediaType == MediaType.VIDEO && resolveActivityVideoSubtype(container, libraryById, mediaId, unitLabel) == VideoSubtype.SERIES
    MediaTabs.ANIME -> mediaType == MediaType.VIDEO && resolveActivityVideoSubtype(container, libraryById, mediaId, unitLabel) == VideoSubtype.ANIME
    else -> true
}

/**
 * Mihon-style Updates primary tab — Forma 2/3 borderless tonal design.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdatesScreen(
    container: TsumugiContainer,
    onOpenSettings: () -> Unit,
    onOpenDetails: (MediaType, String) -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val context = LocalAppContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val tabState = container.tabStateStore.updates

    val updateEntries by container.updatesState.collectAsState()
    val libraryOrNull by container.libraryState.collectAsState()
    val libraryEntries = libraryOrNull.orEmpty()
    val checkingUpdates by LibraryUpdateManager.isChecking.collectAsState()

    val libraryById = remember(libraryEntries) { libraryEntries.associateBy { it.id } }
    val episodicUpdates = remember(updateEntries, libraryById) {
        updateEntries.filter { u ->
            u.mediaType == MediaType.MANGA ||
                resolveActivityVideoSubtype(container, libraryById, u.mediaId, u.unitLabel) != VideoSubtype.MOVIE
        }
    }
    val unseenCount = remember(episodicUpdates) { episodicUpdates.count { !it.seen } }

    val filterKey = if (tabState.filterKey == MediaTabs.MOVIE) MediaTabs.ALL else tabState.filterKey
    val query = tabState.query
    val searching = tabState.searching
    val listState = rememberRestorableLazyListState(tabState.listAnchor)

    val filteredUpdates = remember(episodicUpdates, filterKey, query, libraryById) {
        val q = query.trim().lowercase(Locale.ROOT)
        episodicUpdates.filter { u ->
            matchesMediaFilter(container, libraryById, filterKey, u.mediaId, u.mediaType, u.unitLabel) &&
                (q.isEmpty() || u.title.lowercase(Locale.ROOT).contains(q) || u.unitLabel.lowercase(Locale.ROOT).contains(q))
        }
    }

    val todayStart = remember { startOfTodayMs() }
    val fullDateFmt = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    val groupedUpdates = remember(filteredUpdates) {
        filteredUpdates
            .groupBy { startOfDayMs(it.foundAt) }
            .entries
            .sortedByDescending { it.key }
            .map { it.key to it.value }
    }

    val subtitleText = when {
        checkingUpdates -> s.checkingUpdates
        unseenCount > 0 -> "$unseenCount · ${s.updates.lowercase(Locale.ROOT)}"
        else -> s.secUpdates
    }

    PullToRefreshBox(
        isRefreshing = checkingUpdates,
        onRefresh = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (!checkingUpdates) LibraryUpdateManager.runNow(context)
        },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = TsumugiSpacing.screen,
                end = TsumugiSpacing.screen,
                top = 6.dp,
                bottom = 104.dp
            )
        ) {
            item(key = "updates-header") {
                OrganicScreenHeader(
                    title = s.updates,
                    subtitle = subtitleText
                ) {
                    OrganicIconButton(
                        icon = if (searching) Icons.Outlined.Close else Icons.Outlined.Search,
                        contentDescription = s.search,
                        highlighted = searching || query.isNotBlank(),
                        onClick = {
                            if (searching) {
                                tabState.searching = false
                                tabState.query = ""
                            } else {
                                tabState.searching = true
                            }
                        }
                    )
                    if (unseenCount > 0) {
                        OrganicIconButton(
                            icon = Icons.Outlined.DoneAll,
                            contentDescription = s.markAllSeen,
                            highlighted = true,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch { container.database.updateDao().markAllSeen() }
                            }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(TsumugiSpacing.iconButton)
                            .clip(CircleShape)
                            .background(palette.surface)
                            .clickable(enabled = !checkingUpdates) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                LibraryUpdateManager.runNow(context)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (checkingUpdates) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = palette.accent,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = s.refresh,
                                tint = palette.label,
                                modifier = Modifier.size(TsumugiSpacing.icon)
                            )
                        }
                    }
                    OrganicIconButton(
                        icon = Icons.Outlined.Settings,
                        contentDescription = s.settingsTitle,
                        onClick = onOpenSettings
                    )
                }
            }

            item(key = "updates-controls") {
                Column(
                    modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimatedVisibility(visible = searching) {
                        SearchBarField(
                            value = query,
                            onValueChange = { tabState.query = it },
                            placeholder = "${s.search} · ${s.updates}"
                        )
                    }
                    SlidingSegmentedControl(
                        options = listOf(
                            MediaTabs.ALL to s.catAll,
                            MediaTabs.SERIES to s.catSeries,
                            MediaTabs.ANIME to s.catAnime,
                            MediaTabs.MANGA to s.catManga
                        ),
                        selected = filterKey,
                        onSelect = { tabState.filterKey = it },
                        compact = true
                    )
                }
            }

            if (groupedUpdates.isEmpty()) {
                item(key = "updates-empty") {
                    Box(modifier = Modifier.padding(top = 10.dp)) {
                        QuietEmptyState(
                            icon = Icons.Outlined.NewReleases,
                            title = s.emptyUpdatesTitle,
                            message = s.emptyUpdatesMsg,
                            actionLabel = if (checkingUpdates) s.checkingUpdates else s.checkNow,
                            onAction = {
                                if (!checkingUpdates) LibraryUpdateManager.runNow(context)
                            }
                        )
                    }
                }
            } else {
                groupedUpdates.forEach { (dayStart, entries) ->
                    item(key = "upd-hdr-$dayStart") {
                        MihonDayHeader(formatDayHeader(dayStart, todayStart, s, fullDateFmt))
                    }
                    val lastIdx = entries.lastIndex
                    itemsIndexed(
                        items = entries,
                        key = { _, u -> "upd-${u.id}" }
                    ) { idx, update ->
                        val shape = when {
                            lastIdx == 0 -> RoundedCornerShape(TsumugiRadius.lg)
                            idx == 0 -> RoundedCornerShape(topStart = TsumugiRadius.lg, topEnd = TsumugiRadius.lg)
                            idx == lastIdx -> RoundedCornerShape(bottomStart = TsumugiRadius.lg, bottomEnd = TsumugiRadius.lg)
                            else -> RoundedCornerShape(0.dp)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(palette.surface)
                        ) {
                            if (idx > 0) GroupedDivider()
                            MihonUpdateRow(
                                update = update,
                                onOpen = {
                                    scope.launch { container.database.updateDao().markSeenFor(update.mediaId) }
                                    onOpenDetails(update.mediaType, update.mediaId)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Mihon-style History primary tab — Forma 2/3 borderless tonal design.
 */
@Composable
fun HistoryScreen(
    container: TsumugiContainer,
    onOpenDiscover: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDetails: (MediaType, String) -> Unit,
    onResumeItem: (MediaType, String) -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val tabState = container.tabStateStore.history

    val historyOrNull by container.historyState.collectAsState()
    val historyEntries = historyOrNull.orEmpty()
    val progressEntries by container.progressState.collectAsState()
    val libraryOrNull by container.libraryState.collectAsState()
    val libraryEntries = libraryOrNull.orEmpty()

    val libraryById = remember(libraryEntries) { libraryEntries.associateBy { it.id } }
    val filterKey = tabState.filterKey
    val query = tabState.query
    val searching = tabState.searching
    val listState = rememberRestorableLazyListState(tabState.listAnchor)
    var confirmClear by remember { mutableStateOf(false) }

    // Merge history table with any legacy progress rows not yet in history
    val mergedHistory = remember(historyEntries, progressEntries) {
        val seenMedia = historyEntries.map { it.mediaId }.toSet()
        val legacy = progressEntries
            .filter { it.mediaId !in seenMedia }
            .map { p ->
                HistoryEntity(
                    id = "legacy|${p.mediaId}",
                    mediaId = p.mediaId,
                    mediaType = p.mediaType,
                    title = p.title,
                    coverUrl = p.coverUrl,
                    unitId = p.chapterId ?: p.episodeId,
                    unitLabel = p.unitLabel,
                    percent = p.percent,
                    openedAt = p.updatedAt
                )
            }
        (historyEntries + legacy).sortedByDescending { it.openedAt }
    }

    val filteredHistory = remember(mergedHistory, filterKey, query, libraryById) {
        val q = query.trim().lowercase(Locale.ROOT)
        mergedHistory.filter { entry ->
            matchesMediaFilter(container, libraryById, filterKey, entry.mediaId, entry.mediaType, entry.unitLabel) &&
                (q.isEmpty() || entry.title.lowercase(Locale.ROOT).contains(q) || entry.unitLabel.lowercase(Locale.ROOT).contains(q))
        }
    }

    val todayStart = remember { startOfTodayMs() }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val fullDateFmt = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    val groupedHistory = remember(filteredHistory) {
        filteredHistory
            .groupBy { startOfDayMs(it.openedAt) }
            .entries
            .sortedByDescending { it.key }
            .map { it.key to it.value }
    }

    val subtitleText = if (filteredHistory.isNotEmpty()) {
        "${filteredHistory.size} ${s.titlesCount}"
    } else {
        s.emptyHistoryTitle
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = TsumugiSpacing.screen,
            end = TsumugiSpacing.screen,
            top = 6.dp,
            bottom = 104.dp
        )
    ) {
        item(key = "history-header") {
            OrganicScreenHeader(
                title = s.history,
                subtitle = subtitleText
            ) {
                OrganicIconButton(
                    icon = if (searching) Icons.Outlined.Close else Icons.Outlined.Search,
                    contentDescription = s.search,
                    highlighted = searching || query.isNotBlank(),
                    onClick = {
                        if (searching) {
                            tabState.searching = false
                            tabState.query = ""
                        } else {
                            tabState.searching = true
                        }
                    }
                )
                if (filteredHistory.isNotEmpty()) {
                    OrganicIconButton(
                        icon = Icons.Outlined.DeleteSweep,
                        contentDescription = s.clearHistory,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            confirmClear = true
                        }
                    )
                }
                OrganicIconButton(
                    icon = Icons.Outlined.Settings,
                    contentDescription = s.settingsTitle,
                    onClick = onOpenSettings
                )
            }
        }

        item(key = "history-controls") {
            Column(
                modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AnimatedVisibility(visible = searching) {
                    SearchBarField(
                        value = query,
                        onValueChange = { tabState.query = it },
                        placeholder = "${s.search} · ${s.history}"
                    )
                }
                SlidingSegmentedControl(
                    options = listOf(
                        MediaTabs.ALL to s.catAll,
                        MediaTabs.MOVIE to s.catMovies,
                        MediaTabs.SERIES to s.catSeries,
                        MediaTabs.ANIME to s.catAnime,
                        MediaTabs.MANGA to s.catManga
                    ),
                    selected = filterKey,
                    onSelect = { tabState.filterKey = it },
                    compact = true
                )
            }
        }

        if (groupedHistory.isEmpty()) {
            item(key = "history-empty") {
                Box(modifier = Modifier.padding(top = 10.dp)) {
                    QuietEmptyState(
                        icon = Icons.Outlined.Schedule,
                        title = s.emptyHistoryTitle,
                        message = s.emptyHistoryMsg,
                        actionLabel = s.openHome,
                        onAction = onOpenDiscover
                    )
                }
            }
        } else {
            groupedHistory.forEach { (dayStart, entries) ->
                item(key = "hist-hdr-$dayStart") {
                    MihonDayHeader(formatDayHeader(dayStart, todayStart, s, fullDateFmt))
                }
                val lastIdx = entries.lastIndex
                itemsIndexed(
                    items = entries,
                    key = { _, e -> "hist-${e.id}" }
                ) { idx, entry ->
                    val shape = when {
                        lastIdx == 0 -> RoundedCornerShape(TsumugiRadius.lg)
                        idx == 0 -> RoundedCornerShape(topStart = TsumugiRadius.lg, topEnd = TsumugiRadius.lg)
                        idx == lastIdx -> RoundedCornerShape(bottomStart = TsumugiRadius.lg, bottomEnd = TsumugiRadius.lg)
                        else -> RoundedCornerShape(0.dp)
                    }
                    val timeOnly = timeFmt.format(Date(entry.openedAt))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(palette.surface)
                    ) {
                        if (idx > 0) GroupedDivider()
                        MihonHistoryRow(
                            entry = entry,
                            timeOnly = timeOnly,
                            onOpenDetails = { onOpenDetails(entry.mediaType, entry.mediaId) },
                            onResume = { onResumeItem(entry.mediaType, entry.mediaId) },
                            onRemove = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch {
                                    if (entry.id.startsWith("legacy|")) {
                                        container.database.progressDao().deleteByMediaId(entry.mediaId)
                                    } else {
                                        container.database.historyDao().deleteById(entry.id)
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = palette.surface,
            titleContentColor = palette.label,
            textContentColor = palette.labelSecondary,
            title = { Text(s.clearHistory, style = TsumugiType.headline) },
            text = {
                Text(
                    "${filteredHistory.size} · ${s.history.lowercase(Locale.ROOT)}",
                    style = TsumugiType.body
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        val targets = filteredHistory.toList()
                        scope.launch {
                            targets.forEach { entry ->
                                if (entry.id.startsWith("legacy|")) {
                                    container.database.progressDao().deleteByMediaId(entry.mediaId)
                                } else {
                                    container.database.historyDao().deleteById(entry.id)
                                    container.database.progressDao().deleteByMediaId(entry.mediaId)
                                }
                            }
                        }
                    }
                ) { Text(s.clear, color = palette.destructive) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(s.cancel, color = palette.labelSecondary)
                }
            }
        )
    }
}

@Composable
private fun MihonUpdateRow(
    update: UpdateEntity,
    onOpen: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val cover = CoverFiles.display(update.mediaId, update.coverUrl)
    val thumbShape = RoundedCornerShape(TsumugiRadius.sm)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp, 62.dp)
                .clip(thumbShape)
                .background(palette.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            if (!cover.isNullOrBlank()) {
                AsyncImage(
                    model = cover,
                    contentDescription = update.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = mediaTypeIcon(update.mediaType),
                    contentDescription = null,
                    tint = palette.labelTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = update.title,
                style = TsumugiType.bodyMedium.copy(
                    fontWeight = if (!update.seen) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (!update.seen) palette.label else palette.labelSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!update.seen) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                    )
                }
                Text(
                    text = update.unitLabel,
                    style = TsumugiType.caption,
                    color = palette.labelSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (!update.seen) palette.accentSoft else palette.surfaceElevated)
                .clickable(onClick = onOpen),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (update.mediaType == MediaType.MANGA) {
                    Icons.AutoMirrored.Outlined.MenuBook
                } else {
                    Icons.Outlined.PlayArrow
                },
                contentDescription = null,
                tint = if (!update.seen) palette.accent else palette.labelSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun MihonHistoryRow(
    entry: HistoryEntity,
    timeOnly: String,
    onOpenDetails: () -> Unit,
    onResume: () -> Unit,
    onRemove: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val cover = CoverFiles.display(entry.mediaId, entry.coverUrl)
    val thumbShape = RoundedCornerShape(TsumugiRadius.sm)
    val isInProgress = entry.percent < 90
    val subtitle = remember(entry.unitLabel, entry.title, entry.percent, entry.mediaType, timeOnly) {
        formatHistorySubtitle(entry, timeOnly)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onResume)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp, 68.dp)
                .clip(thumbShape)
                .background(palette.surfaceElevated)
                .clickable(onClick = onOpenDetails),
            contentAlignment = Alignment.Center
        ) {
            if (!cover.isNullOrBlank()) {
                AsyncImage(
                    model = cover,
                    contentDescription = entry.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = mediaTypeIcon(entry.mediaType),
                    contentDescription = null,
                    tint = palette.labelTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = entry.title,
                style = TsumugiType.bodyMedium.copy(
                    fontWeight = if (isInProgress) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (isInProgress) palette.label else palette.labelSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isInProgress) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                    )
                }
                Text(
                    text = subtitle,
                    style = TsumugiType.caption,
                    color = palette.labelSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = LocalTsumugiStrings.current.remove,
                tint = palette.labelSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
