package com.tsumugi.app.data.model

import org.junit.Assert.*
import org.junit.Test

class EpisodeGuideTest {
    private fun ep(s: Int, e: Int) = EpisodeItem("$s:$e", "Episode", s, e)
    private val guide = EpisodeGuide(listOf(ep(0, 1), ep(2, 1), ep(1, 2), ep(1, 1)))

    @Test fun specialsLastEvenWhenSourceIsUnsorted() {
        assertEquals(listOf(1, 2, 0), guide.bySeason.keys.toList())
        assertEquals(1, guide.initialSeason(null, null))
        assertEquals(ep(1, 1), guide.resume(1, null, emptySet()))
    }
    @Test fun previousSpecialDoesNotTakeOver() {
        assertEquals(1, guide.initialSeason(0, "0:1"))
        assertEquals(ep(1, 2), guide.resume(1, "0:1", setOf("1:1")))
    }
    @Test fun explicitSeasonBeatsUnrelatedProgress() {
        assertEquals(2, guide.initialSeason(2, "1:2"))
        assertEquals(ep(2, 1), guide.resume(2, "1:2", emptySet()))
        assertEquals(ep(1, 1), guide.resume(1, "2:1", emptySet()))
    }
    @Test fun validProgressAndMissingSeason() {
        assertEquals(2, guide.initialSeason(null, "2:1"))
        assertEquals(2, guide.initialSeason(3, "2:1"))
        assertEquals(3, EpisodeGuide(listOf(ep(0, 1), ep(3, 1))).initialSeason(null, null))
    }
    @Test fun continueAcrossSeasonsButNotIntoSpecials() {
        assertEquals(ep(2, 1), guide.resume(1, "1:2", setOf("1:2")))
        assertEquals(ep(2, 1), guide.resume(2, "2:1", setOf("2:1")))
        assertEquals(ep(0, 1), guide.resume(0, "2:1", emptySet()))
    }
    @Test fun specialsOnlyAndMovies() {
        assertEquals(0, EpisodeGuide(listOf(ep(0, 1))).initialSeason(null, null))
        assertNull(EpisodeGuide(emptyList()).resume(1, null, emptySet()))
    }
}
