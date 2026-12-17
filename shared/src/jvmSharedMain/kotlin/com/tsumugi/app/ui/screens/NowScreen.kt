package com.tsumugi.app.ui.screens

import com.tsumugi.app.data.local.CoverFiles
import com.tsumugi.app.ui.rememberRestorableLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Tune
import com.tsumugi.app.ui.components.TsumugiPrimaryButton
import com.tsumugi.app.ui.components.TsumugiProgressBar
import com.tsumugi.app.ui.components.GroupedCard
import com.tsumugi.app.ui.components.OrganicIconButton
import com.tsumugi.app.ui.components.OrganicScreenHeader
import com.tsumugi.app.ui.components.tsumugiAmbientBackdrop
import com.tsumugi.app.ui.theme.TsumugiMotion
import com.tsumugi.app.ui.theme.TsumugiSpacing
import com.tsumugi.app.ui.theme.tsumugiPressScale
import androidx.compose.runtime.*
import androidx.compose.ui.draw.shadow
import com.tsumugi.app.platform.LocalAppContext
import com.tsumugi.app.platform.platformSampleBackdropColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import com.tsumugi.app.data.model.AppSettings
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.local.DownloadStatus
import com.tsumugi.app.data.model.LibraryStatus
import com.tsumugi.app.data.model.MediaType
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.outlined.PlayArrow
import com.tsumugi.app.ui.components.QuietEmptyState
import com.tsumugi.app.ui.components.mediaTypeIcon
import com.tsumugi.app.ui.theme.TsumugiRadius
import com.tsumugi.app.ui.theme.TsumugiType
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.LocalTsumugiStrings

private data class ActiveQueueEntry(
    val mediaId: String,
    val mediaType: MediaType,
    val title: String,
    val unitLabel: String,
    val coverUrl: String?,
    val backdropUrl: String?,
    val percent: Int,
    val updated: Long,
    val episode: String? = null,
    val series: Boolean = false,
    val minutes: Long = 0,
    val isOffline: Boolean,
)

