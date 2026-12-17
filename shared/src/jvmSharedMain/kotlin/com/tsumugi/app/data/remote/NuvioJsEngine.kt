package com.tsumugi.app.data.remote

import com.tsumugi.app.data.extensions.forSourceDownloads
import android.content.Context
import com.tsumugi.app.data.local.ExtensionEntity
import com.tsumugi.app.data.model.ExtensionKind
import com.tsumugi.app.data.model.ExternalSubtitle
import com.tsumugi.app.data.model.StreamSource
import com.tsumugi.app.platform.platformRunNuvioJsScript
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Executes user-added external Nuvio JS video providers natively inside a sandboxed Android WebView V8 runtime,
 * bridging `fetch()`, `axios`, and `cheerio` directly to Tsumugi's OkHttpClient (zero CORS restrictions, zero bundled scrapers).
 */
class NuvioJsEngine(
    private val appContext: Context,
    private val http: OkHttpClient
) {
    private val sourceDownloads = http.forSourceDownloads()
    private val json = Json { ignoreUnknownKeys = true }
    private val scriptCache = ConcurrentHashMap<String, String>()
    private val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun fetchStreamsForProvider(
        provider: ExtensionEntity,
        tmdbId: String?,
        imdbId: String?,
        mediaType: String, // "movie" or "tv"
        season: Int?,
        episode: Int?
    ): List<StreamSource> {
        val code = loadScript(provider.url) ?: return emptyList()
        val idArg = tmdbId?.takeIf { it.isNotBlank() } ?: imdbId?.takeIf { it.isNotBlank() } ?: return emptyList()
        val rawResult = runProviderScript(
            providerName = provider.name,
            scriptCode = code,
            tmdbId = idArg,
            mediaType = mediaType,
            season = season,
            episode = episode
        ) ?: return emptyList()

        return parseStreamsJson(provider, rawResult)
    }

    suspend fun fetchStreams(
        extensions: List<ExtensionEntity>,
        tmdbId: String?,
        imdbId: String?,
        mediaType: String,
        season: Int?,
        episode: Int?,
        onFound: ((List<StreamSource>) -> Unit)? = null
    ): List<StreamSource> = coroutineScope {
        val providers = extensions.filter { it.enabled && it.kind == ExtensionKind.NUVIO_JS }
        if (providers.isEmpty()) return@coroutineScope emptyList()

        providers.map { provider ->
            async {
                runCatching {
                    withTimeoutOrNull(15_000) {
                        fetchStreamsForProvider(provider, tmdbId, imdbId, mediaType, season, episode)
                    } ?: emptyList()
                }.getOrDefault(emptyList()).also { found ->
                    if (found.isNotEmpty() && onFound != null) withContext(Dispatchers.Main) { onFound(found) }
                }
            }
        }.awaitAll().flatten()
    }

    private suspend fun loadScript(url: String): String? = withContext(Dispatchers.IO) {
        scriptCache[url]?.let { return@withContext it }
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/javascript, text/plain, */*")
                .build()
            sourceDownloads.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val text = res.body.string()
                if (text.isNotBlank()) scriptCache[url] = text
                text
            }
        }.getOrNull()
    }

    private suspend fun runProviderScript(
        providerName: String,
        scriptCode: String,
        tmdbId: String,
        mediaType: String,
        season: Int?,
        episode: Int?
    ): String? = platformRunNuvioJsScript(
        context = appContext,
        scriptCode = scriptCode,
        tmdbId = tmdbId,
        mediaType = mediaType,
        season = season,
        episode = episode,
        executeNativeHttp = ::executeNativeHttp
    )

    private fun executeNativeHttp(reqJson: String): String {
        return runCatching {
            val obj = json.parseToJsonElement(reqJson).jsonObject
            val url = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val parsedUri = runCatching { java.net.URI(url) }.getOrNull()
            val scheme = parsedUri?.scheme?.lowercase()
            val host = parsedUri?.host.orEmpty()
            require((scheme == "https" || scheme == "http") && com.tsumugi.app.data.extensions.isPublicNetworkHost(host)) {
                "URL não permitida para provedor externo."
            }
            val method = obj["method"]?.jsonPrimitive?.contentOrNull?.uppercase() ?: "GET"
            val headersObj = obj["headers"] as? JsonObject
            val bodyStr = obj["body"]?.jsonPrimitive?.contentOrNull

            val builder = Request.Builder().url(url)
            var contentType = "application/json; charset=utf-8"
            headersObj?.forEach { (k, v) ->
                val valStr = v.jsonPrimitive.contentOrNull ?: return@forEach
                if (k.equals("content-type", ignoreCase = true)) contentType = valStr
                builder.header(k, valStr)
            }
            if (headersObj == null || headersObj.keys.none { it.equals("user-agent", ignoreCase = true) }) {
                builder.header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                )
            }
            if (method == "POST" || method == "PUT" || method == "PATCH") {
                builder.method(method, (bodyStr ?: "").toRequestBody(contentType.toMediaTypeOrNull()))
            } else if (method == "DELETE") {
                builder.delete()
            } else {
                builder.get()
            }

            val bridgeClient = http.newBuilder().cache(null).build()
            bridgeClient.newCall(builder.build()).execute().use { res ->
                val respHeaders = buildString {
                    append("{")
                    val names = res.headers.names().toList()
                    names.forEachIndexed { idx, n ->
                        if (idx > 0) append(",")
                        append(JsonPrimitive(n))
                        append(":")
                        append(JsonPrimitive(res.headers[n].orEmpty()))
                    }
                    append("}")
                }
                val maxBytes = 4L * 1024L * 1024L
                val bodyText = res.peekBody(maxBytes).string()
                """{"status":${res.code},"url":${JsonPrimitive(res.request.url.toString())},"headers":$respHeaders,"body":${JsonPrimitive(bodyText)}}"""
            }
        }.getOrElse { err ->
            """{"error":${JsonPrimitive(err.message ?: "HTTP error")}}"""
        }
    }

    private fun parseStreamsJson(provider: ExtensionEntity, rawJson: String): List<StreamSource> {
        return runCatching {
            val arr = json.parseToJsonElement(rawJson) as? JsonArray ?: return emptyList()
            arr.mapIndexedNotNull { idx, el ->
                val s = el as? JsonObject ?: return@mapIndexedNotNull null
                try {
                    val url = (s["url"] ?: s["streamUrl"] ?: s["file"] ?: s["link"])
                        ?.jsonPrimitive?.contentOrNull
                        ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                        ?: return@mapIndexedNotNull null

                    val quality = s["quality"]?.jsonPrimitive?.contentOrNull
                    val name = (s["name"] ?: s["title"] ?: s["server"])?.jsonPrimitive?.contentOrNull
                        ?.replace(Regex("\\s+"), " ")?.trim()
                        ?: quality
                        ?: provider.name
                    val desc = listOfNotNull(
                        quality?.takeIf { !name.contains(it, ignoreCase = true) },
                        s["size"]?.jsonPrimitive?.contentOrNull,
                        s["description"]?.jsonPrimitive?.contentOrNull
                    ).joinToString(" · ").ifBlank { null }

                    val headers = playbackHeaders(s)
                    val subsArr = (s["subtitles"] ?: s["captions"]) as? JsonArray
                    val subtitles = subsArr.orEmpty().mapIndexedNotNull { sIdx, subEl ->
                        val subObj = subEl as? JsonObject ?: return@mapIndexedNotNull null
                        val subUrl = (subObj["url"] ?: subObj["file"])?.jsonPrimitive?.contentOrNull
                            ?.takeIf { it.startsWith("http") } ?: return@mapIndexedNotNull null
                        val lang = (subObj["lang"] ?: subObj["language"])?.jsonPrimitive?.contentOrNull ?: "und"
                        val label = (subObj["label"] ?: subObj["name"])?.jsonPrimitive?.contentOrNull ?: lang.uppercase()
                        ExternalSubtitle(
                            id = "${provider.id}-$idx-sub-$sIdx",
                            url = subUrl,
                            language = lang,
                            label = label
                        )
                    }

                    StreamSource(
                        id = "${provider.id}-js-$idx",
                        sourceName = provider.name,
                        title = name,
                        description = desc,
                        url = url,
                        headers = headers,
                        subtitles = subtitles
                    )
                } catch (_: IllegalArgumentException) { null }
            }
        }.getOrDefault(emptyList())
    }
}
