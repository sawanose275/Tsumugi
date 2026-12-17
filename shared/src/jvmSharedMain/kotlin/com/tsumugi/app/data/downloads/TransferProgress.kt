package com.tsumugi.app.data.downloads

import com.tsumugi.app.data.local.DownloadEntity
import com.tsumugi.app.data.local.DownloadStatus

internal fun shouldCheckpoint(last: Long?, now: Long): Boolean =
    last == null || now - last >= 2_000L

internal data class TransferProgress(
    val percent: Int, val done: Long, val total: Long, val parts: Int = 0, val count: Int = 0
) {
    fun applyTo(item: DownloadEntity): DownloadEntity =
        if (item.status != DownloadStatus.RUNNING) item else item.copy(
            progress = percent, bytesDone = done, bytesTotal = total,
            itemsDone = parts, itemsTotal = count
        )
}