@Composable
fun NowScreen(
    container: TsumugiContainer,
    onUpdates: () -> Unit,
    onHomeAction: (MediaType, String, String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRecents: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenDetails: (MediaType, String) -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val tabState = container.tabStateStore.now

    val libraryOrNull by container.libraryState.collectAsState()
    val library = libraryOrNull.orEmpty()
    val progressList by container.progressState.collectAsState()
    val historyEntriesOrNull by container.historyState.collectAsState()
    val historyEntries = historyEntriesOrNull.orEmpty()
    val downloads by container.downloadSummaryState.collectAsState()

    val libraryById = remember(library) { library.associateBy { it.id } }
    val completedDownloadsByMedia = remember(downloads) {
        downloads.filter { it.status == DownloadStatus.COMPLETED }.groupingBy { it.mediaId }.eachCount()
    }
    val activeDownloadCount = remember(downloads) {
        downloads.count { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.RUNNING }
    }

    // Build unified personal queue: active progress first, then recent history fallback, then IN_PROGRESS library items
    val activeQueue = remember(progressList, historyEntries, library, completedDownloadsByMedia, s) {
        val seen = HashSet<String>()
        val list = mutableListOf<ActiveQueueEntry>()
        progressList.forEach { p ->
            if (!seen.add(p.mediaId)) return@forEach
            val lib = libraryById[p.mediaId]
            list.add(
                ActiveQueueEntry(
                    mediaId = p.mediaId,
                    mediaType = p.mediaType,
                    title = p.title,
                    updated = p.updatedAt, episode = p.episodeId,
                    series = lib?.subtype?.let { it != com.tsumugi.app.data.model.VideoSubtype.MOVIE } ?: (p.episodeId != null && p.episodeId != p.mediaId), minutes = ((p.duration - p.position + 59) / 60).coerceAtLeast(0),
                    unitLabel = p.unitLabel,
                    coverUrl = p.coverUrl ?: lib?.coverUrl,
                    backdropUrl = p.backdropUrl ?: lib?.backdropUrl,
                    percent = p.percent.coerceIn(0, 100),
                    isOffline = (completedDownloadsByMedia[p.mediaId] ?: 0) > 0 || lib?.source == "local-cbz",
                )
            )
        }
        historyEntries.forEach { h ->
            if (!seen.add(h.mediaId)) return@forEach
            val lib = libraryById[h.mediaId]
            list.add(
                ActiveQueueEntry(
                    mediaId = h.mediaId,
                    mediaType = h.mediaType,
                    title = h.title,
                    updated = h.openedAt,
                    episode = if (h.mediaType == MediaType.VIDEO) h.unitId else null,
                    series = lib?.subtype?.let { it != com.tsumugi.app.data.model.VideoSubtype.MOVIE } ?: (h.mediaType == MediaType.VIDEO && h.unitId != null && h.unitId != h.mediaId),
                    minutes = 0L,
                    unitLabel = h.unitLabel,
                    coverUrl = h.coverUrl ?: lib?.coverUrl,
                    backdropUrl = lib?.backdropUrl ?: h.coverUrl,
                    percent = h.percent.coerceIn(0, 100),
                    isOffline = (completedDownloadsByMedia[h.mediaId] ?: 0) > 0 || lib?.source == "local-cbz",
                )
            )
        }
        library
            .filter { it.id !in seen && it.status == LibraryStatus.IN_PROGRESS }
            .sortedByDescending { maxOf(it.lastOpenedAt, it.updatedAt) }
            .forEach { lib ->
                list.add(
                    ActiveQueueEntry(
                        mediaId = lib.id,
                        mediaType = lib.type,
                        title = lib.title,
                        series = lib.subtype?.let { it != com.tsumugi.app.data.model.VideoSubtype.MOVIE } == true,
                        updated = maxOf(lib.lastOpenedAt, lib.updatedAt),
                        unitLabel = lib.subtitle?.takeIf { it.isNotBlank() } ?: s.statusInProgress,
                        coverUrl = lib.coverUrl,
                        backdropUrl = lib.backdropUrl,
                        percent = 0,
                        isOffline = (completedDownloadsByMedia[lib.id] ?: 0) > 0 || lib.source == "local-cbz",
                    )
                )
            }
        list.sortedByDescending { it.updated }
    }

    val settings by container.settingsStore.settings.collectAsState()
    val labels = remember(s.code) { homeLabels(s.code) }
    val history by container.historyActivityState.collectAsState()
    val updates by container.updatesState.collectAsState()
    val unseen = remember(updates, libraryById) { updates.filter { !it.seen && it.mediaId in libraryById } }
    val fresh = remember(unseen) { unseen.mapTo(mutableSetOf()) { it.mediaId } }
    val tick by container.activityLog.version.collectAsState()
    val stats by produceState(Triple(0, 0L, 0), history, tick) {
        while (true) {
            value = withContext(Dispatchers.Default) { container.activityLog.summary(history, System.currentTimeMillis()) }
            kotlinx.coroutines.delay(60000)
        }
    }
    val order = remember(settings.homeOrder, settings.homeHidden) {
        settings.orderedHome().filterNot { it in settings.homeHidden }
    }
    val visible = remember(activeQueue, settings.homeDismissed, libraryById) {
        activeQueue.filter { entry ->
            val dismissedAt = settings.homeDismissed[entry.mediaId] ?: -1L
            val lib = libraryById[entry.mediaId]
            val hiddenAsCompleted = lib?.status == LibraryStatus.COMPLETED && entry.updated <= lib.updatedAt
            entry.updated > dismissedAt && !hiddenAsCompleted
        }
    }
    val (books, videos) = remember(visible) {
        visible.partition { it.mediaType == MediaType.MANGA }
    }
    var editing by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<ActiveQueueEntry?>(null) }
    val scope = rememberCoroutineScope()
    val accent = artworkColor(
        url = visible.firstOrNull()?.let { CoverFiles.display(it.mediaId, it.coverUrl) },
        initialColor = tabState.lastAccentColor,
        onResolved = { tabState.lastAccentColor = it }
    )
    val listState = rememberRestorableLazyListState(tabState.listAnchor)
    val todayLabel = remember(s.code) {
        val locale = java.util.Locale.getDefault()
        java.text.SimpleDateFormat("EEE, d MMM", locale)
            .format(java.util.Date())
            .replaceFirstChar { it.titlecase(locale) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .tsumugiAmbientBackdrop(accent)
            .padding(top = 6.dp)
    ) {
        OrganicScreenHeader(
            title = s.navHome,
            subtitle = todayLabel,
            modifier = Modifier.padding(horizontal = TsumugiSpacing.screen)
        ) {
            OrganicIconButton(Icons.Outlined.Search, s.search, onOpenSearch)
            OrganicIconButton(Icons.Outlined.Tune, labels.edit, { editing = true })
            OrganicIconButton(Icons.Outlined.Settings, s.settingsTitle, onOpenSettings)
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 8.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (libraryOrNull != null && (books.isEmpty() || "books" !in order) && (videos.isEmpty() || "videos" !in order)) {
                item("empty") {
                    Box(Modifier.padding(horizontal = TsumugiSpacing.screen)) {
                        if (visible.isEmpty()) QuietEmptyState(
                            icon = Icons.Outlined.AutoStories,
                            title = s.emptyNowTitle,
                            message = s.emptyNowMsg,
                            actionLabel = labels.edit,
                            onAction = { editing = true }
                        ) else Text(
                            labels.edit,
                            style = TsumugiType.subheadMedium,
                            color = palette.accent,
                            modifier = Modifier.clickable { editing = true }
                        )
                    }
                }
            }

            order.forEach { key ->
                when (key) {
                    "books", "videos" -> {
                        val reading = key == "books"
                        val entries = if (reading) books else videos
                        if (entries.isNotEmpty()) item(key) {
                            MediaShelf(
                                title = if (reading) s.readingShelf else s.watchingShelf,
                                entries = entries,
                                books = reading,
                                settings = settings,
                                fresh = fresh,
                                container = container,
                                tick = tick,
                                savedOffset = if (reading) tabState.booksShelfOffset else tabState.videosShelfOffset,
                                onOffsetChanged = { value ->
                                    if (reading) tabState.booksShelfOffset = value
                                    else tabState.videosShelfOffset = value
                                },
                                select = { selected = it },
                                open = onOpenDetails
                            )
                        }
                    }
                    "updates" -> if (unseen.isNotEmpty()) item(key) {
                        Column(
                            Modifier.padding(horizontal = TsumugiSpacing.screen),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(s.updates, style = TsumugiType.headline, color = palette.label, modifier = Modifier.weight(1f))
                                Text(
                                    s.seeAll,
                                    color = palette.accent,
                                    style = TsumugiType.subheadMedium,
                                    modifier = Modifier.clickable { onUpdates() }.padding(vertical = 4.dp)
                                )
                            }
                            GroupedCard {
                                unseen.distinctBy { it.mediaId }.take(3).forEachIndexed { idx, update ->
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenDetails(update.mediaType, update.mediaId) }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        AsyncImage(
                                            CoverFiles.display(update.mediaId, update.coverUrl),
                                            null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(40.dp, 52.dp)
                                                .clip(RoundedCornerShape(TsumugiRadius.xs))
                                                .background(palette.surfaceElevated)
                                        )
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(update.title, color = palette.label, style = TsumugiType.subheadMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(update.unitLabel, color = palette.labelSecondary, style = TsumugiType.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Box(Modifier.size(8.dp).background(palette.accent, CircleShape))
                                    }
                                    if (idx < minOf(unseen.distinctBy { it.mediaId }.size, 3) - 1) {
                                        com.tsumugi.app.ui.components.GroupedDivider()
                                    }
                                }
                            }
                        }
                    }
                    "activity" -> if (stats != Triple(0, 0L, 0)) item(key) {
                        val activeDays7 = remember(history) {
                            val cal = java.util.Calendar.getInstance()
                            cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
                            cal.set(java.util.Calendar.MINUTE, 0)
                            cal.set(java.util.Calendar.SECOND, 0)
                            cal.set(java.util.Calendar.MILLISECOND, 0)
                            val todayStart = cal.timeInMillis
                            val dayMs = 86_400_000L
                            val counts = IntArray(7)
                            history.forEach { stamp ->
                                val diffDays = ((todayStart - stamp.openedAt + dayMs - 1) / dayMs).toInt()
                                val bucket = if (stamp.openedAt >= todayStart) 6 else 6 - diffDays
                                if (bucket in 0..6) counts[bucket]++
                            }
                            counts.toList()
                        }
                        WeeklyActivityBento(
                            title = labels.week,
                            chapters = stats.first,
                            goal = settings.homeGoal,
                            chaptersLabel = s.chapters,
                            videoMinutes = stats.second,
                            videoLabel = s.videoTab,
                            dailyCounts = activeDays7,
                            modifier = Modifier.padding(horizontal = TsumugiSpacing.screen)
                        )
                    }
                    "links" -> item(key) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = TsumugiSpacing.screen),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickUtilityBentoTile(
                                Icons.Outlined.History,
                                s.history,
                                s.updates,
                                unseen.isNotEmpty(),
                                Modifier.weight(1f),
                                onOpenRecents
                            )
                            QuickUtilityBentoTile(
                                Icons.Outlined.DownloadDone,
                                s.downloadsTitle,
                                s.inProgress,
                                activeDownloadCount > 0,
                                Modifier.weight(1f),
                                onOpenDownloads
                            )
                        }
                    }
                }
            }
        }
    }

    if (editing) HomeOptions(settings, { editing = false }) { new -> container.settingsStore.update { new } }
    selected?.let { entry ->
        HomePanel(entry.title, { selected = null }) {
            fun hide() {
                container.settingsStore.update { it.copy(homeDismissed = it.homeDismissed + (entry.mediaId to entry.updated)) }
            }
            val id = entry.mediaId
            val actions = buildList {
                add("resume" to s.resume)
                add("details" to labels.details)
                if (entry.mediaType == MediaType.MANGA || entry.series) add("next" to labels.next)
                add("similar" to s.similarTitles)
                add("done" to s.markDone)
                add("hide" to labels.dismiss)
            }
            actions.forEach { (action, text) ->
                Text(text, style = TsumugiType.bodyMedium, color = if (action == "resume") palette.accent else palette.label,
                    modifier = Modifier.fillMaxWidth().clickable {
                        selected = null
                        when (action) {
                            "hide" -> hide()
                            "done" -> {
                                hide()
                                scope.launch {
                                    if (id in libraryById) container.database.libraryDao().setStatus(listOf(id), LibraryStatus.COMPLETED)
                                    else progressList.firstOrNull { it.mediaId == id }?.let {
                                        container.database.unitStateDao().upsert(com.tsumugi.app.data.local.UnitStateEntity(
                                            id, it.chapterId ?: it.episodeId ?: id, completed = true, position = it.duration))
                                    }
                                }
                            }
                            "details" -> onOpenDetails(entry.mediaType, id)
                            else -> onHomeAction(entry.mediaType, id, action)
                        }
                    }.padding(vertical = 15.dp))
            }
        }
    }
}

