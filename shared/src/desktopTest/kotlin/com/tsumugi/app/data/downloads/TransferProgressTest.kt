package com.tsumugi.app.data.downloads

import com.tsumugi.app.data.local.DownloadEntity
import com.tsumugi.app.data.local.DownloadKind
import com.tsumugi.app.data.local.DownloadStatus
import com.tsumugi.app.data.model.MediaType
import org.junit.Assert.*
import org.junit.Test

class TransferProgressTest {
    @Test fun firstReportIsImmediateThenWritesAreSpaced() {
        assertTrue(shouldCheckpoint(null, 15))
        assertFalse(shouldCheckpoint(15, 2014))
        assertTrue(shouldCheckpoint(15, 2015))
    }

    @Test fun liveValuesOnlyAffectRunningTransfers() {
        val item = DownloadEntity("id", DownloadKind.MANGA_CHAPTER, "book", MediaType.MANGA,
            "Book", unitId = "1", unitLabel = "Chapter", sourceName = "source", url = "1",
            status = DownloadStatus.RUNNING)
        val report = TransferProgress(40, 200, 500, 2, 5)
        assertEquals(item.copy(progress = 40, bytesDone = 200, bytesTotal = 500,
            itemsDone = 2, itemsTotal = 5), report.applyTo(item))
        for (status in DownloadStatus.values().filter { it != DownloadStatus.RUNNING }) {
            val other = item.copy(status = status)
            assertSame(other, report.applyTo(other))
        }
    }
}
