package com.tsumugi.app.data.downloads

import org.junit.Assert.*
import org.junit.Test

class DownloadRulesTest {
    @Test fun resumeRequiresCompleteTail() {
        assertTrue(validByteRange("bytes 100-199/200", 100, 100))
        assertTrue(validByteRange("bytes 0-99/100", 0, -1))
        assertFalse(validByteRange("bytes 100-150/200", 100, 51))
        assertFalse(validByteRange("bytes 100-199/200", 100, 99))
    }

    @Test fun refusesWrongOrMissingOffsets() {
        assertFalse(validByteRange(null, 20, 50))
        assertFalse(validByteRange("bytes 0-69/70", 20, 70))
        assertFalse(validByteRange("bytes */70", 20, 50))
        assertFalse(validByteRange("bytes 70-69/70", 70, 0))
    }

    @Test fun longAndSimilarIdsStaySeparate() {
        val prefix = "a".repeat(120)
        assertNotEquals(downloadFileKey(prefix + "1"), downloadFileKey(prefix + "2"))
        assertNotEquals(downloadFileKey("a/b"), downloadFileKey("a_b"))
        assertEquals("chapter-42", downloadFileKey("chapter-42"))
    }

    @Test fun fileKeysStayInsideOneDirectory() {
        for (id in listOf("", ".", "..", "a/b", "a:b", "第2話", "b".repeat(500))) {
            val key = downloadFileKey(id)
            assertTrue(key.length in 1..72)
            assertFalse(key in listOf(".", ".."))
            assertFalse(key.contains('/'))
            assertEquals(key, downloadFileKey(id))
        }
    }
}
