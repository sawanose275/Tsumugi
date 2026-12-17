package com.tsumugi.app.data.remote

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class PlaybackHeadersTest {
    @Test fun mergesDirectAndProxyHeaders() {
        val stream = Json.parseToJsonElement("""{
          "headers":{"Referer":"first","Origin":"site","User-Agent":"client"},
          "behaviorHints":{"proxyHeaders":{"request":{"referer":"last"}}}
        }""").jsonObject
        val headers = playbackHeaders(stream)
        assertEquals("last", headers["Referer"])
        assertEquals("site", headers["Origin"])
        assertEquals("client", headers["User-Agent"])
        assertEquals(3, headers.size)
    }
    @Test fun skipsMalformedHeadersAndKeepsPlayerRangeControl() {
        val stream = Json.parseToJsonElement("""{
          "headers":{"Range":"bytes=0-1","Host":"other","Broken":{},"Good":"value"},
          "behaviorHints":null
        }""").jsonObject
        assertEquals(mapOf("Good" to "value"), playbackHeaders(stream))
    }
}
