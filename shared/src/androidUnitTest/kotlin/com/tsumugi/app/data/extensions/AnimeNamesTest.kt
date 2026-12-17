package com.tsumugi.app.data.extensions
import org.junit.Assert.*
import org.junit.Test

class AnimeNamesTest {
    @Test fun rejectsWrongFranchise() {
        val names = AnimeNames("Black Clover 2nd Season", emptyList())
        assertFalse(names.matches("The Unparalleled Black & White"))
        assertFalse(names.matches("Mugyutto! Black Clover"))
        assertTrue(names.matches("Black Clover"))
        assertEquals(2, names.season)
    }
    @Test fun recognizesLocalizedVariants() {
        val names = AnimeNames("Frieren: Beyond Journey’s End", listOf("Sousou no Frieren"))
        assertTrue(names.matches("Frieren: Beyond Journey's End"))
        assertTrue(names.matches("Sousou no Frieren (Dublado)"))
        assertTrue(names.matches("Frieren"))
        assertEquals(-1, names.rank("Sousou no Frieren 2nd Season", 1))
    }
    @Test fun resolvesSeasonTitle() {
        val names = AnimeNames("The Apothecary Diaries Season 3", emptyList())
        assertEquals("The Apothecary Diaries", names.queries.first())
        assertEquals(3, names.season)
    }

    @Test fun movieDoesNotCollapseToParentSeries() {
        val gintama = AnimeNames("Gintama: THE VERY FINAL", listOf("Gintama: THE FINAL"), isMovie = true)
        assertFalse(gintama.matches("Gintama"))
        assertTrue(gintama.matches("Gintama: THE VERY FINAL"))
        assertTrue(gintama.scoreCinemetaMatch("Gintama: The Final", "2021", "2021", candidateIsMovie = true) > 0)
        assertEquals(-1, gintama.scoreCinemetaMatch("Gintama the Movie: The Final Chapter - Be Forever Yorozuya", "2013", "2021", candidateIsMovie = true))

        val violet = AnimeNames("Violet Evergarden: the Movie", emptyList(), isMovie = true)
        assertFalse(violet.matches("Violet Evergarden"))
        assertTrue(violet.scoreCinemetaMatch("Violet Evergarden: The Movie", "2020", "2020", candidateIsMovie = true) > 0)
        assertEquals(-1, violet.scoreCinemetaMatch("Violet Evergarden: Eternity and the Auto Memory Doll", "2019", "2020", candidateIsMovie = true))
    }

    @Test fun yourNameRejects1991DramaAndMatches2016Movie() {
        val yourName = AnimeNames("Your Name.", listOf("Kimi no Na wa.", "君の名は。"), isMovie = true)
        assertEquals(-1, yourName.scoreCinemetaMatch("Kimi no na wa", "1991", "2016", candidateIsMovie = false))
        assertTrue(yourName.scoreCinemetaMatch("Your Name.", "2016", "2016", candidateIsMovie = true) >= 130)
    }

    @Test fun silentVoiceAndLookBackMatchRightMovie() {
        val silentVoice = AnimeNames("A Silent Voice", listOf("Koe no Katachi"), isMovie = true)
        assertTrue(silentVoice.scoreCinemetaMatch("A Silent Voice: The Movie", "2016", "2016", candidateIsMovie = true) >= 130)

        val lookBack = AnimeNames("LOOK BACK", listOf("Look Back"), isMovie = true)
        assertTrue(lookBack.scoreCinemetaMatch("Look Back", "2024", "2024", candidateIsMovie = true) >= 130)
        assertEquals(-1, lookBack.scoreCinemetaMatch("Look Back", "2026", "2024", candidateIsMovie = true))

        val yorozuya = AnimeNames("Gintama: The Final Chapter - Be Forever Yorozuya", emptyList(), isMovie = true)
        assertTrue(yorozuya.scoreCinemetaMatch("Gintama the Movie: The Final Chapter - Be Forever Yorozuya", "2013", "2013", candidateIsMovie = true) >= 130)
    }

    @Test fun multiSeasonSeriesStillMatchesOngoingRange() {
        val aot = AnimeNames("Attack on Titan Season 3", listOf("Shingeki no Kyojin Season 3"), isMovie = false)
        assertTrue(aot.scoreCinemetaMatch("Attack on Titan", "2013–2023", "2018", candidateIsMovie = false) > 0)
    }
}