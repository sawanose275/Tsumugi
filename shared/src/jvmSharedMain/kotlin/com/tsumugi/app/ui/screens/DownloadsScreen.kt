package com.tsumugi.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.downloads.DownloadWorkGroup
import com.tsumugi.app.data.downloads.groupDownloadsByWork
import com.tsumugi.app.data.local.CoverFiles
import com.tsumugi.app.data.local.DownloadEntity
import com.tsumugi.app.data.local.DownloadKind
import com.tsumugi.app.data.local.DownloadStatus
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.ui.ScrollAnchor
import com.tsumugi.app.ui.components.TsumugiTopBar
import com.tsumugi.app.ui.components.OrganicIconButton
import com.tsumugi.app.ui.components.QuietEmptyState
import com.tsumugi.app.ui.components.SlidingSegmentedControl
import com.tsumugi.app.ui.components.mediaTypeIcon
import com.tsumugi.app.ui.rememberRestorableLazyListState
import com.tsumugi.app.ui.theme.TsumugiRadius
import com.tsumugi.app.ui.theme.TsumugiSpacing
import com.tsumugi.app.ui.theme.TsumugiType
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.LocalTsumugiStrings
import com.tsumugi.app.ui.theme.tsumugiSwitchColors
import java.util.Locale

internal enum class DownloadsTab(val label: String) {
    QUEUE("Na fila"), COMPLETED("Concluídos")
}

internal class DownloadsScreenViewModel : ViewModel() {
    var activeTab by mutableStateOf(DownloadsTab.QUEUE)
    val queueAnchor = ScrollAnchor()
    val completedAnchor = ScrollAnchor()
    val expandedQueueWorks = mutableStateMapOf<String, Boolean>()
    val expandedCompletedWorks = mutableStateMapOf<String, Boolean>()
}

