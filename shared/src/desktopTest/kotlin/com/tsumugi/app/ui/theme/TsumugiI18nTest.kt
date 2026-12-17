package com.tsumugi.app.ui.theme

import com.tsumugi.app.data.model.*
import org.junit.Assert.*
import org.junit.Test

class TsumugiI18nTest {
    private val catalogs = AppLanguage.entries.filterNot { it == AppLanguage.SYSTEM }
        .map { TsumugiI18n.forLanguage(it) }

    @Test fun allTranslationsPresent() {
        assertEquals(setOf("pt", "en", "es", "fr", "de", "ja", "zh"), catalogs.map { it.code }.toSet())
        val fields = TsumugiStrings::class.java.declaredFields.filter { it.type == String::class.java }
        assertTrue(fields.isNotEmpty())
        for (s in catalogs) {
            for (field in fields) {
                field.isAccessible = true
                val value = field.get(s) as String
                assertTrue("${s.code} ${field.name}", value.isNotBlank() && '�' !in value)
            }
            assertEquals(4, setOf(s.navNow, s.navArchive, s.navDiscover, s.navRecents).size)
            assertEquals(s.navHome, s.navNow)
            assertEquals(s.navLibrary, s.navArchive)
            assertFalse("12" in s.themeStyleSub)
        }
    }
}