private val artworkColorCache = java.util.concurrent.ConcurrentHashMap<String, Color>()

@Composable
private fun artworkColor(
    url: String?,
    initialColor: Color? = null,
    onResolved: ((Color) -> Unit)? = null
): Color {
    val context = LocalAppContext.current
    val fallback = LocalTsumugiPalette.current.accent
    val cached = url?.let { artworkColorCache[it] }
    return produceState(cached ?: initialColor ?: fallback, url, fallback) {
        if (url.isNullOrBlank()) {
            value = fallback
            return@produceState
        }
        artworkColorCache[url]?.let {
            value = it
            onResolved?.invoke(it)
            return@produceState
        }
        val resolved = withContext(Dispatchers.Default) {
            platformSampleBackdropColor(context, url)?.let { Color(it.toInt()) }
        } ?: return@produceState
        if (artworkColorCache.size > 64) artworkColorCache.clear()
        artworkColorCache[url] = resolved
        value = resolved
        onResolved?.invoke(resolved)
    }.value
}

@Composable
private fun WeeklyActivityBento(
    title: String,
    chapters: Int,
    goal: Int,
    chaptersLabel: String,
    videoMinutes: Long,
    videoLabel: String,
    dailyCounts: List<Int>,
    modifier: Modifier = Modifier
) {
    val palette = LocalTsumugiPalette.current
    val maxDay = (dailyCounts.maxOrNull() ?: 1).coerceAtLeast(1)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TsumugiRadius.lg))
            .background(palette.surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = TsumugiType.subheadMedium,
                color = palette.label
            )
            // 7-day activity rhythm bars
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.height(16.dp)
            ) {
                dailyCounts.forEachIndexed { idx, count ->
                    val active = count > 0
                    val barH = if (!active) 5.dp else (7f + 9f * (count.toFloat() / maxDay)).dp
                    val isToday = idx == dailyCounts.lastIndex
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(barH)
                            .clip(CircleShape)
                            .background(
                                when {
                                    active && isToday -> palette.accent
                                    active -> palette.accent.copy(alpha = 0.65f)
                                    else -> palette.fill
                                }
                            )
                    )
                }
            }
        }

        // Two balanced tonal inner tiles: Reading + Video
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Reading sub-tile
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(TsumugiRadius.md))
                    .background(palette.surfaceElevated)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = chaptersLabel,
                        style = TsumugiType.caption,
                        color = palette.labelSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = chapters.toString(),
                        style = TsumugiType.headline,
                        color = palette.label
                    )
                    if (goal > 0) {
                        Text(
                            text = "/ $goal",
                            style = TsumugiType.caption,
                            color = palette.labelTertiary,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                }
                if (goal > 0) {
                    TsumugiProgressBar(
                        progress = (chapters.toFloat() / goal.toFloat()).coerceIn(0f, 1f),
                        height = 3.dp,
                        trackColor = palette.fill
                    )
                }
            }

            // Video sub-tile
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(TsumugiRadius.md))
                    .background(palette.surfaceElevated)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PlayCircleOutline,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = videoLabel,
                        style = TsumugiType.caption,
                        color = palette.labelSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    val hrs = videoMinutes / 60
                    val mins = videoMinutes % 60
                    Text(
                        text = if (hrs > 0) "${hrs}h ${mins}m" else "${mins} min",
                        style = TsumugiType.headline,
                        color = palette.label,
                        maxLines = 1
                    )
                }
                // Subtle baseline bar matching left tile visual height
                TsumugiProgressBar(
                    progress = (videoMinutes.toFloat() / 300f).coerceIn(0f, 1f),
                    height = 3.dp,
                    trackColor = palette.fill
                )
            }
        }
    }
}

