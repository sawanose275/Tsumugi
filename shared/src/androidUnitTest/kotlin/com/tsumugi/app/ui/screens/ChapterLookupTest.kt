package com.tsumugi.app.ui.screens

import com.tsumugi.app.data.model.MangaChapter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterLookupTest {
    @Test fun staleLinkRetriesOriginalTitle() = runBlocking {
        val chapter = MangaChapter("c", "Chapter 1", sourceKind = "test", sourceName = "Test")
        val result = lookupChapters("Ichi the Witch", listOf("Madan no Ichi")) {
            if (it == "Ichi the Witch") throw java.io.IOException(eu.kanade.tachiyomi.network.HttpException(404))
            listOf(chapter)
        }
        assertEquals(listOf(chapter), result)
    }

    @Test(expected = eu.kanade.tachiyomi.network.HttpException::class)
    fun allMissingStillReportsFailure() {
        runBlocking {
            lookupChapters("Title", listOf("Alias")) { throw eu.kanade.tachiyomi.network.HttpException(404) }
        }
    }

    @Test fun lookupDeduplicatesAndStopsOnFirstMatch() = runBlocking {
        val queries = mutableListOf<String>()
        val chapter = MangaChapter("c", "Chapter 1", sourceKind = "test", sourceName = "Test")
        val result = lookupChapters("The Climber", listOf("the climber", " Kokou no Hito ", "Other")) {
            queries += it
            if (it == "Kokou no Hito") listOf(chapter) else emptyList()
        }
        assertEquals(listOf("The Climber", "Kokou no Hito"), queries)
        assertEquals(listOf(chapter), result)
    }

    @Test(expected = java.io.IOException::class)
    fun failureIsNotAnEmptyResult() {
        runBlocking { lookupChapters("Title", emptyList()) { throw java.io.IOException() } }
    }
}
