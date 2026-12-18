package com.tsumugi.app.data.remote

import org.junit.Assert.*
import org.junit.Test

class AddonSearchTest {
    @Test fun onlySearchCompatibleCatalogs() {
        val catalog = StremioCatalogDescriptor("series", "test", "Test", supportsSearch = true)
        assertTrue(catalog.acceptsSearch("ALL"))
        assertTrue(catalog.acceptsSearch("SERIES"))
        assertFalse(catalog.acceptsSearch("MOVIE"))
        assertFalse(catalog.copy(supportsSearch = false).acceptsSearch("ALL"))
        assertFalse(catalog.copy(extras = listOf(CatalogExtra("genre", emptyList(), 1, true))).acceptsSearch("ALL"))
    }
}
