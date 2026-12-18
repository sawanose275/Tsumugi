package com.tsumugi.app

import org.junit.Assert.*
import org.junit.Test

class AppUpdatesTest {
    @Test fun noDowngradeOrReinstall() {
        for (code in 0..4) assertFalse(shouldOffer(code, 4, 0, manual = true))
    }

    @Test fun ignoringOnlySuppressesThatRelease() {
        assertFalse(shouldOffer(5, 4, 5))
        assertTrue(shouldOffer(6, 4, 5))
        assertTrue(shouldOffer(5, 4, 5, manual = true))
    }

    @Test fun linkTargetsTheExactRelease() {
        assertEquals("https://github.com/sawanose275/Tsumugi/releases/tag/android-5", releaseUrl(5))
    }
}
