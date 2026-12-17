package com.tsumugi.app.data.downloads

import com.tsumugi.app.data.local.DownloadEntity
import com.tsumugi.app.data.local.DownloadStatus
import com.tsumugi.app.data.model.MediaType

data class DownloadWorkGroup(
    val mediaId: String,
    val title: String,
    val coverUrl: String?,
    val mediaType: MediaType,
    val items: List<DownloadEntity>,
    val totalBytes: Long,
    val activeSpeedBps: Long,
    val runningCount: Int,
    val queuedCount: Int,
    val pausedCount: Int,
    val failedCount: Int,
    val completedCount: Int,
    val overallProgress: Int
) {
    val hasActive: Boolean get() = runningCount > 0 || queuedCount > 0
    val hasResumable: Boolean get() = pausedCount > 0 || failedCount > 0
}

/**
 * Groups flat [DownloadEntity] rows by [DownloadEntity.mediaId] so each title renders as a
 * single expandable card in the Downloads tab with aggregate progress, speed, size, and batch actions.
 */
fun groupDownloadsByWork(
    items: List<DownloadEntity>,
    speeds: Map<String, Long> = emptyMap(),
    sortByLatestCompleted: Boolean = false
): List<DownloadWorkGroup> {
    if (items.isEmpty()) return emptyList()
    val grouped = items.groupBy { it.mediaId }.map { (mediaId, groupItems) ->
        val ordered = if (sortByLatestCompleted) {
            groupItems.sortedByDescending { it.completedAt }
        } else {
            groupItems.sortedWith(
                compareBy<DownloadEntity> { statusPriority(it.status) }.thenBy { it.sortOrder }
            )
        }
        val first = ordered.first()
        var running = 0
        var queued = 0
        var paused = 0
        var failed = 0
        var completed = 0
        var bytes = 0L
        var speed = 0L
        var progressSum = 0
        ordered.forEach { item ->
            when (item.status) {
                DownloadStatus.RUNNING -> running++
                DownloadStatus.QUEUED -> queued++
                DownloadStatus.PAUSED -> paused++
                DownloadStatus.FAILED -> failed++
                DownloadStatus.COMPLETED -> completed++
            }
            bytes += maxOf(item.bytesDone, item.bytesTotal)
            if (item.status == DownloadStatus.RUNNING) {
                speed += speeds[item.id] ?: 0L
            }
            progressSum += if (item.status == DownloadStatus.COMPLETED) 100 else item.progress.coerceIn(0, 100)
        }
        val avgProgress = (progressSum / ordered.size).coerceIn(0, 100)
        DownloadWorkGroup(
            mediaId = mediaId,
            title = first.title,
            coverUrl = ordered.firstNotNullOfOrNull { it.coverUrl?.takeIf(String::isNotBlank) },
            mediaType = first.mediaType,
            items = ordered,
            totalBytes = bytes,
            activeSpeedBps = speed,
            runningCount = running,
            queuedCount = queued,
            pausedCount = paused,
            failedCount = failed,
            completedCount = completed,
            overallProgress = avgProgress
        )
    }

    return if (sortByLatestCompleted) {
        grouped.sortedByDescending { g -> g.items.maxOfOrNull { it.completedAt } ?: 0L }
    } else {
        grouped.sortedWith(
            compareByDescending<DownloadWorkGroup> { it.runningCount > 0 }
                .thenByDescending { it.queuedCount > 0 }
                .thenBy { g -> g.items.minOfOrNull { it.sortOrder } ?: Long.MAX_VALUE }
        )
    }
}

private fun statusPriority(status: DownloadStatus): Int = when (status) {
    DownloadStatus.RUNNING -> 0
    DownloadStatus.QUEUED -> 1
    DownloadStatus.PAUSED -> 2
    DownloadStatus.FAILED -> 3
    DownloadStatus.COMPLETED -> 4
}
