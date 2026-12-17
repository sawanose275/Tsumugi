package com.tsumugi.compat

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import android.text.Html
import android.util.Base64
import android.webkit.CookieManager
import androidx.core.content.edit
import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

class DesktopCompatTest {

    @Test
    fun uriParsingAndBuilderWorkLikeAndroid() {
        val uri = Uri.parse("https://example.org/manga/search?q=one%20piece&page=2#top")
        assertEquals("https", uri.scheme)
        assertEquals("example.org", uri.host)
        assertEquals(listOf("manga", "search"), uri.pathSegments)
        assertEquals("search", uri.lastPathSegment)
        assertEquals("one piece", uri.getQueryParameter("q"))
        assertEquals("2", uri.getQueryParameter("page"))
        assertEquals("top", uri.fragment)

        val rebuilt = uri.buildUpon()
            .clearQuery()
            .appendQueryParameter("q", "naruto")
            .appendPath("details")
            .build()
        assertEquals("https://example.org/manga/search/details?q=naruto#top", rebuilt.toString())
    }

    @Test
    fun sharedPreferencesPersistAcrossInstances() {
        val dir = Files.createTempDirectory("tsumugi-prefs-test").toFile()
        try {
            val app1 = Application(dir)
            val prefs1 = app1.getSharedPreferences("source_123", Context.MODE_PRIVATE)
            prefs1.edit {
                putString("mirror", "https://mirror.example")
                putInt("quality", 1080)
                putBoolean("sub", true)
                putStringSet("langs", mutableSetOf("pt-BR", "en"))
            }

            val app2 = Application(dir)
            val prefs2 = app2.getSharedPreferences("source_123", Context.MODE_PRIVATE)
            assertEquals("https://mirror.example", prefs2.getString("mirror", null))
            assertEquals(1080, prefs2.getInt("quality", 0))
            assertTrue(prefs2.getBoolean("sub", false))
            assertEquals(setOf("pt-BR", "en"), prefs2.getStringSet("langs", null))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun bitmapCanvasAndCompressionWorkForMangaDescrambling() {
        val src = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        src.setPixel(0, 0, Color.RED)
        src.setPixel(2, 2, Color.BLUE)

        val dst = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(dst)
        canvas.drawBitmap(src, Rect(0, 0, 2, 2), Rect(2, 2, 4, 4), null)
        canvas.drawBitmap(src, Rect(2, 2, 4, 4), Rect(0, 0, 2, 2), null)

        assertEquals(Color.BLUE, dst.getPixel(0, 0))
        assertEquals(Color.RED, dst.getPixel(2, 2))

        val out = ByteArrayOutputStream()
        assertTrue(dst.compress(Bitmap.CompressFormat.PNG, 100, out))
        val decoded = BitmapFactory.decodeByteArray(out.toByteArray(), 0, out.size())
        assertNotNull(decoded)
        assertEquals(4, decoded!!.width)
        assertEquals(Color.RED, decoded.getPixel(2, 2))
    }

    @Test
    fun base64HtmlCookieManagerAndPreferenceScreenWork() {
        val raw = "tsumugi-desktop".toByteArray()
        val encoded = Base64.encodeToString(raw, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        assertArrayEquals(raw, Base64.decode(encoded, Base64.URL_SAFE))

        assertEquals("Hello & World", Html.fromHtml("Hello &amp; <b>World</b>").toString())

        val cm = CookieManager.getInstance()
        cm.removeAllCookies(null)
        cm.setCookie("https://demo.example/path", "session=abc123; Path=/")
        assertEquals("session=abc123", cm.getCookie("https://demo.example/other"))

        val app = Application(Files.createTempDirectory("tsumugi-pref-screen").toFile())
        val screen = PreferenceScreen(app)
        val pref = ListPreference(app).apply {
            key = "preferred_quality"
            title = "Qualidade"
            entries = arrayOf("1080p", "720p")
            entryValues = arrayOf("1080", "720")
            value = "1080"
        }
        screen.addPreference(pref)
        assertEquals("1080p", (screen.findPreference("preferred_quality") as ListPreference).entry)
    }

    @Test
    fun apkLoaderParsesRealAndroidApkIfPresent() {
        val localApk = File("app/build/outputs/apk/debug/app-debug.apk")
        val apkToTest = if (localApk.isFile) localApk else File("../app/build/outputs/apk/debug/app-debug.apk")
        if (apkToTest.isFile) {
            val manifest = DesktopApkLoader.inspectApk(apkToTest)
            assertEquals("com.tsumugi.app", manifest.packageName)
            assertTrue(DesktopApkLoader.hasDexBytecode(apkToTest))
        }
    }
}