private fun formatReadingCaption(unitLabel: String, title: String): String {
    var text = unitLabel.removePrefix("$title · ").trim()
    val parts = text.split(" · ")
    val pagePart = parts.lastOrNull { it.contains("Pág", ignoreCase = true) || it.contains("Page", ignoreCase = true) || it.contains("p.", ignoreCase = true) }
    var chapPart = parts.firstOrNull()?.takeIf { it != pagePart }.orEmpty()
    if (chapPart.isNotBlank()) {
        // Strip Volume prefixes like "Vol.3", "Vol. 3", "Volume 12 -", "v.2"
        chapPart = chapPart
            .replace(Regex("(?i)\\b(?:vol(?:ume)?\\.?|v\\.)\\s*\\d+(?:\\.\\d+)?\\s*[-–—:,.]*\\s*"), "")
            .trim()
        // Normalize "Ch.14", "Ch 14", "Chapter 14", "Capítulo 14" -> "Cap. 14"
        val chNum = Regex("(?i)^(?:cap(?:[íi]tulo)?\\.?|ch(?:apter)?\\.?|c\\.?)\\s*(\\d+(?:\\.\\d+)?)").find(chapPart)
        if (chNum != null) {
            chapPart = "Cap. ${chNum.groupValues[1]}"
        }
    }
    return listOfNotNull(
        chapPart.takeIf { it.isNotBlank() },
        pagePart?.trim()?.takeIf { it.isNotBlank() }
    ).joinToString(" · ").ifBlank { text }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MediaShelf(
    title: String,
    entries: List<ActiveQueueEntry>,
    books: Boolean,
    settings: AppSettings,
    fresh: Set<String>,
    container: TsumugiContainer,
    tick: Long,
    savedOffset: Float = 0f,
    onOffsetChanged: (Float) -> Unit = {},
    select: (ActiveQueueEntry) -> Unit,
    open: (MediaType, String) -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val visibleSlots = if (books) {
        when (settings.homeSize.coerceIn(0, 2)) {
            0 -> 4
            2 -> 2
            else -> 3
        }
    } else {
        when (settings.homeSize.coerceIn(0, 2)) {
            0 -> 3
            2 -> 1
            else -> 2
        }
    }
    val motionFactor = when (settings.homeMotion.coerceIn(0, 2)) {
        0 -> 0f
        2 -> 1.35f
        else -> 1f
    }
    val maxOffset = (entries.size - visibleSlots).coerceAtLeast(0)
    val offsetAnim = remember(books) { Animatable(savedOffset.coerceIn(0f, maxOffset.toFloat())) }

    LaunchedEffect(maxOffset) {
        if (offsetAnim.value > maxOffset.toFloat()) {
            val clamped = maxOffset.toFloat()
            offsetAnim.snapTo(clamped)
            onOffsetChanged(clamped)
        }
    }
    DisposableEffect(offsetAnim, maxOffset) {
        onDispose {
            onOffsetChanged(offsetAnim.value.coerceIn(0f, maxOffset.toFloat()))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title.isNotBlank()) {
            Text(
                text = title,
                style = TsumugiType.headline,
                color = palette.label,
                modifier = Modifier.padding(horizontal = TsumugiSpacing.screen)
            )
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val horizontalPad = TsumugiSpacing.screen
            val gap = 10.dp
            val availableWidth = (maxWidth - horizontalPad * 2 - gap * (visibleSlots - 1)).coerceAtLeast(120.dp)
            val tile = availableWidth / visibleSlots
            val artHeight = if (books) tile * 1.34f else tile * 0.55f
            val cardTotalHeight = artHeight + 44.dp
            val pressScale = if (settings.homeMotion == 0) 1f else 0.97f

            @Composable
            fun ShelfCard(
                entry: ActiveQueueEntry,
                index: Int,
                modifier: Modifier = Modifier,
                clickableEnabled: Boolean = true
            ) {
                val interaction = remember { MutableInteractionSource() }
                Column(
                    modifier
                        .width(tile)
                        .tsumugiPressScale(interaction, pressedScale = if (clickableEnabled) pressScale else 1f)
                        .combinedClickable(
                            enabled = clickableEnabled,
                            interactionSource = interaction,
                            indication = null,
                            onLongClick = { select(entry) },
                            onClick = { open(entry.mediaType, entry.mediaId) }
                        )
                ) {
                    Box {
                        if (books && settings.homeDepth) MangaVolume(entry, tile, artHeight, index)
                        else if (books) AsyncImage(
                            CoverFiles.display(entry.mediaId, entry.coverUrl),
                            null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(artHeight)
                                .clip(RoundedCornerShape(TsumugiRadius.md))
                                .background(palette.surface)
                        ) else {
                            val scene by produceState<java.io.File?>(null, entry.mediaId, entry.episode, tick) {
                                value = withContext(Dispatchers.IO) { container.activityLog.preview(entry.mediaId, entry.episode) }
                            }
                            VideoArtwork(entry, scene, tick, Modifier.fillMaxWidth().height(artHeight))
                            if (entry.percent > 0) {
                                TsumugiProgressBar(
                                    progress = entry.percent / 100f,
                                    height = 3.dp,
                                    trackColor = palette.scrimSoft,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                        }
                        if (entry.mediaId in fresh) Box(
                            Modifier
                                .padding(6.dp)
                                .size(9.dp)
                                .background(palette.bg, CircleShape)
                                .padding(2.dp)
                                .background(palette.accent, CircleShape)
                        )
                        if (entry.isOffline) Icon(
                            Icons.Outlined.DownloadDone,
                            s.offlineLabel,
                            tint = palette.onMedia,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(5.dp)
                                .clip(CircleShape)
                                .background(palette.badgeBg)
                                .padding(3.dp)
                                .size(13.dp)
                        )
                    }
                    Spacer(Modifier.height(7.dp))
                    Text(entry.title, style = TsumugiType.subheadMedium, color = palette.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val caption = if (books) {
                        formatReadingCaption(entry.unitLabel, entry.title)
                    } else if (entry.minutes == 0L) {
                        entry.unitLabel.removePrefix(entry.title + " · ")
                    } else {
                        val detail = entry.unitLabel.removePrefix(entry.title + " · ")
                        listOfNotNull(
                            detail.substringBeforeLast(" · ", "").takeIf { entry.episode != null && it.isNotBlank() },
                            "${entry.minutes} min ${homeLabels(s.code).remaining}"
                        ).joinToString(" · ")
                    }
                    Text(caption, style = TsumugiType.caption, color = palette.labelSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (entries.size <= visibleSlots) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad),
                    horizontalArrangement = Arrangement.spacedBy(gap, Alignment.Start)
                ) {
                    entries.forEachIndexed { idx, entry ->
                        ShelfCard(entry, idx)
                    }
                }
            } else {
                val tilePx = with(density) { tile.toPx() }
                val gapPx = with(density) { gap.toPx() }
                val stepPx = (tilePx + gapPx).coerceAtLeast(1f)
                val padPx = with(density) { horizontalPad.toPx() }
                val currentOffset = offsetAnim.value

                val dragState = rememberDraggableState { deltaPx ->
                    scope.launch {
                        val rawNext = offsetAnim.value - (deltaPx / stepPx)
                        val clamped = when {
                            rawNext < 0f -> (rawNext * 0.28f).coerceAtLeast(-0.18f)
                            rawNext > maxOffset -> maxOffset + ((rawNext - maxOffset) * 0.28f).coerceAtMost(0.18f)
                            else -> rawNext
                        }
                        offsetAnim.snapTo(clamped)
                        onOffsetChanged(clamped.coerceIn(0f, maxOffset.toFloat()))
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(cardTotalHeight)
                        .clipToBounds()
                        .draggable(
                            state = dragState,
                            orientation = Orientation.Horizontal,
                            onDragStopped = { velocity ->
                                scope.launch {
                                    val cur = offsetAnim.value
                                    val target = when {
                                        velocity < -260f -> ceil(cur).toInt()
                                        velocity > 260f -> floor(cur).toInt()
                                        else -> cur.roundToInt()
                                    }.coerceIn(0, maxOffset)
                                    onOffsetChanged(target.toFloat())
                                    offsetAnim.animateTo(
                                        targetValue = target.toFloat(),
                                        animationSpec = spring(
                                            dampingRatio = 0.84f,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                }
                            }
                        )
                ) {
                    val startIdx = (floor(currentOffset).toInt() - 1).coerceAtLeast(0)
                    val endIdx = (ceil(currentOffset).toInt() + visibleSlots).coerceAtMost(entries.lastIndex)

                    for (index in startIdx..endIdx) {
                        val entry = entries[index]
                        val slotPos = index - currentOffset
                        val distLeft = (-slotPos).coerceAtLeast(0f)
                        val distRight = (slotPos - (visibleSlots - 1)).coerceAtLeast(0f)
                        val distOutside = maxOf(distLeft, distRight)
                        val outT = distOutside.coerceIn(0f, 1f)
                        val cardAlpha = (1f - outT * 1.18f).coerceIn(0f, 1f)
                        if (cardAlpha <= 0.005f) continue

                        val cardScale = 1f - (0.16f * motionFactor * outT)
                        val rotY = when {
                            distLeft > 0f -> 26f * motionFactor * outT
                            distRight > 0f -> -26f * motionFactor * outT
                            else -> 0f
                        }
                        val parallaxPull = when {
                            distLeft > 0f -> tilePx * 0.22f * motionFactor * outT
                            distRight > 0f -> -tilePx * 0.22f * motionFactor * outT
                            else -> 0f
                        }
                        val xOffsetPx = (padPx + slotPos * stepPx + parallaxPull).roundToInt()
                        val cardZ = if (distOutside == 0f) 2f else (1f - outT)

                        key(entry.mediaId) {
                            ShelfCard(
                                entry = entry,
                                index = index,
                                clickableEnabled = distOutside < 0.35f,
                                modifier = Modifier
                                    .zIndex(cardZ)
                                    .offset { IntOffset(xOffsetPx, 0) }
                                    .graphicsLayer {
                                        alpha = cardAlpha
                                        scaleX = cardScale
                                        scaleY = cardScale
                                        rotationY = rotY
                                        cameraDistance = 14f * density.density
                                        transformOrigin = when {
                                            distLeft > 0f -> TransformOrigin(0.85f, 0.5f)
                                            distRight > 0f -> TransformOrigin(0.15f, 0.5f)
                                            else -> TransformOrigin.Center
                                        }
                                    }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MangaVolume(entry: ActiveQueueEntry, width: Dp, height: Dp, index: Int) {
    val palette = LocalTsumugiPalette.current
    val image = CoverFiles.display(entry.mediaId, entry.coverUrl)
    val tone = artworkColor(image)
    val angle = 30f + (index % 3) * 2f
    val hinge = width * 0.17f
    val depth = width * 0.32f
    val face = width * 1.08f
    Box(Modifier.width(width).height(height)) {
        // Both planes share the same vertical hinge and camera distance.
        Box(Modifier.absoluteOffset(x = hinge - depth).requiredWidth(depth).fillMaxHeight()
            .graphicsLayer {
                transformOrigin = TransformOrigin(1f, 0.5f)
                rotationY = angle - 90f
                cameraDistance = size.height * 5f / 160f
            }
            .clip(RoundedCornerShape(5.dp, 0.dp, 0.dp, 5.dp))
            .background(palette.surfaceElevated), contentAlignment = Alignment.Center) {
            if (!image.isNullOrBlank()) {
                AsyncImage(image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(
                Color(0xF0000000), androidx.compose.ui.graphics.lerp(tone, Color.Black, 0.66f).copy(alpha = 0.86f), Color(0xDE000000)
            ))))
            Text(entry.title.uppercase(), style = TsumugiType.subheadMedium, color = Color.White,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clearAndSetSemantics { }.graphicsLayer { rotationZ = 90f }
                    .requiredWidth(height * 0.82f), textAlign = TextAlign.Center)
        }
        Box(Modifier.absoluteOffset(x = hinge + (face - width) / 2).requiredWidth(face).fillMaxHeight()
            .graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0.5f)
                rotationY = angle
                cameraDistance = size.height * 5f / 160f
            }
            .shadow(6.dp, RoundedCornerShape(0.dp, 6.dp, 6.dp, 0.dp))
            .clip(RoundedCornerShape(0.dp, 6.dp, 6.dp, 0.dp))
            .background(palette.fill), contentAlignment = Alignment.Center) {
            if (!image.isNullOrBlank()) {
                AsyncImage(image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Outlined.AutoStories, null, tint = palette.labelTertiary)
            }
            Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(8.dp)
                .background(Brush.horizontalGradient(listOf(
                    Color(0x55FFFFFF), Color(0x44000000), Color.Transparent
                ))))
        }
    }
}

@Composable
private fun VideoArtwork(entry: ActiveQueueEntry, scene: java.io.File?, tick: Long, modifier: Modifier) {
    val palette = LocalTsumugiPalette.current
    val shape = RoundedCornerShape(TsumugiRadius.md)
    val platformContext = coil3.compose.LocalPlatformContext.current
    val image = remember(scene, tick) { scene?.let { coil3.request.ImageRequest.Builder(platformContext).data(it).memoryCacheKey(it.name + tick).build() } } ?: CoverFiles.custom(entry.mediaId)
        ?: entry.backdropUrl?.takeIf { it.isNotBlank() }
        ?: entry.coverUrl
    Box(modifier.clip(shape).background(palette.fill), contentAlignment = Alignment.Center) {
        if (image != null) {
            AsyncImage(model = image, contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(mediaTypeIcon(entry.mediaType), null, tint = palette.labelTertiary)
        }
        Icon(Icons.Outlined.PlayArrow, null, tint = Color.White,
                modifier = Modifier.clip(CircleShape).background(Color(0x66000000)).padding(6.dp).size(22.dp))
    }
}

@Composable
private fun QuickUtilityBentoTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    highlighted: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .tsumugiPressScale(interaction)
            .clip(RoundedCornerShape(TsumugiRadius.lg))
            .background(palette.surface)
            .clickable(interactionSource = interaction, indication = null) { onClick() }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (highlighted) palette.accentSoft else palette.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) palette.accent else palette.label,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = TsumugiType.subheadMedium,
                color = palette.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (highlighted) Text(
                text = subtitle,
                style = TsumugiType.caption,
                color = palette.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (highlighted) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
            )
        }
    }
}
