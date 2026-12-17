package com.tsumugi.app.ui.screens

import com.tsumugi.app.data.local.ExtensionEntity
import com.tsumugi.app.data.model.ExtensionKind
import org.junit.Assert.assertEquals
import org.junit.Test

class AddonOrderTest {
    @Test fun sourceNamesHideProviderLabels() {
        assertEquals("ProjectNox-org / anime-extensoes", sourceDisplayName("ProjectNox-org / anime-extensoes"))
        assertEquals("Anime Fire", sourceDisplayName("Aniyomi: Anime Fire"))
        assertEquals("Anime Fire", sourceDisplayName("Anime Fire (Aniyomi)"))
        assertEquals("Project Nox Mangá", sourceDisplayName("Project Nox Mangá"))
        assertEquals("Anikyuu", sourceDisplayName("Anikyuu"))
    }

    @Test fun togglingDoesNotMoveOrHideAddons() {
        val kinds = listOf(ExtensionKind.STREMIO, ExtensionKind.NUVIO_JS)
        val addons = kinds.flatMap { kind ->
            (1..3).map { ExtensionEntity("$kind-$it", kind, "Test $it", url = "https://example.org/$it", addedAt = it.toLong()) }
        }
        val disabled = addons.map { it.copy(enabled = false) }.reversed()
        fun positions(list: List<ExtensionEntity>, query: String) =
            visibleAddons(list, query).map { it.id }
        assertEquals(addons.map { it.id }, positions(disabled, ""))
        assertEquals(listOf("STREMIO-2", "NUVIO_JS-2"), positions(disabled, "test 2"))
        assertEquals(positions(addons, ""), positions(addons.map { it.copy(enabled = it.addedAt != 2L) }, ""))
    }
}
