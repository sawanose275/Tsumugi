package com.tsumugi.app.data.extensions

import org.junit.Assert.*
import org.junit.Test

class InstallLinkTest {
    @Test fun repoLinks() {
        val url = "https://raw.githubusercontent.com/keiyoushi/extensions/repo/index.pb"
        val link = parseInstallLink("mihon://extension-store?url=" + url)!!
        assertEquals(url, link.url)
        assertFalse(link.video)
        assertTrue(parseInstallLink("aniyomi://add-repo?url=https%3A%2F%2Fexample.org%2Findex.min.json")!!.video)
    }
    @Test fun addonsKeepConfiguration() {
        for (scheme in listOf("stremio", "nuvio")) {
            val path = "example.org/A%2FB/manifest.json?token=a%2Bb&lang=pt"
            assertEquals("https://" + path, parseInstallLink(scheme + "://" + path)?.url)
        }
    }
    @Test fun rejectsNonInstallLinks() {
        listOf("nuvio://auth/trakt?code=abc", "stremio://detail/movie/id", "stremio://a@b.com/manifest.json",
            "mihon://add-repo?url=file:///index.pb", "mihon://add-repo?url=https://example.org/code.jar",
            "nuvio://example.org/other", "https://example.org/manifest.json").forEach { assertNull(parseInstallLink(it)) }
    }
}