private data class PendingDeletePrompt(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val onConfirm: () -> Unit
)

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    container: TsumugiContainer,
    onBack: () -> Unit,
    onOpenDetails: (MediaType, String) -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val pt = s.code == "pt"
    val vm: DownloadsScreenViewModel = viewModel()
    val allDownloads by container.downloadsState.collectAsState()
    val speeds by container.downloadManager.speedsBytesPerSec.collectAsState()
    val foregroundActive by container.downloadManager.foregroundActive.collectAsState()
    val settings by container.settingsStore.settings.collectAsState()
    val allUnitStates by remember(container.database) {
        container.database.unitStateDao().observeAll()
    }.collectAsState(initial = emptyList())

    val completedUnits = remember(allUnitStates) {
        allUnitStates.filter { it.completed }.map { it.mediaId to it.unitId }.toSet()
    }

    val activeTab = vm.activeTab
    val listState = rememberRestorableLazyListState(
        anchor = if (activeTab == DownloadsTab.QUEUE) vm.queueAnchor else vm.completedAnchor,
        key = activeTab
    )
    var showSettingsSheet by remember { mutableStateOf(false) }
    var deletePrompt by remember { mutableStateOf<PendingDeletePrompt?>(null) }

    val live = if (activeTab == DownloadsTab.QUEUE) container.downloadManager.liveProgress.collectAsState().value else emptyMap()
    val queue = remember(allDownloads) { allDownloads.filter { it.status != DownloadStatus.COMPLETED } }
    val queueItems = remember(queue, live) {
        queue.map { item -> live[item.id]?.applyTo(item) ?: item }
    }
    val completedItems = remember(allDownloads) {
        allDownloads.filter { it.status == DownloadStatus.COMPLETED }
    }
    val queueGroups = remember(queueItems, speeds) {
        groupDownloadsByWork(queueItems, speeds = speeds, sortByLatestCompleted = false)
    }
    val completedGroups = remember(completedItems) {
        groupDownloadsByWork(completedItems, sortByLatestCompleted = true)
    }
    val completedReadIds = remember(completedItems, completedUnits) {
        completedItems.filter { (it.mediaId to it.unitId) in completedUnits }.map { it.id }
    }

    // Both tabs display disk usage. Refresh on queue changes and periodically during transfers.
    val inventory = remember(allDownloads) { allDownloads.map { it.id to it.status } }
    val totalStorageLabel by androidx.compose.runtime.produceState("…", inventory) {
        do {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                formatBytes(container.downloadManager.computeTotalStorageBytes())
            }
            if (inventory.none { it.second == DownloadStatus.RUNNING }) break
            kotlinx.coroutines.delay(15_000)
        } while (true)
    }
    val hasRunningOrQueued = remember(queueItems) {
        queueItems.any { it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        TsumugiTopBar(
            title = s.downloadsTitle,
            subtitle = if (activeTab == DownloadsTab.COMPLETED) {
                if (pt) "$totalStorageLabel offline" else "$totalStorageLabel offline"
            } else {
                if (pt) "$totalStorageLabel usados" else "$totalStorageLabel used"
            },
            onBack = onBack,
            actions = {
                OrganicIconButton(
                    icon = Icons.Outlined.Settings,
                    contentDescription = s.downloadSettings,
                    onClick = { showSettingsSheet = true }
                )
            }
        )

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "tabs") {
                SlidingSegmentedControl(
                    options = listOf(
                        DownloadsTab.QUEUE to "${s.inProgress} (${queueItems.size})",
                        DownloadsTab.COMPLETED to "${s.completed} (${completedItems.size})"
                    ),
                    selected = activeTab,
                    onSelect = { vm.activeTab = it },
                    inverted = true
                )
            }

            if (activeTab == DownloadsTab.QUEUE) {
                if (queueGroups.isNotEmpty()) {
                    item(key = "queue_actions") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (hasRunningOrQueued) palette.surfaceElevated else palette.accent)
                                    .clickable {
                                        if (hasRunningOrQueued) container.downloadManager.pauseAll()
                                        else container.downloadManager.resumeAll()
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (hasRunningOrQueued) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                    contentDescription = null,
                                    tint = if (hasRunningOrQueued) palette.label else palette.accentText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (hasRunningOrQueued) s.pauseAll else s.resumeAll,
                                    style = TsumugiType.caption,
                                    color = if (hasRunningOrQueued) palette.label else palette.accentText
                                )
                            }

                            if (foregroundActive || hasRunningOrQueued) {
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(palette.accentSoft)
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(palette.accent)
                                    )
                                    Text(
                                        text = if (pt) "Ativo em 2º plano" else "Active in background",
                                        style = TsumugiType.micro,
                                        color = palette.accent
                                    )
                                }
                            }
                        }
                    }

                    items(queueGroups, key = { "q_${it.mediaId}" }) { group ->
                        val expanded = vm.expandedQueueWorks[group.mediaId] ?: (queueGroups.size == 1 || group.runningCount > 0)
                        DownloadWorkQueueCard(
                            group = group,
                            speeds = speeds,
                            expanded = expanded,
                            pt = pt,
                            onToggleExpand = { vm.expandedQueueWorks[group.mediaId] = !expanded },
                            onToggleWorkPause = {
                                if (group.hasActive) container.downloadManager.pauseWork(group.mediaId)
                                else container.downloadManager.resumeWork(group.mediaId)
                            },
                            onDeleteWork = {
                                deletePrompt = PendingDeletePrompt(
                                    title = if (pt) "Cancelar downloads da obra?" else "Cancel work downloads?",
                                    message = if (pt) {
                                        "Remover ${group.items.size} ${if (group.items.size == 1) "item" else "itens"} de \"${group.title}\" da fila?"
                                    } else {
                                        "Remove ${group.items.size} ${if (group.items.size == 1) "item" else "items"} of \"${group.title}\" from the queue?"
                                    },
                                    confirmLabel = if (pt) "Apagar" else "Delete",
                                    onConfirm = { container.downloadManager.deleteWork(group.mediaId, onlyQueue = true) }
                                )
                            },
                            onToggleItemPause = { item ->
                                if (item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.QUEUED) {
                                    container.downloadManager.pause(item.id)
                                } else {
                                    container.downloadManager.resume(item.id)
                                }
                            },
                            onDeleteItem = { item -> container.downloadManager.cancelAndDelete(item.id) }
                        )
                    }
                } else {
                    item(key = "queue_empty") {
                        QuietEmptyState(
                            icon = Icons.Outlined.DownloadForOffline,
                            title = s.noDownloadsTitle,
                            message = s.noDownloadsMsg
                        )
                    }
                }
            } else {
                if (completedGroups.isEmpty()) {
                    item(key = "completed_empty") {
                        QuietEmptyState(
                            icon = Icons.Outlined.DownloadDone,
                            title = s.noDownloadsTitle,
                            message = s.noDownloadsMsg
                        )
                    }
                } else {
                    item(key = "completed_summary") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(palette.surface)
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                val countText = if (pt) {
                                    "${completedGroups.size} ${if (completedGroups.size == 1) "obra salva" else "obras salvas"} · $totalStorageLabel"
                                } else {
                                    "${completedGroups.size} ${if (completedGroups.size == 1) "title saved" else "titles saved"} · $totalStorageLabel"
                                }
                                Text(countText, style = TsumugiType.caption, color = palette.labelSecondary)
                            }

                            if (completedReadIds.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(palette.destructive.copy(alpha = 0.14f))
                                        .clickable {
                                            deletePrompt = PendingDeletePrompt(
                                                title = if (pt) "Limpar itens concluídos?" else "Clear finished items?",
                                                message = if (pt) {
                                                    "Apagar ${completedReadIds.size} capítulos/episódios já lidos ou assistidos do armazenamento offline?"
                                                } else {
                                                    "Delete ${completedReadIds.size} already read/watched chapters or episodes from offline storage?"
                                                },
                                                confirmLabel = if (pt) "Limpar" else "Clear",
                                                onConfirm = { container.downloadManager.deleteDownloads(completedReadIds) }
                                            )
                                        }
                                        .padding(horizontal = 13.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = null,
                                        tint = palette.destructive,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (pt) "Limpar lidos" else "Clear read",
                                        style = TsumugiType.caption,
                                        color = palette.destructive
                                    )
                                }
                            }
                        }
                    }

                    items(completedGroups, key = { "c_${it.mediaId}" }) { group ->
                        val expanded = vm.expandedCompletedWorks[group.mediaId] ?: false
                        val readIdsInGroup = group.items
                            .filter { (it.mediaId to it.unitId) in completedUnits }
                            .map { it.id }
                        DownloadWorkCompletedCard(
                            group = group,
                            completedUnits = completedUnits,
                            readIdsInGroup = readIdsInGroup,
                            expanded = expanded,
                            pt = pt,
                            onToggleExpand = { vm.expandedCompletedWorks[group.mediaId] = !expanded },
                            onOpenWork = { onOpenDetails(group.mediaType, group.mediaId) },
                            onDeleteWork = {
                                deletePrompt = PendingDeletePrompt(
                                    title = if (pt) "Apagar downloads da obra?" else "Delete work downloads?",
                                    message = if (pt) {
                                        "Apagar todos os ${group.items.size} ${if (group.items.size == 1) "arquivo" else "arquivos"} de \"${group.title}\" (${formatBytes(group.totalBytes)})?"
                                    } else {
                                        "Delete all ${group.items.size} ${if (group.items.size == 1) "file" else "files"} of \"${group.title}\" (${formatBytes(group.totalBytes)})?"
                                    },
                                    confirmLabel = if (pt) "Apagar obra" else "Delete all",
                                    onConfirm = { container.downloadManager.deleteWork(group.mediaId, onlyCompleted = true) }
                                )
                            },
                            onDeleteReadInWork = {
                                deletePrompt = PendingDeletePrompt(
                                    title = if (pt) "Apagar itens lidos?" else "Delete read items?",
                                    message = if (pt) {
                                        "Apagar ${readIdsInGroup.size} itens já concluídos de \"${group.title}\"?"
                                    } else {
                                        "Delete ${readIdsInGroup.size} finished items from \"${group.title}\"?"
                                    },
                                    confirmLabel = if (pt) "Apagar lidos" else "Delete read",
                                    onConfirm = { container.downloadManager.deleteDownloads(readIdsInGroup) }
                                )
                            },
                            onDeleteItem = { item -> container.downloadManager.cancelAndDelete(item.id) }
                        )
                    }
                }
            }

            item(key = "bottom_pad") {
                Spacer(Modifier.navigationBarsPadding().height(12.dp))
            }
        }
    }

    deletePrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = { deletePrompt = null },
            containerColor = palette.surface,
            titleContentColor = palette.label,
            textContentColor = palette.labelSecondary,
            title = { Text(prompt.title, style = TsumugiType.headline) },
            text = { Text(prompt.message, style = TsumugiType.body) },
            confirmButton = {
                TextButton(
                    onClick = {
                        prompt.onConfirm()
                        deletePrompt = null
                    }
                ) {
                    Text(prompt.confirmLabel, color = palette.destructive, style = TsumugiType.bodyMedium)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletePrompt = null }) {
                    Text(s.cancel, color = palette.labelSecondary, style = TsumugiType.bodyMedium)
                }
            }
        )
    }

    if (showSettingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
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
                Text(s.downloadSettings, style = TsumugiType.headline, color = palette.label)

                Text(s.concurrent, style = TsumugiType.micro, color = palette.labelTertiary)
                SlidingSegmentedControl(
                    options = listOf(1 to "1", 2 to "2", 3 to "3"),
                    selected = settings.downloadConcurrency.coerceIn(1, 3),
                    onSelect = { n -> container.settingsStore.update { it.copy(downloadConcurrency = n) } }
                )

                DownloadSettingSwitch(
                    title = s.wifiOnlyTitle,
                    subtitle = s.wifiDownload,
                    checked = settings.downloadWifiOnly,
                    onCheckedChange = { v -> container.settingsStore.update { it.copy(downloadWifiOnly = v) } }
                )
                DownloadSettingSwitch(
                    title = s.cbz,
                    subtitle = s.cbzHint,
                    checked = settings.downloadMangaAsCbz,
                    onCheckedChange = { v -> container.settingsStore.update { it.copy(downloadMangaAsCbz = v) } }
                )
                DownloadSettingSwitch(
                    title = s.subtitleDownload,
                    subtitle = s.preferPt,
                    checked = settings.downloadSubtitles,
                    onCheckedChange = { v -> container.settingsStore.update { it.copy(downloadSubtitles = v) } }
                )
                DownloadSettingSwitch(
                    title = s.deleteAfter,
                    subtitle = s.deleteHint,
                    checked = settings.downloadDeleteAfterFinish,
                    onCheckedChange = { v -> container.settingsStore.update { it.copy(downloadDeleteAfterFinish = v) } }
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun DownloadWorkQueueCard(
    group: DownloadWorkGroup,
    speeds: Map<String, Long>,
    expanded: Boolean,
    pt: Boolean,
    onToggleExpand: () -> Unit,
    onToggleWorkPause: () -> Unit,
    onDeleteWork: () -> Unit,
    onToggleItemPause: (DownloadEntity) -> Unit,
    onDeleteItem: (DownloadEntity) -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val isAnimeWork = group.mediaId.startsWith("al-anime-") ||
        group.mediaId.startsWith("mal-anime-") ||
        group.mediaId.startsWith("kitsu-anime-") ||
        group.mediaId.startsWith("ext-anime|") ||
        group.mediaId.startsWith("yz-anime|")
    val kindLabel = when {
        group.mediaType == MediaType.MANGA -> s.catManga
        isAnimeWork -> s.catAnime
        group.items.size == 1 -> s.catMovies
        else -> s.catSeries
    }
    val unitPlural = if (group.mediaType == MediaType.MANGA) {
        if (pt) "caps" else "ch."
    } else {
        if (pt) {
            if (group.items.size == 1) "episódio" else "episódios"
        } else {
            if (group.items.size == 1) "episode" else "episodes"
        }
    }

    val subtitleText = buildString {
        append(kindLabel)
        append(" · ")
        if (group.runningCount > 0) {
            append("${group.runningCount}/${group.items.size} $unitPlural")
            if (group.activeSpeedBps > 0L) append(" · ${formatBytes(group.activeSpeedBps)}/s")
        } else if (group.queuedCount > 0) {
            append("${group.items.size} $unitPlural ")
            append(if (pt) "na fila" else "queued")
            if (group.totalBytes > 0L) append(" · ${formatBytes(group.totalBytes)}")
        } else if (group.failedCount > 0) {
            append("${group.failedCount} ${s.failed.lowercase(Locale.ROOT)}")
        } else {
            append("${group.items.size} $unitPlural · ${s.statusPaused}")
        }
    }
    val subtitleColor = when {
        group.failedCount > 0 && !group.hasActive -> palette.destructive
        group.runningCount > 0 -> palette.accent
        else -> palette.labelSecondary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TsumugiRadius.lg))
            .background(palette.surface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpand() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            WorkPosterThumb(group.mediaId, group.coverUrl, group.title, group.mediaType)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = group.title,
                    style = TsumugiType.bodyMedium,
                    color = palette.label,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitleText,
                    style = TsumugiType.micro,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleActionIcon(
                    icon = when {
                        group.hasActive -> Icons.Outlined.Pause
                        group.failedCount > 0 -> Icons.Outlined.Refresh
                        else -> Icons.Outlined.PlayArrow
                    },
                    contentDescription = if (group.hasActive) s.pause else s.resume,
                    containerColor = palette.surfaceElevated,
                    iconTint = palette.label,
                    onClick = onToggleWorkPause
                )
                CircleActionIcon(
                    icon = Icons.Outlined.DeleteOutline,
                    contentDescription = s.remove,
                    containerColor = palette.destructive.copy(alpha = 0.14f),
                    iconTint = palette.destructive,
                    onClick = onDeleteWork
                )
                CircleActionIcon(
                    icon = if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    containerColor = palette.surfaceElevated,
                    iconTint = palette.labelSecondary,
                    onClick = onToggleExpand
                )
            }
        }

        // Overall work progress bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(palette.fill)
        ) {
            val fraction = (group.overallProgress / 100f).coerceIn(if (group.hasActive) 0.04f else 0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(if (group.hasActive) palette.accent else palette.labelTertiary)
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                HorizontalDivider(color = palette.separator, thickness = 1.dp)
                Spacer(Modifier.height(4.dp))
                group.items.forEachIndexed { idx, item ->
                    if (idx > 0) {
                        HorizontalDivider(
                            color = palette.separator.copy(alpha = 0.6f),
                            thickness = 0.75.dp,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                    QueueUnitRow(
                        item = item,
                        speedBps = speeds[item.id] ?: 0L,
                        onTogglePause = { onToggleItemPause(item) },
                        onDelete = { onDeleteItem(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueUnitRow(
    item: DownloadEntity,
    speedBps: Long,
    onTogglePause: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val statusDetail = buildString {
        if (!item.error.isNullOrBlank()) {
            append(item.error)
        } else {
            when (item.status) {
                DownloadStatus.RUNNING -> {
                    if (item.itemsTotal > 0) {
                        val unit = if (item.kind == DownloadKind.MANGA_CHAPTER) s.page else "seg"
                        append("${item.itemsDone}/${item.itemsTotal} $unit · ${item.progress}%")
                    } else if (item.bytesTotal > 0L) {
                        append("${formatBytes(item.bytesDone)} / ${formatBytes(item.bytesTotal)} · ${item.progress}%")
                    } else {
                        append("${s.downloading} · ${item.progress}%")
                    }
                    if (speedBps > 0L) append(" · ${formatBytes(speedBps)}/s")
                }
                DownloadStatus.QUEUED -> append(s.queue)
                DownloadStatus.PAUSED -> append(s.statusPaused)
                DownloadStatus.FAILED -> append(s.failed)
                DownloadStatus.COMPLETED -> append(s.completed)
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = item.unitLabel,
                style = TsumugiType.subheadMedium,
                color = palette.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = statusDetail,
                style = TsumugiType.micro,
                color = when (item.status) {
                    DownloadStatus.FAILED -> palette.destructive
                    DownloadStatus.COMPLETED -> palette.success
                    else -> palette.labelSecondary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .clickable { onTogglePause() },
            contentAlignment = Alignment.Center
        ) {
            when (item.status) {
                DownloadStatus.RUNNING -> {
                    if (item.progress > 0) {
                        CircularProgressIndicator(
                            progress = { (item.progress / 100f).coerceIn(0.05f, 1f) },
                            modifier = Modifier.size(22.dp),
                            color = palette.accent,
                            trackColor = palette.fill,
                            strokeWidth = 2.4.dp
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = palette.accent,
                            strokeWidth = 2.4.dp
                        )
                    }
                }
                DownloadStatus.QUEUED -> Icon(
                    Icons.Outlined.Schedule,
                    contentDescription = s.pause,
                    tint = palette.labelTertiary,
                    modifier = Modifier.size(19.dp)
                )
                DownloadStatus.FAILED -> Icon(
                    Icons.Outlined.Refresh,
                    contentDescription = s.resume,
                    tint = palette.destructive,
                    modifier = Modifier.size(19.dp)
                )
                else -> Icon(
                    Icons.Outlined.PlayArrow,
                    contentDescription = s.resume,
                    tint = palette.accent,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable { onDelete() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Outlined.Close,
                contentDescription = s.cancel,
                tint = palette.labelSecondary,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun DownloadWorkCompletedCard(
    group: DownloadWorkGroup,
    completedUnits: Set<Pair<String, String>>,
    readIdsInGroup: List<String>,
    expanded: Boolean,
    pt: Boolean,
    onToggleExpand: () -> Unit,
    onOpenWork: () -> Unit,
    onDeleteWork: () -> Unit,
    onDeleteReadInWork: () -> Unit,
    onDeleteItem: (DownloadEntity) -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val isAnimeWork = group.mediaId.startsWith("al-anime-") ||
        group.mediaId.startsWith("mal-anime-") ||
        group.mediaId.startsWith("kitsu-anime-") ||
        group.mediaId.startsWith("ext-anime|") ||
        group.mediaId.startsWith("yz-anime|")
    val isSingleFile = group.items.size == 1 && group.mediaType == MediaType.VIDEO && !isAnimeWork
    val countLabel = when {
        isSingleFile -> "${s.catMovies} · " + (if (pt) "1 arquivo" else "1 file")
        group.mediaType == MediaType.MANGA -> {
            if (pt) "${s.catManga} · ${group.items.size} ${if (group.items.size == 1) "capítulo" else "capítulos"}"
            else "${s.catManga} · ${group.items.size} ${if (group.items.size == 1) "chapter" else "chapters"}"
        }
        isAnimeWork -> {
            if (pt) "${s.catAnime} · ${group.items.size} ${if (group.items.size == 1) "episódio" else "episódios"}"
            else "${s.catAnime} · ${group.items.size} ${if (group.items.size == 1) "episode" else "episodes"}"
        }
        else -> {
            if (pt) "${s.catSeries} · ${group.items.size} ${if (group.items.size == 1) "episódio" else "episódios"}"
            else "${s.catSeries} · ${group.items.size} ${if (group.items.size == 1) "episode" else "episodes"}"
        }
    }
    val sizeSuffix = if (group.totalBytes > 0L) " · ${formatBytes(group.totalBytes)}" else ""
    val readySuffix = if (isSingleFile) {
        if (pt) " · Pronto offline" else " · Ready offline"
    } else ""

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TsumugiRadius.lg))
            .background(palette.surface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { if (isSingleFile) onOpenWork() else onToggleExpand() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            WorkPosterThumb(group.mediaId, group.coverUrl, group.title, group.mediaType)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = group.title,
                    style = TsumugiType.bodyMedium,
                    color = palette.label,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$countLabel$sizeSuffix$readySuffix",
                    style = TsumugiType.micro,
                    color = palette.labelSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isSingleFile) {
                    CircleActionIcon(
                        icon = Icons.Outlined.PlayArrow,
                        contentDescription = s.watch,
                        containerColor = palette.accentSoft,
                        iconTint = palette.accent,
                        onClick = onOpenWork
                    )
                }
                CircleActionIcon(
                    icon = Icons.Outlined.DeleteOutline,
                    contentDescription = s.remove,
                    containerColor = palette.destructive.copy(alpha = 0.14f),
                    iconTint = palette.destructive,
                    onClick = onDeleteWork
                )
                if (!isSingleFile) {
                    CircleActionIcon(
                        icon = if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                        contentDescription = null,
                        containerColor = palette.surfaceElevated,
                        iconTint = palette.labelSecondary,
                        onClick = onToggleExpand
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = expanded && !isSingleFile,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(palette.accentSoft)
                            .clickable { onOpenWork() }
                            .padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (pt) "Abrir obra" else "Open title",
                            style = TsumugiType.caption,
                            color = palette.accent
                        )
                    }

                    if (readIdsInGroup.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(palette.destructive.copy(alpha = 0.14f))
                                .clickable { onDeleteReadInWork() }
                                .padding(vertical = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = palette.destructive,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (pt) "Apagar lidos (${readIdsInGroup.size})" else "Delete read (${readIdsInGroup.size})",
                                style = TsumugiType.caption,
                                color = palette.destructive
                            )
                        }
                    }
                }

                HorizontalDivider(color = palette.separator, thickness = 1.dp)

                group.items.forEachIndexed { idx, item ->
                    if (idx > 0) {
                        HorizontalDivider(
                            color = palette.separator.copy(alpha = 0.6f),
                            thickness = 0.75.dp
                        )
                    }
                    val isDone = (item.mediaId to item.unitId) in completedUnits
                    val formatTag = when {
                        item.kind == DownloadKind.VIDEO_HLS -> "HLS"
                        item.localPath?.endsWith(".cbz", ignoreCase = true) == true -> "CBZ"
                        else -> null
                    }
                    val meta = listOfNotNull(
                        item.bytesDone.takeIf { it > 0L }?.let(::formatBytes),
                        formatTag,
                        if (isDone) {
                            if (item.mediaType == MediaType.MANGA) (if (pt) "Lido" else "Read")
                            else (if (pt) "Visto" else "Watched")
                        } else null
                    ).joinToString(" · ")

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenWork() }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = item.unitLabel,
                                style = TsumugiType.subheadMedium,
                                color = if (isDone) palette.labelSecondary else palette.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable { onDeleteItem(item) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = s.remove,
                                tint = palette.labelSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkPosterThumb(
    mediaId: String,
    coverUrl: String?,
    title: String,
    mediaType: MediaType
) {
    val palette = LocalTsumugiPalette.current
    Box(
        modifier = Modifier
            .size(46.dp, 64.dp)
            .clip(RoundedCornerShape(TsumugiRadius.xs))
            .background(palette.fill),
        contentAlignment = Alignment.Center
    ) {
        val display = CoverFiles.display(mediaId, coverUrl)
        if (!display.isNullOrBlank()) {
            AsyncImage(
                model = display,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                mediaTypeIcon(mediaType),
                contentDescription = null,
                tint = palette.labelTertiary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun CircleActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String?,
    containerColor: androidx.compose.ui.graphics.Color,
    iconTint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(containerColor)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun DownloadSettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalTsumugiPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = TsumugiType.bodyMedium, color = palette.label)
            Text(subtitle, style = TsumugiType.micro, color = palette.labelSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = tsumugiSwitchColors()
        )
    }
}
