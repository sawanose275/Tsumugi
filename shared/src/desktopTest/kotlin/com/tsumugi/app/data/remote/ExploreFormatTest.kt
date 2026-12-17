package com.tsumugi.app.data.remote

import com.tsumugi.app.data.model.*
import org.junit.Assert.*
import org.junit.Test

class ExploreFormatTest {
    private val manga = CatalogItem("1", MediaType.MANGA, source = "anilist", title = "Test",
        format = "MANGA", countryOfOrigin = "JP", readingSubtype = ReadingSubtype.MANGA)

    @Test fun originAndFormat() {
        assertTrue(manga.matchesExploreFormat())
        for (country in listOf("KR", "CN", "TW", null)) {
            assertFalse(manga.copy(countryOfOrigin = country).matchesExploreFormat())
        }
        assertFalse(manga.copy(format = "NOVEL").matchesExploreFormat())
        assertTrue(manga.copy(type = MediaType.VIDEO, countryOfOrigin = "KR").matchesExploreFormat())
    }

    @Test fun kitsuNeedsJapaneseMetadata() {
        assertTrue(isKitsuManga("manga", setOf("ja_jp", "en_us")))
        assertFalse(isKitsuManga("manga", setOf("ko_kr", "ja_jp")))
        assertFalse(isKitsuManga("manga", setOf("zh_cn")))
        assertFalse(isKitsuManga("manhwa", setOf("ja_jp")))
        assertFalse(isKitsuManga("manga", emptySet()))
    }
}
