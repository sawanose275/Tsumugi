package com.tsumugi.server

import android.app.Application
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.extensions.ExternalJarEngine
import com.tsumugi.app.data.extensions.ExternalRepoEngine
import com.tsumugi.app.data.local.ExtensionEntity
import com.tsumugi.app.data.model.ExtensionKind
import com.tsumugi.app.data.remote.NuvioJsEngine
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.util.concurrent.TimeUnit

// Persistent per-server child: parser lookup and chapter handles depend on in-memory state.
// This separates failures, not OS permissions. Only locally trusted installed sources qualify.
internal class ExtensionWorker(private val container:TsumugiContainer) {
    private val mutex=Mutex()
    @Volatile private var process:Process?=null
    private lateinit var input:BufferedReader
    private lateinit var output:BufferedWriter
    private var snapshot=""
    private val watchdog=java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r,"tsumugi-source-timeout").apply { isDaemon=true }
    }

    suspend fun request(data:JSONObject):JSONObject = mutex.withLock {
        val enabled=container.database.extensionDao().getAll().filter { it.enabled && it.kind!=ExtensionKind.STREMIO }
        if(enabled.isEmpty()) return@withLock obj("items" to JSONArray(),"streams" to JSONArray())
        val settings=container.settingsStore.settings.value
        val current=obj("extensions" to Json.encodeToString(enabled),"hide" to settings.hideNsfwExtensions,
            "jars" to JSONArray(container.externalJarEngine.enabledKeys.value),
            "repos" to JSONArray(container.externalRepoEngine.enabledKeys.value)).toString()
        withContext(Dispatchers.IO) {
            val start=process?.isAlive!=true || current!=snapshot
            if(start) {
                process?.destroyForcibly()
                val java=File(System.getProperty("java.home"),"bin/java"+if(File.separatorChar=='\\') ".exe" else "")
                val pb=ProcessBuilder(java.absolutePath,"-Xmx512m","-Djava.awt.headless=true","-cp",
                    System.getProperty("java.class.path"),"com.tsumugi.server.MainKt","--worker",container.app.filesDir.parent)
                pb.environment().keys.removeIf { it.startsWith("TSUMUGI_") }
                pb.redirectError(ProcessBuilder.Redirect.DISCARD)
                val child=pb.start()
                process=child
                input=child.inputStream.bufferedReader(Charsets.UTF_8)
                output=child.outputStream.bufferedWriter(Charsets.UTF_8)
                snapshot=current
            }
            val child=checkNotNull(process)
            val timeout=watchdog.schedule({child.destroyForcibly()},38,TimeUnit.SECONDS)
            try {
                if(start) output.write(current+"\n")
                output.write(data.toString()+"\n")
                output.flush()
                val result=JSONObject(input.readLine() ?: error("Worker stopped"))
                check(!result.has("failed"))
                result
            }catch(e:Exception){ child.destroyForcibly();throw e }
            finally { timeout.cancel(false) }
        }
    }

    fun close() { process?.destroyForcibly();watchdog.shutdownNow() }
}

internal fun runWorker(dir:File) {
    val out=System.out
    System.setOut(System.err)
    val input=System.`in`.bufferedReader(Charsets.UTF_8)
    val init=JSONObject(input.readLine())
    val ext=Json.decodeFromString<List<ExtensionEntity>>(init.getString("extensions"))
    val app=Application(dir)
    val http=OkHttpClient.Builder().callTimeout(24,TimeUnit.SECONDS).build()
    val jar=ExternalJarEngine(app,http)
    ExternalRepoEngine.ensureInjektInitialized(app,http)
    val repo=ExternalRepoEngine(app,http)
    val js=NuvioJsEngine(app,http)
    val hidden=init.getBoolean("hide")
    val jars=init.getJSONArray("jars").toList().toSet()
    val repos=init.getJSONArray("repos").toList().toSet()
    runBlocking {
        jar.loadSavedPacks(ext)
        repo.loadSavedRepos(ext)
        val packs=jar.getEnabledSources().filter { it.key in jars && !it.isBroken }
        val apks=(repo.getEnabledMangaExtensions(hidden)+repo.getEnabledAnimeExtensions(hidden)).filter { it.key in repos }
        while(true) {
            val line=input.readLine() ?: break
            val response=runCatching {
                val req=JSONObject(line)
                val id=req.optString("id")
                val source=req.optString("source")
                when(req.getString("action")) {
                    "sources" -> obj("items" to JSONArray(
                        packs.map { obj("id" to "ext:jar:${it.key}","name" to "Mangá · ${it.title}") }+
                        apks.map { obj("id" to "ext:apk:${it.key}","name" to "${it.name} · ${it.lang}") }))
                    "search" -> {
                        val q=req.getString("query")
                        val found=if(source.startsWith("ext:jar:")) {
                            jar.searchSource(packs.first { "ext:jar:${it.key}"==source },q)
                        }else {
                            val apk=apks.first { "ext:apk:${it.key}"==source }
                            if(apk.isAnime)repo.browseAnime(apk,query=q) else repo.browseManga(apk,query=q)
                        }
                        obj("items" to JSONArray(found.take(50).map { it.publicItem() }))
                    }
                    "units","play" -> {
                        val pack=if(id.startsWith("extjar|"))jar.sourceFromMediaId(id) else null
                        require(pack!=null && pack in packs || apks.any { it.key==id.split('|').getOrNull(1) })
                        val anime=repo.isRepoAnimeMediaId(id)
                        if(req.has("unit")){
                            val uid=req.getString("unit")
                            if(anime)obj("streams" to streams(repo.fetchStreamsForRepoEpisode(uid)))
                            else {
                                val pages=if(pack!=null)jar.fetchPages(uid) else repo.fetchMangaPages(uid)
                                val links=pages.map { https(it.url) }
                                obj("pages" to JSONArray(if(links.any { it==null })emptyList() else links))
                            }
                        }else if(anime){
                            obj("items" to JSONArray(repo.fetchAnimeDetailsAndEpisodes(id).second.map {
                                obj("id" to it.id,"name" to it.title)
                            }))
                        }else {
                            if(pack!=null) jar.searchSource(pack,req.getString("title"))
                            val chapters=if(pack!=null)jar.fetchDetailsAndChapters(id).second else repo.fetchMangaDetailsAndChapters(id).second
                            obj("items" to JSONArray(chapters.map { obj("id" to it.id,"name" to it.title) }))
                        }
                    }
                    "js" -> {
                        val u=req.getJSONObject("unit")
                        obj("streams" to streams(js.fetchStreams(ext,req.optString("tmdb").ifEmpty { null },
                            req.getString("imdb"),if(u.has("season"))"tv" else "movie",
                            u.optInt("season").takeIf { u.has("season") },u.optInt("episode").takeIf { u.has("episode") })))
                    }
                    else -> error("Unknown operation")
                }
            }.getOrElse { obj("failed" to true) }
            out.write((response.toString()+"\n").toByteArray())
            out.flush()
        }
    }
}
