package com.tsumugi.app.ui.screens

import com.tsumugi.app.data.local.HistoryEntity
import com.tsumugi.app.data.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryDetailTest {
    private val book = HistoryEntity("id", "book", MediaType.MANGA, "Livro",
        unitLabel = "Cap. 8 · Pág. 19/20", percent = 95)

    @Test fun mangaKeepsPageUntilLastPage() {
        assertEquals("Cap. 8 · Pág. 19/20", historyDetail(book))
        assertEquals("Cap. 8", historyDetail(book.copy(unitLabel = "Cap. 8 · Pág. 20/20", percent = 100)))
    }

    @Test fun episodeKeepsNumberAfterCompletion() {
        val episode = book.copy(mediaType = MediaType.VIDEO, title = "Série",
            unitLabel = "Série · T1 · E2 · 18:00 / 20:00", percent = 90)
        assertEquals("T1 · E2 · 18:00", historyDetail(episode))
        assertEquals("T1 · E2", historyDetail(episode.copy(percent = 100)))
    }

    @Test fun movieDoesNotRepeatTitle() {
        assertEquals("", historyDetail(book.copy(mediaType = MediaType.VIDEO, unitLabel = book.title)))
    }
}
