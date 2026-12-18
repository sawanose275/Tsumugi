package com.tsumugi.app.data.remote

import org.junit.Assert.*
import org.junit.Test

class RelatedCatalogsTest {
    @Test fun onlySupportedGenresBecomeKitsuFilters() {
        assertEquals("action", kitsuCategory(listOf("Unknown", "Action", "Fantasy")))
        assertEquals("slice-of-life", kitsuCategory(listOf("Slice of Life")))
        assertNull(kitsuCategory(listOf("Unknown&sort=other")))
        assertNull(kitsuCategory(emptyList()))
    }
}
