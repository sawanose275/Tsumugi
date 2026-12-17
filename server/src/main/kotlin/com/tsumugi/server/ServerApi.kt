package com.tsumugi.server

import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.local.*
import com.tsumugi.app.data.model.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.Collections
import java.security.MessageDigest
import java.util.Base64

internal fun obj(vararg entries: Pair<String,Any?>): JSONObject = JSONObject().apply {
    entries.forEach { (k,v) -> if(v!=null) put(k,v) }
}
internal fun https(url:String?) = url?.takeIf { it.startsWith("https://") }
internal fun CatalogItem.publicItem() = obj("id" to id,"title" to title,"type" to type.name,
    "subtype" to subtype?.name,"source" to source,"description" to description,"year" to year,
    "coverUrl" to https(coverUrl),"backdropUrl" to https(backdropUrl),"imdbId" to imdbId,"tmdbId" to tmdbId)

internal fun streams(items: List<StreamSource>) = JSONArray(items.filter {
    !it.isExternalLink && https(it.url)!=null && it.headers.isEmpty() && !it.url.endsWith(".torrent",true)
}.take(60).map { obj("name" to it.sourceName,"title" to it.title,"url" to it.url) })

internal class ServerApi(private val app:TsumugiContainer, private val config:ServerConfig) {
    private val db = app.database
    private val worker = if(config.trustedExtensions) ExtensionWorker(app) else null
    private val lock = Mutex()
    // Only resolve items and units returned by a provider. No client-supplied target URLs.
    private val tickets = Collections.synchronizedMap(object: LinkedHashMap<String, JSONObject>(256,0.75f,true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String,JSONObject>?) = size > 32768
    })
    private val nonce=newKey()
    private fun issue(value:JSONObject):String {
        val digest=MessageDigest.getInstance("SHA-256")
        digest.update(nonce.toByteArray())
        val key=Base64.getUrlEncoder().withoutPadding().encodeToString(digest.digest(value.toString().toByteArray()))
        tickets[key]=value
        return key
    }
    private fun ticket(body:JSONObject, role:String):JSONObject {
        val item = tickets[body.getString("ticket")] ?: throw NoSuchElementException()
        require(item.getString("role")==role)
        return item
    }
    private suspend fun addons() = db.extensionDao().getAll().filter {
        it.enabled && it.kind==ExtensionKind.STREMIO && https(it.url)!=null
    } + config.addons.mapIndexed { i,url -> ExtensionEntity("env-$i",ExtensionKind.STREMIO,"Stremio ${i+1}",url=url) }

    private suspend fun sources():JSONArray {
        val list = JSONArray()
        for ((id,title) in listOf("all" to "Busca geral","movie" to "Cinemeta · Filmes","series" to "Cinemeta · Séries",
            "anime" to "AniList · Animes","manga" to "AniList · Mangás","mal" to "Jikan · Animes","mal-manga" to "Jikan · Mangás")) {
            list.put(obj("id" to id,"name" to title))
        }
        addons().forEach { list.put(obj("id" to "stremio:${it.id}","name" to it.name)) }
        if(worker!=null) {
            val extra=worker.request(obj("action" to "sources")).getJSONArray("items")
            for(i in 0 until extra.length())list.put(extra.getJSONObject(i))
        }
        return list
    }

    private suspend fun search(body:JSONObject):JSONObject {
        val q=body.getString("query").trim()
        require(q.length in 1..160)
        val source=body.getString("source")
        val repo=app.catalogRepo
        val rows = when(source) {
            "all" -> repo.searchAll(q).flatMap { it.items }
            "movie","series" -> repo.fetchCinemetaCatalog(source,q)
            "anime","manga" -> repo.fetchAniListCatalog(source.uppercase(),q)
            "mal","mal-manga" -> repo.searchMal(q,source=="mal-manga")
            else -> emptyList()
        }.map { it.publicItem() }.toMutableList()
        if(source.startsWith("stremio:")){
            val addon=addons().first { "stremio:${it.id}"==source }
            val catalogs=app.stremioService.fetchAddonCatalogs(addon.url)
            for (catalog in catalogs.sortedByDescending { it.supportsSearch }.take(4)) {
                val found=app.stremioService.fetchCatalogItems(addon.url,addon.name,catalog,
                    search=if(catalog.supportsSearch) q else null)
                rows+=found.filter { catalog.supportsSearch || it.title.contains(q,true) }.map { it.publicItem() }
            }
        } else if(source.startsWith("ext:") && worker!=null) {
            val found=worker.request(obj("action" to "search","source" to source,"query" to q)).getJSONArray("items")
            for(i in 0 until found.length())rows+=found.getJSONObject(i)
        }
        return obj("items" to JSONArray(rows.distinctBy { it.getString("id") }.take(100).map {
            it.put("role","item")
            JSONObject(it.toString()).put("ticket",issue(it))
        }))
    }

    private suspend fun units(item:JSONObject):JSONObject {
        val id=item.getString("id")
        val ext=id.startsWith("extjar|")||id.startsWith("ext-anime|")||id.startsWith("ext-manga|")
        val imdb=item.optString("imdbId").ifBlank { id }.takeIf { it.matches(Regex("tt[0-9]+")) }
        val result=when {
            ext && worker!=null -> worker.request(obj("action" to "units","id" to id,"title" to item.getString("title"))).getJSONArray("items")
            imdb!=null && item.optString("subtype")=="MOVIE" -> JSONArray().put(obj("id" to imdb,"name" to "Filme"))
            imdb!=null -> JSONArray(app.catalogRepo.fetchCinemetaMeta("series",imdb)?.episodes.orEmpty().map {
                obj("id" to it.id,"name" to "T${it.season} · E${it.episode} — ${it.title}","season" to it.season,"episode" to it.episode)
            })
            else -> JSONArray()
        }
        return obj("items" to JSONArray((0 until minOf(result.length(),3000)).map {
            val unit=result.getJSONObject(it)
            val key=issue(obj("role" to "unit","unit" to unit,"item" to item,"ext" to ext,"imdb" to imdb))
            obj("ticket" to key,"name" to unit.getString("name"),"id" to unit.getString("id"))
        }))
    }

    private suspend fun play(entry:JSONObject):JSONObject {
        val unit=entry.getJSONObject("unit")
        val item=entry.getJSONObject("item")
        if(entry.getBoolean("ext")) return checkNotNull(worker).request(obj("action" to "play",
            "unit" to unit.getString("id"),"id" to item.getString("id")))
        val type=if(unit.has("season")) "series" else "movie"
        val found=streams(app.stremioService.fetchStreams(addons(),type,unit.getString("id")))
        if(worker!=null && db.extensionDao().getAll().any { it.kind==ExtensionKind.NUVIO_JS && it.enabled }) {
            val more=worker.request(obj("action" to "js","imdb" to entry.getString("imdb"),
                "tmdb" to item.optString("tmdbId"),"unit" to unit)).getJSONArray("streams")
            for(i in 0 until more.length())found.put(more.getJSONObject(i))
        }
        return obj("streams" to found)
    }

    private suspend fun library():JSONObject {
        val progress=db.progressDao().getAll().associateBy { it.mediaId }
        val rows=db.libraryDao().getAll().map { t ->
            val p=progress[t.id]
            val row=obj("id" to t.id,"type" to t.type.name,"subtype" to t.subtype?.name,
                "title" to t.title,"coverUrl" to https(t.coverUrl),"backdropUrl" to https(t.backdropUrl),
                "year" to t.year,"description" to t.description,"status" to t.status.name,"imdbId" to t.imdbId,
                "addedAt" to t.addedAt,"lastOpenedAt" to t.lastOpenedAt,"role" to "item")
            val ref=obj("id" to t.id,"type" to t.type.name,"subtype" to t.subtype?.name,
                "title" to t.title,"imdbId" to t.imdbId,"role" to "item")
            row.put("ticket",issue(ref)).put("progress",p?.let {
                obj("percent" to it.percent,"position" to it.position,"duration" to it.duration,
                    "unit" to it.unitLabel,"unitId" to (it.episodeId ?: it.chapterId),"updated" to it.updatedAt)
            })
        }
        return obj("items" to JSONArray(rows))
    }

    suspend fun call(path:String, body:JSONObject):JSONObject = when(path) {
        "/api/status" -> obj("version" to 1,"extensions" to (worker!=null),"addons" to addons().size)
        "/api/library" -> library()
        "/api/sources" -> obj("items" to sources())
        "/api/search" -> search(body)
        "/api/units" -> units(ticket(body,"item"))
        "/api/play" -> play(ticket(body,"unit"))
        "/api/favorite" -> lock.withLock {
            val row=ticket(body,"item")
            val id=row.getString("id")
            if(db.libraryDao().getById(id)==null) app.saveFavorite(LibraryEntity(
                id=id,type=MediaType.valueOf(row.getString("type")),
                subtype=row.optString("subtype").takeIf { it.isNotEmpty() }?.let(VideoSubtype::valueOf),
                source=row.getString("source"),title=row.getString("title"),description=row.optString("description",null),
                year=row.optString("year",null),coverUrl=row.optString("coverUrl",null),
                backdropUrl=row.optString("backdropUrl",null),imdbId=row.optString("imdbId",null)))
            obj("saved" to true)
        }
        "/api/progress" -> lock.withLock {
            val ref=ticket(body,"unit")
            val unit=ref.getJSONObject("unit")
            val id=ref.getJSONObject("item").getString("id")
            val item=db.libraryDao().getById(id) ?: throw NoSuchElementException()
            val uid=unit.getString("id")
            val duration=body.getLong("duration")
            val pos=body.getLong("position")
            require(duration in 1..100000000 && pos in 0..duration)
            val manga=item.type==MediaType.MANGA
            if(manga)require(pos<duration)
            val percent=((if(manga)pos+1 else pos)*100/duration).toInt()
            app.persistProgress(ProgressEntity(mediaId=id,mediaType=item.type,title=item.title,coverUrl=item.coverUrl,
                unitLabel=unit.getString("name"),position=pos,duration=duration,percent=percent,
                chapterId=uid.takeIf { manga },episodeId=uid.takeUnless { manga }),uid,
                completed=if(manga)pos==duration-1 else percent>=92)
            obj("percent" to percent)
        }
        else -> throw NoSuchElementException()
    }
    fun close() { worker?.close() }
}
