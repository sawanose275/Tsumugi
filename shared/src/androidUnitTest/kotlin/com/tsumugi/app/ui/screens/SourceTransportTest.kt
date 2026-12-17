package com.tsumugi.app.ui.screens

import com.tsumugi.app.data.extensions.requireSecureSource
import com.tsumugi.app.data.extensions.forSourceDownloads
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test

class SourceTransportTest {
    @Test fun onlySecureSources() {
        requireSecureSource("https://example.org/index.json")
        for (bad in listOf("http://example.org", "https://user:secret@example.org", "file:///data/a.jar")) {
            assertThrows(IllegalArgumentException::class.java) { requireSecureSource(bad) }
        }
        assertFalse(OkHttpClient().forSourceDownloads().followSslRedirects)
    }
}
