package com.tsumugi.app.ui

import com.tsumugi.app.data.local.TsumugiBackupPayload
import com.tsumugi.app.data.model.AppThemePreset
import com.tsumugi.app.data.model.CatalogShelf
import com.tsumugi.app.data.model.MediaTabs
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TabStateStoreTest {

    @Test
    fun scrollAnchorClampsAndResets() {
        val anchor = ScrollAnchor()
        anchor.update(12, 340)
        assertEquals(12, anchor.index)
        assertEquals(340, anchor.offset)

        anchor.update(-5, -10)
        assertEquals(0, anchor.index)
        assertEquals(0, anchor.offset)

        anchor.update(7, 88)
        anchor.reset()
        assertEquals(0, anchor.index)
        assertEquals(0, anchor.offset)
    }

    @Test
    fun libraryTabStatePreservesPerTabAnchorsAndFilters() {
        val state = LibraryTabState()
        state.tab = MediaTabs.MANGA
        state.selectedCategoryId = 42L
        state.filterStarted = true
        state.filterDownloaded = true
        state.query = "frieren"

        state.listAnchorFor(MediaTabs.MANGA).update(8, 120)
        state.listAnchorFor(MediaTabs.ANIME).update(3, 45)
        state.setPagerPage(MediaTabs.MANGA, 2)

        assertEquals(8, state.listAnchorFor(MediaTabs.MANGA).index)
        assertEquals(120, state.listAnchorFor(MediaTabs.MANGA).offset)
        assertEquals(3, state.listAnchorFor(MediaTabs.ANIME).index)
        assertEquals(2, state.pagerPageFor(MediaTabs.MANGA))
        assertEquals(0, state.pagerPageFor(MediaTabs.ANIME))

        assertFalse(state.didPagerSignatureChange(MediaTabs.MANGA, "2|3|a,b,c"))
        assertFalse(state.didPagerSignatureChange(MediaTabs.MANGA, "2|3|a,b,c"))
        assertTrue(state.didPagerSignatureChange(MediaTabs.MANGA, "3|3|a,b,c"))

        state.clearSheetFilters()
        assertFalse(state.filterDownloaded)
        assertFalse(state.filterStarted)
        assertEquals("frieren", state.query)
        assertEquals(MediaTabs.MANGA, state.tab)

        state.clearAllFilters()
        assertEquals("", state.query)
        assertNull(state.selectedCategoryId)
        assertEquals(MediaTabs.ALL, state.tab)
    }

    @Test
    fun discoverTabStateKeepsShelvesOnReentryAndClearsOnlyOnSignatureChange() {
        val state = DiscoverTabState()
        val shelf = CatalogShelf(id = "trending", title = "Em alta", categoryKey = MediaTabs.ANIME, items = emptyList())
        state.category = MediaTabs.ANIME
        state.shelvesByCategory[MediaTabs.ANIME] = listOf(shelf)
        state.listAnchorFor(MediaTabs.ANIME).update(4, 210)
        state.rowAnchorFor("anime_trending").update(6, 50)

        assertFalse(state.syncSignature("sig-1"))
        assertEquals(1, state.shelvesByCategory[MediaTabs.ANIME]?.size)

        // Same signature on tab return must not clear shelves
        assertFalse(state.syncSignature("sig-1"))
        assertEquals(1, state.shelvesByCategory[MediaTabs.ANIME]?.size)
        assertEquals(4, state.listAnchorFor(MediaTabs.ANIME).index)
        assertEquals(6, state.rowAnchorFor("anime_trending").index)

        // Different signature (e.g. settings/extensions changed) clears cached shelves
        assertTrue(state.syncSignature("sig-2"))
        assertTrue(state.shelvesByCategory.isEmpty())
    }

    @Test
    fun extensionsTabStateTracksPerTabQueriesAndFilterChanges() {
        val state = ExtensionsTabState()
        state.activeTab = "STREAM"
        state.setQuery("MANGA", "mangadex")
        state.setQuery("STREAM", "anime")
        state.listAnchorFor("STREAM").update(5, 90)

        assertEquals("mangadex", state.queryFor("MANGA"))
        assertEquals("anime", state.queryFor("STREAM"))
        assertEquals(5, state.listAnchorFor("STREAM").index)

        assertFalse(state.didFilterChange("STREAM", "anime|pt|true|0"))
        assertFalse(state.didFilterChange("STREAM", "anime|pt|true|0"))
        assertTrue(state.didFilterChange("STREAM", "naruto|pt|true|0"))
    }

    @Test
    fun backupPayloadDefaultSchemaVersionIsAccepted() {
        val payload = TsumugiBackupPayload()
        assertEquals(TsumugiBackupPayload.CURRENT_SCHEMA_VERSION, payload.schemaVersion)
        assertTrue(payload.schemaVersion in 1..TsumugiBackupPayload.CURRENT_SCHEMA_VERSION)
    }

    @Test
    fun backupPayloadRestoresLegacyBesaidBotanicalTheme() {
        val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacyJson = """{"schemaVersion":4,"settings":{"themePreset":"BESAID_BOTANICAL"}}"""
        val parsed = codec.decodeFromString<TsumugiBackupPayload>(legacyJson)
        assertEquals(AppThemePreset.TSUMUGI_BOTANICAL, parsed.settings.themePreset)
    }
}
