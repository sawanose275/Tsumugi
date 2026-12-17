package com.tsumugi.app.data.extensions

import eu.kanade.tachiyomi.animesource.model.AnimeFilter as A
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.source.model.Filter as M
import eu.kanade.tachiyomi.source.model.FilterList
import org.junit.Assert.*
import org.junit.Test
import org.koitharu.kotatsu.parsers.model.*

class SourceFiltersTest {
    @Test fun mangaGroupsKeepNativeObjectsAndRestoreDefaults() {
        val first = object : M.TriState("Drama") {}
        val second = object : M.TriState("Drama") {}
        val group = object : M.Group<M.TriState>("Tags", listOf(first, second)) {}
        val check = object : M.CheckBox("Completed", true) {}
        val name = object : M.Text("Author") {}
        val choices = object : M.Select<String>("Format", arrayOf("All", "Webtoon")) {}
        val sort = object : M.Sort("Order", arrayOf("Latest", "Score")) {}
        val options = RepoOptions(true, manga = FilterList(M.Header("Header"), group, check, name, choices, sort))
        val keys = options.fields
        options.apply(mapOf(keys[1].children[0].key to "1", keys[1].children[1].key to "2",
            keys[2].key to "false", keys[3].key to "Test", keys[4].key to "1", keys[5].key to "1:true"))
        assertTrue(first.isIncluded() && second.isExcluded())
        assertFalse(check.state)
        assertEquals("Test", name.state)
        assertEquals(1, choices.state)
        assertEquals(M.Sort.Selection(1,true), sort.state)
        options.apply(emptyMap())
        assertTrue(first.isIgnored() && second.isIgnored() && check.state)
        assertNull(sort.state)
        assertEquals("", name.state)
    }

    @Test fun animeSortAndGenreWorkTogether() {
        val tag = object : A.TriState("Action") {}
        val order = object : A.Sort("Sort", arrayOf("Latest", "Score")) {}
        val options = RepoOptions(false, anime = AnimeFilterList(A.Separator(), tag, order))
        options.apply(mapOf(options.fields[1].key to "1", options.fields[2].key to "0:false"))
        assertTrue(tag.isIncluded())
        assertEquals(A.Sort.Selection(0, false), order.state)
    }

    @OptIn(org.koitharu.kotatsu.parsers.InternalParsersApi::class)
    @Test fun kotatsuUsesAllTagsAndYearRange() {
        val source = object : MangaSource { override val name = "Test" }
        val tags = (1..80).map { MangaTag("Genre $it", "$it", source) }.toSet()
        val opts = MangaListFilterOptions(availableTags = tags, availableStates = setOf(MangaState.ONGOING))
        val filters = ExternalSourceBrowseOptions(emptyList(), opts, null).filter(mapOf(
            "tag/80" to "1", "tag/13" to "2", "from" to "2010", "to" to "2020", "state/ONGOING" to "true"
        ), "Title")
        assertEquals("80",filters.tags.single().key)
        assertEquals("13",filters.tagsExclude.single().key)
        assertEquals(2010,filters.yearFrom)
        assertEquals(2020,filters.yearTo)
        assertEquals(MangaState.ONGOING,filters.states.single())
    }
}
