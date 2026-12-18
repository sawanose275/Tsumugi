package com.tsumugi.app.data.remote

import com.tsumugi.app.data.local.ExtensionEntity
import com.tsumugi.app.data.model.CatalogItem
import com.tsumugi.app.data.model.ExtensionKind
import com.tsumugi.app.data.model.ExternalSubtitle
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.model.StreamSource
import com.tsumugi.app.data.model.VideoSubtype
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import eu.kanade.tachiyomi.network.await
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.Locale

data class CatalogExtra(val name: String, val options: List<String>, val limit: Int, val required: Boolean)

data class StremioCatalogDescriptor(
    val type: String,
    val id: String,
    val name: String,
    val genres: List<String> = emptyList(),
    val supportsSearch: Boolean = false,
    val supportsSkip: Boolean = false,
    val extras: List<CatalogExtra> = emptyList()
)

internal fun StremioCatalogDescriptor.acceptsSearch(scope: String): Boolean =
    supportsSearch && extras.none { it.required } &&
        (scope == "ALL" || type.equals(scope, ignoreCase = true))

class StremioService(private val http: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true }


    private data class AddonCapabilities(
        val supportsStream: Boolean,
        val supportsSubtitles: Boolean
    )

    private fun addonBaseUrl(manifestUrl: String): String {
        val normalized = manifestUrl.trim().let {
            if (it.startsWith("stremio://", ignoreCase = true)) "https://" + it.substring(10) else it
        }
        val noQuery = normalized.substringBefore('?').removeSuffix("/")
        return noQuery.removeSuffix("/manifest.json")
    }

    private val retryAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val capabilitiesCache = java.util.concurrent.ConcurrentHashMap<String, AddonCapabilities>()

    private fun parseCapabilities(root: JsonObject): AddonCapabilities {
        val resArr = root["resources"] as? JsonArray ?: return AddonCapabilities(true, true)
        val names = resArr.mapNotNull { el ->
            when (el) {
                is kotlinx.serialization.json.JsonPrimitive -> el.contentOrNull
                is JsonObject -> el["name"]?.jsonPrimitive?.contentOrNull
                else -> null
            }?.lowercase(Locale.ROOT)
        }.toSet()
        return AddonCapabilities(
            supportsStream = names.isEmpty() || "stream" in names,
            supportsSubtitles = "subtitles" in names
        )
    }

    private suspend fun getCapabilities(manifestUrl: String): AddonCapabilities {
        val base = addonBaseUrl(manifestUrl)
        capabilitiesCache[base]?.let { return it }
        return runCatching {
            val req = Request.Builder()
                .url("$base/manifest.json")
                .header("Accept", "application/json")
                .header("User-Agent", "Tsumugi/1.0 (Android)")
                .build()
            http.newCall(req).await().use { res ->
                if (!res.isSuccessful) return@use AddonCapabilities(true, false)
                val root = json.parseToJsonElement(res.body.string()).jsonObject
                parseCapabilities(root).also { capabilitiesCache[base] = it }
            }
        }.getOrDefault(AddonCapabilities(true, false))
    }

    suspend fun fetchStreams(
        extensions: List<ExtensionEntity>,
        stremioType: String,
        videoId: String,
        onFound: ((List<StreamSource>) -> Unit)? = null
    ): List<StreamSource> = coroutineScope {
        val addons = extensions.filter {
            it.enabled &&
                it.kind == ExtensionKind.STREMIO &&
                !it.url.contains("v3-cinemeta.strem.io")
        }
        if (addons.isEmpty()) return@coroutineScope emptyList()

        val encodedType = URLEncoder.encode(stremioType, "UTF-8")
        val encodedId = URLEncoder.encode(videoId, "UTF-8").replace("%3A", ":").replace("+", "%20")

        addons.map { addon ->
            async(Dispatchers.IO) {
                kotlinx.coroutines.withTimeoutOrNull(12_000L) {
                runCatching {
                    if ((retryAt[addon.url] ?: 0L) > System.currentTimeMillis()) return@runCatching emptyList()
                    val caps = capabilitiesCache[addonBaseUrl(addon.url)]
                    if (caps != null && !caps.supportsStream) return@runCatching emptyList()
                    val endpoint = "${addonBaseUrl(addon.url)}/stream/$encodedType/$encodedId.json"
                    val req = Request.Builder()
                        .url(endpoint)
                        .header("Accept", "application/json")
                        .header("User-Agent", "Tsumugi/1.0 (Android)")
                        .build()
                    http.newCall(req).await().use { res ->
                        if (res.code == 429) {
                            val seconds = res.header("Retry-After")?.toLongOrNull()?.coerceIn(1, 86400) ?: 60L
                            retryAt[addon.url] = System.currentTimeMillis() + seconds * 1000L
                        }
                        if (!res.isSuccessful) return@runCatching emptyList()
                        val root = json.parseToJsonElement(res.body.string()).jsonObject
                        val arr = root["streams"] as? JsonArray ?: return@runCatching emptyList()

                        arr.mapIndexedNotNull { idx, el ->
                            val s = el as? JsonObject ?: return@mapIndexedNotNull null
                            val directUrl = (s["url"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                                ?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                            val externalUrl = (s["externalUrl"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                                ?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                            val url = directUrl ?: externalUrl ?: return@mapIndexedNotNull null
                            val isExternal = directUrl == null && externalUrl != null
                            val name = (s["name"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                                ?.replace(Regex("\\s+"), " ")?.trim()
                                ?: addon.name
                            val desc = ((s["description"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                                ?: (s["title"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull)
                                ?.replace("\r", "")?.trim()

                            val headers = playbackHeaders(s)
                            val subsArr = s["subtitles"] as? JsonArray
                            val subtitles = subsArr.orEmpty().mapIndexedNotNull { sIdx, subEl ->
                                val subObj = subEl as? JsonObject ?: return@mapIndexedNotNull null
                                val subUrl = (subObj["url"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                                    ?.takeIf { it.startsWith("http") } ?: return@mapIndexedNotNull null
                                val lang = (subObj["lang"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull ?: "und"
                                ExternalSubtitle(
                                    id = "${addon.id}-$idx-sub-$sIdx",
                                    url = subUrl,
                                    language = lang,
                                    label = formatSubtitleLang(lang, addon.name)
                                )
                            }

                            StreamSource(
                                id = "${addon.id}-$idx",
                                sourceName = addon.name,
                                title = name,
                                description = desc,
                                url = url,
                                headers = headers,
                                subtitles = subtitles,
                                isExternalLink = isExternal
                            )
                        }
                    }
                }.getOrDefault(emptyList())
                }.orEmpty().also { found ->
                    if (found.isNotEmpty() && onFound != null) withContext(Dispatchers.Main) { onFound(found) }
                }
            }
        }.awaitAll().flatten()
    }

    /**
     * Fetches external subtitles (.srt / .vtt) from any enabled Stremio addons supporting `/subtitles/`,
     * prioritizing Portuguese (PT-BR / PT) first, then English, then Spanish.
     */
    suspend fun fetchSubtitles(
        extensions: List<ExtensionEntity>,
        stremioType: String,
        videoId: String
    ): List<ExternalSubtitle> = coroutineScope {
        val addons = extensions.filter {
            it.enabled &&
                it.kind == ExtensionKind.STREMIO &&
                !it.url.contains("v3-cinemeta.strem.io")
        }
        if (addons.isEmpty()) return@coroutineScope emptyList()

        val encodedType = URLEncoder.encode(stremioType, "UTF-8")
        val encodedId = URLEncoder.encode(videoId, "UTF-8").replace("%3A", ":").replace("+", "%20")

        val all = addons.map { addon ->
            async(Dispatchers.IO) {
                runCatching {
                    // Never waste requests or burn rate-limits on addons that don't advertise "subtitles"
                    if (!getCapabilities(addon.url).supportsSubtitles) return@runCatching emptyList()
                    val endpoint = "${addonBaseUrl(addon.url)}/subtitles/$encodedType/$encodedId.json"
                    val req = Request.Builder()
                        .url(endpoint)
                        .header("Accept", "application/json")
                        .header("User-Agent", "Tsumugi/1.0 (Android)")
                        .build()
                    http.newCall(req).await().use { res ->
                        if (!res.isSuccessful) return@runCatching emptyList()
                        val root = json.parseToJsonElement(res.body.string()).jsonObject
                        val arr = root["subtitles"] as? JsonArray ?: return@runCatching emptyList()
                        arr.mapIndexedNotNull { idx, el ->
                            val sub = el as? JsonObject ?: return@mapIndexedNotNull null
                            val subUrl = sub["url"]?.jsonPrimitive?.contentOrNull
                                ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                                ?: return@mapIndexedNotNull null
                            val lang = sub["lang"]?.jsonPrimitive?.contentOrNull ?: "und"
                            ExternalSubtitle(
                                id = "${addon.id}-sub-$idx-${subUrl.hashCode()}",
                                url = subUrl,
                                language = lang,
                                label = formatSubtitleLang(lang, addon.name)
                            )
                        }
                    }
                }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten()

        all.distinctBy { it.url }
            .sortedBy { sub ->
                val l = sub.language.lowercase(Locale.ROOT)
                when {
                    l == "pob" || l == "pt-br" || l == "pt_br" -> 0
                    l == "por" || l == "pt" -> 1
                    l == "eng" || l == "en" -> 2
                    l == "spa" || l == "es" -> 3
                    else -> 4
                }
            }
            .take(30)
    }

    private fun formatSubtitleLang(code: String, sourceName: String): String {
        val c = code.lowercase(Locale.ROOT)
        val langName = when (c) {
            "pob", "pt-br", "pt_br" -> "Português (BR)"
            "por", "pt" -> "Português"
            "eng", "en" -> "Inglês"
            "spa", "es" -> "Espanhol"
            "fra", "fr" -> "Francês"
            "jpn", "ja" -> "Japonês"
            else -> code.uppercase(Locale.ROOT)
        }
        return "$langName · $sourceName"
    }

    /**
     * Fetches the `catalogs[]` array from a Stremio addon's `manifest.json`.
     */
    suspend fun fetchAddonCatalogs(manifestUrl: String): List<StremioCatalogDescriptor> =
        withContext(Dispatchers.IO) {
            val base = addonBaseUrl(manifestUrl)
            val req = Request.Builder()
                .url("$base/manifest.json")
                .header("Accept", "application/json")
                .header("User-Agent", "Tsumugi/1.0 (Android)")
                .build()
            http.newCall(req).await().use { res ->
                if (!res.isSuccessful) error("HTTP ${res.code} ao ler manifest.json")
                val root = json.parseToJsonElement(res.body.string()).jsonObject
                capabilitiesCache[base] = parseCapabilities(root)
                val arr = root["catalogs"] as? JsonArray ?: return@withContext emptyList()
                arr.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val name = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                        ?: "$id ($type)"
                    val extras = obj["extra"] as? JsonArray
                    var genres = (obj["genres"] as? JsonArray)
                        ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                        .orEmpty()
                    var supportsSearch = false
                    var supportsSkip = false
                    extras?.forEach { exEl ->
                        val exObj = exEl as? JsonObject ?: return@forEach
                        val exName = exObj["name"]?.jsonPrimitive?.contentOrNull
                        when (exName) {
                            "genre" -> {
                                val opts = (exObj["options"] as? JsonArray)
                                    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                                    .orEmpty()
                                if (opts.isNotEmpty()) genres = opts
                            }
                            "search" -> supportsSearch = true
                            "skip" -> supportsSkip = true
                        }
                    }
                    StremioCatalogDescriptor(
                        type = type,
                        id = id,
                        name = name,
                        genres = genres,
                        supportsSearch = supportsSearch,
                        supportsSkip = supportsSkip,
                        extras = extras.orEmpty().mapNotNull extra@{ raw ->
                            val e = raw as? JsonObject ?: return@extra null
                            val key = e["name"]?.jsonPrimitive?.contentOrNull ?: return@extra null
                            if (key == "skip" || key == "search") return@extra null
                            CatalogExtra(key, (e["options"] as? JsonArray).orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull },
                                e["optionsLimit"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 1,
                                e["isRequired"]?.jsonPrimitive?.contentOrNull == "true")
                        }
                    )
                }
            }
        }

    /**
     * Fetches items from a specific Stremio addon catalog with optional genre, search, and skip pagination.
     */
    suspend fun fetchCatalogItems(
        manifestUrl: String,
        addonName: String,
        catalog: StremioCatalogDescriptor,
        genre: String? = null,
        search: String? = null,
        skip: Int = 0,
        selections: Map<String, String> = emptyMap()
    ): List<CatalogItem> = withContext(Dispatchers.IO) {
        val base = addonBaseUrl(manifestUrl)
        val encType = URLEncoder.encode(catalog.type, "UTF-8").replace("+", "%20")
        val encId = URLEncoder.encode(catalog.id, "UTF-8").replace("+", "%20")
        val extraParts = buildList {
            if (!search.isNullOrBlank()) {
                add("search=${URLEncoder.encode(search.trim(), "UTF-8").replace("+", "%20")}")
            }
            if (!genre.isNullOrBlank()) {
                add("genre=${URLEncoder.encode(genre, "UTF-8").replace("+", "%20")}")
            }
            for ((key, value) in selections) {
                if (value.isNotBlank() && key !in listOf("search", "skip")) {
                    add(URLEncoder.encode(key, "UTF-8") + "=" + URLEncoder.encode(value, "UTF-8").replace("+", "%20"))
                }
            }
            if (skip > 0) {
                add("skip=$skip")
            }
        }
        val endpoint = if (extraParts.isEmpty()) {
            "$base/catalog/$encType/$encId.json"
        } else {
            "$base/catalog/$encType/$encId/${extraParts.joinToString("&")}.json"
        }
        val req = Request.Builder().url(endpoint).build()
        http.newCall(req).await().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code} ao carregar catálogo")
            val root = json.parseToJsonElement(res.body.string()).jsonObject
            val metas = root["metas"] as? JsonArray ?: return@withContext emptyList()
            metas.mapNotNull { el ->
                val m = el as? JsonObject ?: return@mapNotNull null
                val id = m["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val name = m["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val mType = m["type"]?.jsonPrimitive?.contentOrNull ?: catalog.type
                val subtype = when {
                    mType.equals("anime", true) -> VideoSubtype.ANIME
                    mType.equals("series", true) -> VideoSubtype.SERIES
                    else -> VideoSubtype.MOVIE
                }
                val poster = m["poster"]?.jsonPrimitive?.contentOrNull
                val bg = m["background"]?.jsonPrimitive?.contentOrNull
                val desc = m["description"]?.jsonPrimitive?.contentOrNull
                val year = (m["releaseInfo"]?.jsonPrimitive?.contentOrNull
                    ?: m["year"]?.jsonPrimitive?.contentOrNull)?.take(4)
                val rating = m["imdbRating"]?.jsonPrimitive?.contentOrNull
                val genres = (m["genres"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
                CatalogItem(
                    id = id,
                    type = MediaType.VIDEO,
                    subtype = subtype,
                    source = addonName,
                    title = name,
                    subtitle = listOfNotNull(year, genres.firstOrNull()).joinToString(" · ").ifBlank { addonName },
                    description = desc,
                    coverUrl = poster,
                    backdropUrl = bg ?: poster,
                    year = year,
                    rating = rating,
                    genres = genres,
                    imdbId = id.takeIf { it.startsWith("tt") }
                )
            }
        }
    }
}


internal fun playbackHeaders(stream: JsonObject): Map<String, String> {
    val hints = stream["behaviorHints"] as? JsonObject
    val proxy = hints?.get("proxyHeaders") as? JsonObject
    val headers = java.util.TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER)
    for (block in listOf(stream["headers"], hints?.get("headers"), proxy?.get("request"))) {
        (block as? JsonObject)?.forEach { (key, raw) ->
            val value = (raw as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            if (!value.isNullOrBlank() && key.lowercase(Locale.ROOT) !in setOf("host", "content-length", "range", "connection") &&
                key.isNotBlank() && key.all { it.code in 33..126 && it != ':' } &&
                value.all { it.code in 32..126 || it == '\t' }) headers[key] = value
        }
    }
    return headers
}
