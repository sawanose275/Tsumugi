package com.tsumugi.app.ui.screens

import com.tsumugi.app.data.local.ProgressEntity
import com.tsumugi.app.data.local.UnitStateEntity
import com.tsumugi.app.data.model.MediaType
import org.junit.Assert.*
import org.junit.Test

class ChapterListTest {
    private val current = ProgressEntity("book", MediaType.MANGA, "Book", chapterId = "2",
        unitLabel = "Cap. 2", position = 0, duration = 20, percent = 5, updatedAt = 20)

    @Test fun onlyCurrentChapterShowsPage() {
        val old = UnitStateEntity("book", "1", position = 1, updatedAt = 10)
        assertNull(currentReadingPage("1", old, current))
        assertEquals(1L, currentReadingPage("2", null, current))
        assertTrue(completedUnits(listOf(old), current).isEmpty())
    }

    @Test fun completedAndManuallyClearedChaptersDoNotShowPage() {
        val read = UnitStateEntity("book", "2", completed = true, updatedAt = 10)
        assertNull(currentReadingPage("2", read, current))
        assertNull(currentReadingPage("2", read.copy(completed = false, updatedAt = 21), current))
        assertEquals(setOf("2"), completedUnits(listOf(read), current))
    }

    @Test fun restoredFinalPageRespectsLaterManualChanges() {
        val last = current.copy(position = 19, percent = 100)
        assertEquals(setOf("2"), completedUnits(emptyList(), last))
        assertTrue(completedUnits(listOf(UnitStateEntity("book", "2", updatedAt = 21)), last).isEmpty())
    }

    @Test fun onlyRemoveTrailingSourceCredit() {
        assertEquals("Texto.", synopsisText("Texto.\n\n(Source: VIZ Media) "))
        assertEquals("Texto (Fonte: A) continua.", synopsisText("Texto (Fonte: A) continua."))
    }
}
