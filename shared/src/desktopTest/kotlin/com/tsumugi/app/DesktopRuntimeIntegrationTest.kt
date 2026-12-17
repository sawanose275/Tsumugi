package com.tsumugi.app

import android.app.Application
import androidx.preference.PreferenceScreen
import com.tsumugi.app.data.extensions.ExternalRepoEngine
import com.tsumugi.app.data.local.CategoryEntity
import com.tsumugi.app.data.local.ExtensionEntity
import com.tsumugi.app.data.local.LibraryEntity
import com.tsumugi.app.data.local.ProgressEntity
import com.tsumugi.app.data.model.ExtensionKind
import com.tsumugi.app.data.model.LibraryStatus
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.workers.LocalSnapshots
import com.tsumugi.app.platform.platformIsDesktop
import com.tsumugi.app.platform.platformRunNuvioJsScript
import eu.kanade.tachiyomi.network.JavaScriptEngine
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.nio.file.Files

class DesktopRuntimeIntegrationTest {

    @Test
    fun roomKmpDatabaseAndContainerPersistOnDesktop() = runBlocking {
        assertTrue(platformIsDesktop())
        val dir = Files.createTempDirectory("tsumugi-desktop-db-test").toFile()
        try {
            val app1 = Application(dir)
            val c1 = TsumugiContainer(app1)
            val item = LibraryEntity(
                id = "tt0944947",
                type = MediaType.VIDEO,
                source = "cinemeta",
                title = "Game of Thrones",
                status = LibraryStatus.IN_PROGRESS
            )
            c1.saveFavorite(item)
            val catId = c1.database.categoryDao().upsert(CategoryEntity(name = "Favoritos PC"))
            c1.database.categoryDao().setCategories(listOf(item.id), listOf(catId))
            c1.database.extensionDao().upsert(
                ExtensionEntity(
                    id = "stremio-demo",
                    kind = ExtensionKind.STREMIO,
                    name = "Demo Addon",
                    url = "https://v3-cinemeta.strem.io/manifest.json"
                )
            )
            c1.database.progressDao().upsert(
                ProgressEntity(
                    mediaId = item.id,
                    mediaType = MediaType.VIDEO,
                    title = item.title,
                    unitLabel = "T1 · E01",
                    position = 120,
                    duration = 3000,
                    percent = 4
                )
            )
            LocalSnapshots.create(app1, c1)
            assertEquals(1, LocalSnapshots.list(app1).size)
            c1.database.close()

            // Reopen from disk to prove SQLite persistence
            val app2 = Application(dir)
            val c2 = TsumugiContainer(app2)
            assertEquals("Game of Thrones", c2.database.libraryDao().getById("tt0944947")?.title)
            assertEquals(1, c2.database.extensionDao().getAll().size)
            assertEquals(4, c2.database.progressDao().getByMediaId("tt0944947")?.percent)
            c2.database.close()
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun quickJsRunsJavaScriptEngineAndNuvioCheerioBridge() = runBlocking {
        val dir = Files.createTempDirectory("tsumugi-qjs-test").toFile()
        try {
            val app = Application(dir)
            val jsEngine = JavaScriptEngine(app)
            val sum: Int = jsEngine.evaluate("21 * 2")
            assertEquals(42, sum)

            val providerScript = """
                const cheerio = require('cheerio');
                async function getStreams(tmdbId, mediaType, season, episode) {
                    const res = await fetch('https://mock.tsumugi.test/watch/' + tmdbId);
                    const html = await res.text();
                    const ${'$'} = cheerio.load(html);
                    const link = ${'$'}('a.stream').first().attr('href');
                    const title = ${'$'}('a.stream').first().text();
                    return [{ url: link, title: title + ' S' + season + 'E' + episode, quality: '1080p' }];
                }
                module.exports = { getStreams };
            """.trimIndent()

            val rawJson = platformRunNuvioJsScript(
                context = app,
                scriptCode = providerScript,
                tmdbId = "550",
                mediaType = "tv",
                season = 1,
                episode = 2,
                executeNativeHttp = { _ ->
                    """{"status":200,"url":"https://mock.tsumugi.test/watch/550","headers":{"content-type":"text/html"},"body":"<html><body><a class='stream' href='https://cdn.example/video.m3u8'>Mirror HD</a></body></html>"}"""
                }
            )
            assertNotNull(rawJson)
            val arr = Json.parseToJsonElement(rawJson!!).jsonArray
            assertEquals(1, arr.size)
            val first = arr[0].jsonObject
            assertEquals("https://cdn.example/video.m3u8", first["url"]?.jsonPrimitive?.content)
            assertEquals("Mirror HD S1E2", first["title"]?.jsonPrimitive?.content)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun mihonHttpSourceAndInjektWorkOnDesktopJvm() {
        val dir = Files.createTempDirectory("tsumugi-mihon-test").toFile()
        try {
            val app = Application(dir)
            val c = TsumugiContainer(app)
            ExternalRepoEngine.ensureInjektInitialized(app, c.http)

            assertNotNull(Injekt.get<Application>())
            assertNotNull(Injekt.get<NetworkHelper>())

            val source = object : HttpSource(), ConfigurableSource {
                override val name: String = "Desktop Test Source"
                override val baseUrl: String = "https://example.org"
                override val lang: String = "pt-BR"
                override val supportsLatest: Boolean = false
                override fun popularMangaRequest(page: Int): Request = throw NotImplementedError()
                override fun popularMangaParse(response: Response): MangasPage = throw NotImplementedError()
                override fun latestUpdatesRequest(page: Int): Request = throw NotImplementedError()
                override fun latestUpdatesParse(response: Response): MangasPage = throw NotImplementedError()
                override fun searchMangaRequest(page: Int, query: String, filters: FilterList): Request = throw NotImplementedError()
                override fun searchMangaParse(response: Response): MangasPage = throw NotImplementedError()
                override fun mangaDetailsParse(response: Response): SManga = throw NotImplementedError()
                override fun chapterListParse(response: Response): List<SChapter> = throw NotImplementedError()
                override fun pageListParse(response: Response): List<Page> = throw NotImplementedError()
                override fun imageUrlParse(response: Response): String = throw NotImplementedError()
                override fun setupPreferenceScreen(screen: PreferenceScreen) {}
            }

            val prefs = source.getSourcePreferences()
            prefs.edit().putString("custom_domain", "https://mirror.example.org").commit()
            assertEquals("https://mirror.example.org", source.getSourcePreferences().getString("custom_domain", null))
            assertTrue(source.id > 0L)
            assertNotNull(source.client)
            c.database.close()
        } finally {
            dir.deleteRecursively()
        }
    }
}
