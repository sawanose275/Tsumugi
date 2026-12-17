package com.tsumugi.server

import android.app.Application
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.local.LibraryEntity
import com.tsumugi.app.data.model.*
import com.tsumugi.app.data.remote.StremioService
import com.tsumugi.app.data.local.ExtensionEntity
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import io.netty.channel.embedded.EmbeddedChannel
import io.netty.handler.codec.http.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files
import java.net.URI
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.time.Duration

class ServerTest {
    private val config=ServerConfig(port=0,origins=setOf("https://example.org"),
        addons=listOf("https://example.org/private-key/manifest.json"))

    @Test fun rejectsShortKeysAndUnexpectedOrigins(){
        assertThrows(IllegalArgumentException::class.java){ServerConfig(token="short")}
        assertFalse(config.accepts("https://example.org.invalid",8080))
        assertFalse(config.accepts("null",8080))
        assertTrue(config.accepts("https://example.org",8080))
        assertFalse(config.toString().contains(config.token))
        assertFalse(config.authorized(config.token+"x"))
    }

    @Test fun libraryAndProgress() = runBlocking {
        val app=testApp
        val api=ServerApi(app,config)
        val db=app.database
        val row=LibraryEntity(id="tt1234567",type=MediaType.VIDEO,subtype=VideoSubtype.MOVIE,
            title="Fixture",source="manual",localUri="file:///private")
        app.saveFavorite(row)
        val lib=api.call("/api/library",JSONObject())
        assertFalse(lib.toString().contains("private"))
        val rows=lib.getJSONArray("items")
        val item=(0 until rows.length()).map(rows::getJSONObject).first { it.getString("id")==row.id }
        val unit=api.call("/api/units",item).getJSONArray("items").getJSONObject(0)
        assertTrue(runCatching { api.call("/api/play",item) }.isFailure)
        assertTrue(runCatching { api.call("/api/progress",unit.put("duration",0).put("position",12)) }.isFailure)
        api.call("/api/progress",unit.put("duration",100))
        assertEquals(12,db.progressDao().getByMediaId(row.id)?.percent)
        assertEquals(row.id,db.historyDao().getAll().first().mediaId)
        assertFalse(api.call("/api/sources",JSONObject()).toString().contains("private-key"))
        assertTrue(runCatching { api.call("/api/favorite",obj("ticket" to "forged")) }.isFailure)
        api.close()
    }

    @Test fun httpAuthorizationAndStaticFiles(){
        TsumugiServer(testApp,config).use { server ->
            fun req(path:String,method:HttpMethod,key:String?=null,origin:String?=null):Int{
                val ch=EmbeddedChannel(server.Handler())
                val request=DefaultFullHttpRequest(HttpVersion.HTTP_1_1,method,path)
                if(key!=null)request.headers().set("Authorization","Bearer $key")
                if(origin!=null)request.headers().set("Origin",origin)
                ch.writeInbound(request)
                val response=ch.readOutbound<FullHttpResponse>()
                val code=response.status().code()
                response.release()
                ch.finishAndReleaseAll()
                return code
            }
            assertEquals(200,req("/",HttpMethod.GET))
            assertEquals(200,req("/server.js",HttpMethod.GET))
            assertEquals(404,req("/../local.properties",HttpMethod.GET))
            assertEquals(401,req("/api/library",HttpMethod.POST,"wrong"))
            assertEquals(403,req("/api/library",HttpMethod.POST,config.token,"https://other.invalid"))
            assertEquals(204,req("/api/library",HttpMethod.OPTIONS,null,"https://example.org"))
        }
    }

    @Test fun addonCatalogAndDirectPlayback() = runBlocking {
        val fake=OkHttpClient.Builder().addInterceptor { chain ->
            val request=chain.request()
            val json=when {
                request.url.encodedPath.endsWith("/manifest.json") ->
                    """{"resources":["stream","catalog"],"catalogs":[{"type":"movie","id":"films","extra":[{"name":"search"}]}]}"""
                request.url.encodedPath.contains("/catalog/movie/films/search=Teste") ->
                    """{"metas":[{"id":"tt100001","type":"movie","name":"Teste"}]}"""
                request.url.encodedPath.endsWith("/stream/movie/tt100001.json") ->
                    """{"streams":[{"url":"https://example.org/watch.mp4"},{"url":"https://example.org/blocked.mp4","headers":{"X-Test":"private"}}]}"""
                else -> error("Unexpected request")
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("OK").code(200)
                .body(json.toResponseBody()).build()
        }.build()
        val service=StremioService(fake)
        val addon=ExtensionEntity("example",ExtensionKind.STREMIO,"Sample",url=config.addons.single())
        val catalog=service.fetchAddonCatalogs(addon.url).single()
        assertTrue(catalog.supportsSearch)
        val result=service.fetchCatalogItems(addon.url,addon.name,catalog,search="Teste").single()
        assertEquals("Teste",result.publicItem().getString("title"))
        val links=streams(service.fetchStreams(listOf(addon),"movie",result.id))
        assertEquals(1,links.length())
        assertEquals("https://example.org/watch.mp4",links.getJSONObject(0).getString("url"))
    }

    @Test fun loopback(){
        TsumugiServer(testApp,config).use { server ->
            val port=server.start()
            val client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build()
            val request=HttpRequest.newBuilder(URI("http://127.0.0.1:$port/api/status"))
                .timeout(Duration.ofSeconds(6)).header("Authorization","Bearer "+config.token)
                .POST(HttpRequest.BodyPublishers.ofString("{}")).build()
            val response=client.send(request,HttpResponse.BodyHandlers.ofString())
            assertEquals(200,response.statusCode())
            assertEquals(1,JSONObject(response.body()).getInt("version"))
            val events=LinkedBlockingQueue<String>()
            val ws=client.newWebSocketBuilder().buildAsync(URI("ws://127.0.0.1:$port/api/events"),
                object:WebSocket.Listener {
                    override fun onText(ws:WebSocket,text:CharSequence,last:Boolean):java.util.concurrent.CompletionStage<*>? {
                        events.offer(text.toString())
                        ws.request(1)
                        return null
                    }
                }).get(5,TimeUnit.SECONDS)
            ws.sendText(config.token,true).join()
            assertEquals("ready",events.poll(5,TimeUnit.SECONDS))
            runBlocking {
                testApp.saveFavorite(LibraryEntity(id="local-1",type=MediaType.MANGA,source="manual",title="Book"))
            }
            assertEquals("changed",events.poll(5,TimeUnit.SECONDS))
            ws.abort()
        }
    }

    companion object {
        val testApp by lazy { TsumugiContainer(Application(Files.createTempDirectory("tsumugi-server-test").toFile())) }
    }
}
