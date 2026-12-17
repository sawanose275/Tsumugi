package com.tsumugi.app.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryPagesTest {
    @Test fun dragOpensOneSlotInEitherDirection() {
        for (n in 1..16) for (from in 0 until n) for (to in 0 until n) {
            val items = (0 until n).toList()
            val expected = items.toMutableList().apply { add(to, removeAt(from)) }
            assertEquals(expected, items.sortedBy { shiftedSlot(it, from, to) })
        }
    }

    @Test fun filteredMoveKeepsHiddenEntriesAndDiscardsDeletedOnes() {
        assertEquals(listOf("c","b","a","d"), mergeOrder(
            listOf("a","b","removed","c"), listOf("c","a"), listOf("a","b","c","d")
        ))
    }
}
