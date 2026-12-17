package com.tsumugi.app.data.downloads

import com.tsumugi.app.data.local.DownloadEntity
import com.tsumugi.app.data.local.DownloadKind
import com.tsumugi.app.data.local.DownloadStatus
import com.tsumugi.app.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadGroupsTest {

    private fun entity(
        id: String,
        mediaId: String,
        title: String,
        unitLabel: String,
        status: DownloadStatus,
        progress: Int = 0,
        bytesDone: Long = 0L,
        sortOrder: Long = 1L,
        completedAt: Long = 0L,
        mediaType: MediaType = MediaType.MANGA
    ) = DownloadEntity(
        id = id,
        kind = if (mediaType == MediaType.MANGA) DownloadKind.MANGA_CHAPTER else DownloadKind.VIDEO_DIRECT,
        mediaId = mediaId,
        mediaType = mediaType,
        title = title,
        unitId = id,
        unitLabel = unitLabel,
        sourceName = "Test",
        url = "https://example.com/$id",
        status = status,
        progress = progress,
        bytesDone = bytesDone,
        sortOrder = sortOrder,
        completedAt = completedAt
    )

    @Test
    fun groupsQueueByWorkAndPrioritizesRunningWorks() {
        val items = listOf(
            entity("a1", "m1", "Frieren", "Ep 1", DownloadStatus.QUEUED, sortOrder = 1, mediaType = MediaType.VIDEO),
            entity("b1", "m2", "Kagurabachi", "Cap. 142", DownloadStatus.RUNNING, progress = 60, bytesDone = 5_000, sortOrder = 2),
            entity("b2", "m2", "Kagurabachi", "Cap. 143", DownloadStatus.QUEUED, progress = 0, sortOrder = 3),
            entity("a2", "m1", "Frieren", "Ep 2", DownloadStatus.PAUSED, sortOrder = 4, mediaType = MediaType.VIDEO)
        )
        val groups = groupDownloadsByWork(items, speeds = mapOf("b1" to 2_400_000L))
        assertEquals(2, groups.size)
        assertEquals("Kagurabachi", groups[0].title)
        assertEquals(2, groups[0].items.size)
        assertEquals(1, groups[0].runningCount)
        assertEquals(1, groups[0].queuedCount)
        assertEquals(30, groups[0].overallProgress)
        assertEquals(2_400_000L, groups[0].activeSpeedBps)
        assertTrue(groups[0].hasActive)

        assertEquals("Frieren", groups[1].title)
        assertEquals(0, groups[1].runningCount)
        assertEquals(1, groups[1].queuedCount)
        assertEquals(1, groups[1].pausedCount)
    }

    @Test
    fun groupsCompletedByWorkSortedByMostRecent() {
        val items = listOf(
            entity("c1", "m1", "Kagurabachi", "Cap. 1", DownloadStatus.COMPLETED, progress = 100, bytesDone = 10_000, completedAt = 100),
            entity("c2", "m1", "Kagurabachi", "Cap. 2", DownloadStatus.COMPLETED, progress = 100, bytesDone = 12_000, completedAt = 300),
            entity("c3", "m2", "Your Name.", "Filme", DownloadStatus.COMPLETED, progress = 100, bytesDone = 500_000, completedAt = 200, mediaType = MediaType.VIDEO)
        )
        val groups = groupDownloadsByWork(items, sortByLatestCompleted = true)
        assertEquals(2, groups.size)
        assertEquals("Kagurabachi", groups[0].title)
        assertEquals(22_000L, groups[0].totalBytes)
        assertEquals(100, groups[0].overallProgress)
        assertFalse(groups[0].hasActive)
        assertEquals("Cap. 2", groups[0].items.first().unitLabel)
        assertEquals("Your Name.", groups[1].title)
    }
}
