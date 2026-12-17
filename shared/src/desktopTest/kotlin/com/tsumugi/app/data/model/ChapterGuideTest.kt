package com.tsumugi.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterGuideTest {
    private fun ch(id: String, number: String? = null, title: String = id) =
        MangaChapter(id, title, number, sourceKind = "test", sourceName = "test")

    @Test fun countsEditionsOnceAndKeepsTheOpenedVersion() {
        val guide = ChapterGuide(listOf(ch("a", "02"), ch("b", "2.0"), ch("c", "1")))
        assertEquals(2, guide.count)
        assertEquals(3, guide.editions.size)
        assertEquals("b", guide.chapters("b").first().id)
        assertEquals("b", guide.chapters(read = setOf("b")).first().id)
        assertEquals(listOf("c", "b"), guide.readingOrder(guide.chapters(), guide.editions[1]).map { it.id })
    }

    @Test fun keepsFractionalExtrasAndDoesNotFillGaps() {
        val guide = ChapterGuide(listOf(ch("Capítulo 392: Capítulo 392.5"), ch("Ch. 392"),
            ch("Vol.2 Ch.392,50"), ch("Capítulo 01"), ch("Extra"), ch("Prólogo")))
        assertEquals(5, guide.count)
        assertEquals("392.5", guide.chapters().first().chapterNumber)
    }

    @Test fun repeatedLinksAndSeparateVolumes() {
        val guide = ChapterGuide(listOf(ch("Vol. 2 Ch. 1"), ch("Vol. 1 Ch. 1"), ch("Vol. 1 Ch. 1")))
        assertEquals(2, guide.count)
        assertEquals(2, guide.editions.size)
    }

    @Test fun keepsPartsAndLetteredChapters() {
        val guide = ChapterGuide(listOf(ch("Ch. 4 Parte 1"), ch("Ch. 4 Parte 2"),
            ch("Ch. 3a"), ch("Ch. 3b")))
        assertEquals(4, guide.count)
    }
}
