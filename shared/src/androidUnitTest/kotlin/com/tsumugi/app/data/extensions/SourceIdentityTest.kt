package com.tsumugi.app.data.extensions

import org.junit.Assert.*
import org.junit.Test

class SourceIdentityTest {
    private fun source(tag: String, id: Long) = RepoExtensionItem(
        "repo", "Example", "", false, "MangaFire", "pkg", "", "", null, tag, "1", false,
        sourceId = id, key = "repo:pkg:$tag"
    )

    @Test fun languageAndRegionAreDifferent() {
        assertEquals("Português (geral)", sourceLanguage("pt"))
        assertEquals("Português (BR)", sourceLanguage("PT_br"))
        assertNotEquals(sourceLanguage("pt"), sourceLanguage("pt-BR"))
        assertNotEquals(sourceLanguage("pt-PT"), sourceLanguage("pt-BR"))
    }

    @Test fun repeatedRecordsDoNotHideSeparateSources() {
        val pt = source("pt", 758400875161895515L)
        val br = source("pt-BR", 7842137233968841729L)
        assertEquals(listOf(pt, br), listOf(pt, br, br.copy()).uniqueSourceKeys())
    }

    @Test fun sameNameIsNotAnIdentity() {
        val br = source("pt-BR", 1)
        val other = br.copy(key = "repo:another:pt-br", pkg = "another", sourceId = 2)
        assertEquals(2, listOf(br, other).uniqueSourceKeys().size)
    }

    @Test fun mangaFireShowsOnceWhenBothWereEnabled() {
        val pt = source("pt", 758400875161895515L)
        val br = source("pt-BR", 7842137233968841729L)
        val raw = listOf(pt, br)
        assertEquals(listOf(br), raw.visibleSources(setOf(pt.key, br.key)))
        assertEquals(listOf(br), raw.reversed().visibleSources(emptySet()))
        assertEquals(listOf(pt), raw.visibleSources(setOf(pt.key)))
        assertEquals(pt, raw.first { it.key == pt.key })
    }

    @Test fun keepOtherLanguagesAndIndependentPackages() {
        val br = source("pt-BR", 1)
        val en = source("en", 2)
        val pt = source("pt", 3).copy(pkg = "other", apkKey = "repo:other")
        val all = listOf(br, en, pt)
        assertEquals(all, all.visibleSources(emptySet()))
    }
}
