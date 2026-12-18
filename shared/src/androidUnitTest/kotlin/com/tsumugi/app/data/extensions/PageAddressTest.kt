package com.tsumugi.app.data.extensions

import org.junit.Assert.assertEquals
import org.junit.Test

class PageAddressTest {
    @Test fun relativeImageUsesExtensionCdnInsteadOfLocalFile() {
        val path = "/data/hash/001.jpg"
        assertEquals("https://cdn.example.org$path", pageAddress(path, "https://example.org") {
            "https://cdn.example.org$path"
        })
    }

    @Test fun absoluteAddressDoesNotInvokeExtensionTwice() {
        val url = "https://cdn.example.org/page.jpg?signature=abc%2Bxyz"
        assertEquals(url, pageAddress(url, null) { error("Unexpected extension call") })
    }

    @Test fun resolvesLegacyPaths() {
        val base = "https://example.org/comics/"
        assertEquals("https://example.org/comics/p.jpg", pageAddress("p.jpg", base) { null })
        assertEquals("https://images.example.org/p", pageAddress("//images.example.org/p", base) { null })
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsLocalFilesFromNetworkExtensions() {
        pageAddress("file:///private/file", "https://example.org") { null }
    }
}
