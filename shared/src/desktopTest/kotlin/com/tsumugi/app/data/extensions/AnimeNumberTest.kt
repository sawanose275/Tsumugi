package com.tsumugi.app.data.extensions

import org.junit.Assert.assertEquals
import org.junit.Test

class AnimeNumberTest {
    @Test fun animeFireResetsEpisodeNumbersWithinEachSeason() {
        val counts = listOf(25, 12, 22, 28)
        val numbers = counts.flatMapIndexed { index, size ->
            (1..size).map { animeNumber("T${index + 1} E$it - Título", it.toFloat(), 1) }
        }
        assertEquals(87, numbers.distinct().size)
        assertEquals(counts, numbers.groupingBy { it.season }.eachCount().values.toList())
    }

    @Test fun prefixedEpisodesOverrideAbsoluteNumber() {
        listOf("T4 E01 - Do Outro Lado", "S04E01", "Season 4 Episode 1", "4x01", "4ª Temporada - Episódio 01")
            .forEach { assertEquals(it, AnimeNumber(4, 1), animeNumber(it, 60f, 60)) }
    }

    @Test fun preservesFallbacksAndSpecials() {
        assertEquals(AnimeNumber(3, 7), animeNumber("Sem número", 7f, 2, 3))
        assertEquals(AnimeNumber(1, 8), animeNumber("Título", -1f, 8))
        assertEquals(AnimeNumber(0, 2), animeNumber("S00E02", 2f, 2))
        assertEquals(3, animeSeason("The Apothecary Diaries Season 3"))
    }
}
