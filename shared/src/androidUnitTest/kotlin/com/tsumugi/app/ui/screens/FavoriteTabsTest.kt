package com.tsumugi.app.ui.screens

import com.tsumugi.app.data.local.*
import com.tsumugi.app.data.model.*
import com.tsumugi.app.ui.theme.TsumugiI18n
import org.junit.Assert.*
import org.junit.Test

class FavoriteTabsTest {
    private val books = listOf("a", "b").map {
        LibraryEntity(id = it, type = MediaType.MANGA, title = it, source = "test")
    }
    private val categories = listOf(CategoryEntity(1, "Weekly"), CategoryEntity(2, "Later"))
    private fun tabs(settings: AppSettings = AppSettings()) = favoriteTabs(
        books, categories, mapOf(1L to setOf("a", "removed")), emptyMap(), settings,
        TsumugiI18n.forLanguage(AppLanguage.PT_BR)
    )
    @Test fun unfiledTitlesRemainAccessible() {
        assertEquals(listOf("unfiled", "cat:1", "cat:2"), tabs().map { it.key })
        assertEquals(setOf("b"), tabs().first().ids)
        assertEquals(setOf("a"), tabs()[1].ids)
    }
    @Test fun defaultTabVisibleWithoutCustomCategories() {
        val prefs = AppSettings()
        val result = favoriteTabs(books, emptyList(), emptyMap(), emptyMap(), prefs,
            TsumugiI18n.forLanguage(AppLanguage.PT_BR))
        assertEquals("Padrão", result.single().title)
        assertEquals(setOf("a", "b"), result.single().ids)
        assertTrue(showFavoriteTabs(result, prefs))
        assertFalse(showFavoriteTabs(result, prefs.copy(libraryShowCategoryTabs = false)))
    }
    @Test fun emptyLibraryStillHasDefaultTab() {
        val result = favoriteTabs(emptyList(), emptyList(), emptyMap(), emptyMap(),
            AppSettings(hideEmptyFavorites = true), TsumugiI18n.forLanguage(AppLanguage.PT_BR))
        assertEquals("Padrão", result.single().title)
        assertTrue(result.single().ids.isEmpty())
    }
    @Test fun hidingDefaultKeepsCustomCategoriesAndRestoresUnfiled() {
        val hidden = AppSettings(libraryShowDefaultTab = false)
        assertEquals(listOf("cat:1", "cat:2"), tabs(hidden).map { it.key })
        assertTrue(showFavoriteTabs(tabs(hidden.copy(hideEmptyFavorites = true)), hidden))
        assertEquals(setOf("b"), tabs(hidden.copy(libraryShowDefaultTab = true)).first().ids)
    }
    @Test fun hidingOnlyTabKeepsBooksWithoutTabBar() {
        val prefs = AppSettings(libraryShowDefaultTab = false)
        val result = favoriteTabs(books, emptyList(), emptyMap(), emptyMap(), prefs,
            TsumugiI18n.forLanguage(AppLanguage.PT_BR))
        assertFalse(showFavoriteTabs(result, prefs))
        assertEquals(setOf("a", "b"), result.single().ids)
    }
    @Test fun optionalMediaTabsIgnoreRetiredPlannedKey() {
        val result = tabs(AppSettings(hideEmptyFavorites = true, favoriteExtraTabs = setOf("manga", "planned")))
        assertEquals(listOf("unfiled", "cat:1", "manga"), result.map { it.key })
        assertEquals(2, result.last().ids.size)
    }
    @Test fun hideCategories() {
        assertEquals(2, tabs(AppSettings(libraryShowCategoryTabs = false)).single().ids.size)
    }
    @Test fun separateLayoutPreferences() {
        val prefs = AppSettings(favoriteLayouts = mapOf("cat:1" to FavoriteLayout(columns = 4, sort = LibrarySortBy.TITLE)))
        assertEquals(4, prefs.layoutFor("cat:1").columns)
        assertEquals(3, prefs.layoutFor("cat:2").columns)
        assertEquals(LibrarySortBy.RECENT, prefs.layoutFor("cat:2").sort)
    }
}
