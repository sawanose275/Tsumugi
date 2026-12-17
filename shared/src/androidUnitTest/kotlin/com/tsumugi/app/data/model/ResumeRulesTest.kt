package com.tsumugi.app.data.model

import org.junit.Assert.*
import org.junit.Test

class ResumeRulesTest {
    private val ids = listOf("S1E1", "S1E2", "S2E1", "S2E2")
    @Test fun continuePartial() = assertEquals("S1E2", resumeTarget(ids, "S1E2", setOf("S1E1")) { it })
    @Test fun nextSeason() = assertEquals("S2E1", resumeTarget(ids, "S1E2", setOf("S1E2")) { it })
    @Test fun skipCompleted() = assertEquals("S2E2", resumeTarget(ids, "S1E2", setOf("S1E2", "S2E1")) { it })
    @Test fun newSource() = assertEquals("S1E2", resumeTarget(ids, "missing", setOf("S1E1")) { it })
    @Test fun lastEpisode() = assertEquals("S2E2", resumeTarget(ids, "S2E2", ids.toSet()) { it })
    @Test fun unavailable() = assertNull(resumeTarget(emptyList<String>(), null, emptySet()) { it })
    @Test fun readingClock() = assertEquals("1 h 2 min 3 s", activeTime(3723000))
}
