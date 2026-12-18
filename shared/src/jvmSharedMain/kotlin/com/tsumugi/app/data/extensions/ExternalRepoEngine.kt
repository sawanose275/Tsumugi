package com.tsumugi.app.data.extensions

import androidx.core.content.edit
import android.app.Application
import android.content.Context
import android.os.Looper
import android.util.Base64
import com.tsumugi.app.platform.platformAppUserAgent
import com.tsumugi.app.platform.platformInspectAndLoadExtensionApk
import com.tsumugi.app.data.local.ExtensionEntity
import com.tsumugi.app.data.model.CatalogItem
import com.tsumugi.app.data.model.EpisodeItem
import com.tsumugi.app.data.model.ExtensionKind
import com.tsumugi.app.data.model.ExternalSubtitle
import com.tsumugi.app.data.model.MangaChapter
import com.tsumugi.app.data.model.MangaPage
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.model.StreamSource
import com.tsumugi.app.data.model.VideoSubtype
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.AnimeSourceFactory
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import kotlinx.coroutines.ensureActive
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceFactory
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import okhttp3.OkHttpClient
import okhttp3.Request
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.InjektModule
import uy.kohesive.injekt.api.InjektRegistrar
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.api.addSingletonFactory
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

@Serializable
data class RepoExtensionItem(
    val repoId: String,
    val repoName: String,
    val repoBaseUrl: String,
    val isAnime: Boolean,
    val name: String,
    val pkg: String,
    val apkFileName: String,
    val apkUrl: String,
    val iconUrl: String?,
    val lang: String,
    val version: String,
    val nsfw: Boolean,
    val sourceId: Long? = null,
    val apkKey: String = "$repoId:$pkg",
    val key: String = "$repoId:$pkg"
)

data class ParsedRepoSummary(
    val name: String?,
    val isAnime: Boolean,
    val items: List<RepoExtensionItem>,
    val resolvedIndexUrl: String,
    val iconUrl: String? = null
)

// Standard open extension store v2 Protobuf/JSON schema (Apache-2.0 source-api ecosystem)
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class ExtensionStoreV2Proto(
    @ProtoNumber(1) val name: String = "",
    @ProtoNumber(2) val badgeLabel: String = "",
    @ProtoNumber(3) val signingKey: String = "",
    @ProtoNumber(4) val contact: ContactProto? = null,
    @ProtoNumber(5) val iconUrl: String? = null,
    @ProtoNumber(101) val extensionList: ExtensionListV2Proto? = null,
    @ProtoNumber(102) val extensionListUrl: String? = null
) {
    @Serializable
    data class ContactProto(
        @ProtoNumber(1) val website: String = "",
        @ProtoNumber(2) val discord: String? = null
    )

    @Serializable
    data class ExtensionListV2Proto(
        @ProtoNumber(1) val extensions: List<ExtensionV2Proto> = emptyList()
    )

    @Serializable
    data class ExtensionV2Proto(
        @ProtoNumber(1) val name: String = "",
        @ProtoNumber(2) val packageName: String = "",
        @ProtoNumber(3) val resources: ResourcesProto = ResourcesProto(),
        @ProtoNumber(4) val extensionLib: String = "",
        @ProtoNumber(5) val versionCode: Long = 0L,
        @ProtoNumber(6) val versionName: String = "",
        @ProtoNumber(7) val contentWarning: Int = 0,
        @ProtoNumber(8) val sources: List<SourceV2Proto> = emptyList()
    )

    @Serializable
    data class ResourcesProto(
        @ProtoNumber(1) val apkUrl: String = "",
        @ProtoNumber(2) val iconUrl: String = ""
    )

    @Serializable
    data class SourceV2Proto(
        @ProtoNumber(1) val id: Long = 0L,
        @ProtoNumber(2) val name: String = "",
        @ProtoNumber(3) val language: String = "",
        @ProtoNumber(4) val homeUrl: String = "",
        @ProtoNumber(5) val mirrorUrls: List<String> = emptyList(),
        @ProtoNumber(7) val message: String? = null
    )
}

/**
 * Neutral, user-configured in-app Extension Repository Engine.
 *
 * - Contains ZERO built-in URLs, presets, or third-party repositories.
 * - Supports user-provided standard extension repository indexes:
 *   - v2 Protobuf/JSON stores (`index.pb`, gzipped or raw, and `repo.json` with `index_v2`)
 *   - v1 JSON arrays (`index.min.json` / `index.json`)
 * - Downloads extension modules into Tsumugi's private app storage, marks them read-only
 *   (Android 14+ safer DCL compliance), inspects metadata via PackageManager.getPackageArchiveInfo,
 *   and loads them in-process via PathClassLoader without triggering Android APK installation.
 */
@OptIn(ExperimentalSerializationApi::class)
class ExternalRepoEngine(
    private val context: Context,
    private val http: OkHttpClient
) {
    private val sourceDownloads = http.forSourceDownloads()
    internal val sourceIcons = SourceIcons(context, http)
    private val prefs = context.getSharedPreferences("tsumugi_ext_repos", Context.MODE_PRIVATE)
    private val apkDir = File(context.filesDir, "ext_repos").apply { mkdirs() }
    private val indexCacheDir = File(context.filesDir, "ext_repo_cache").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val proto = ProtoBuf { encodeDefaults = false }
    private val loadLocks = ConcurrentHashMap<String, Mutex>()
    private val animeProbeSemaphore = Semaphore(4)
    private val mangaProbeSemaphore = Semaphore(5)

    private val _availableExtensions = MutableStateFlow<List<RepoExtensionItem>>(emptyList())
    val availableExtensions: StateFlow<List<RepoExtensionItem>> = _availableExtensions.asStateFlow()

    private val _enabledKeys = MutableStateFlow<Set<String>>(loadEnabledKeys())
    val enabledKeys: StateFlow<Set<String>> = _enabledKeys.asStateFlow()

    private val _loadingKeys = MutableStateFlow<Set<String>>(emptySet())
    val loadingKeys: StateFlow<Set<String>> = _loadingKeys.asStateFlow()

    private val _lastErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val lastErrors: StateFlow<Map<String, String>> = _lastErrors.asStateFlow()

    private val loadedAnimeSources = ConcurrentHashMap<String, List<AnimeSource>>()
    private val loadedMangaSources = ConcurrentHashMap<String, List<Source>>()
    private val originalSources = ConcurrentHashMap<String, List<RepoExtensionItem>>()
    private val repoItems = ConcurrentHashMap<String, List<RepoExtensionItem>>()
    private val classLoaders = ConcurrentHashMap<String, ClassLoader>()
    private val cachedMangas = ConcurrentHashMap<String, SManga>()
    private val cachedChapters = ConcurrentHashMap<String, SChapter>()
    private val cachedPages = ConcurrentHashMap<String, Pair<String, Page>>()
    private val coverExtByUrl = ConcurrentHashMap<String, String>()
    private val cachedAnimes = ConcurrentHashMap<String, SAnime>()
    private val cachedEpisodes = ConcurrentHashMap<String, SEpisode>()

    companion object {
        const val HEADER_EXT_KEY = "X-Tsumugi-Ext-Key"
        const val HEADER_PAGE_KEY = "X-Tsumugi-Page-Key"

        @Volatile
        private var injektInitialized = false

        @OptIn(ExperimentalSerializationApi::class)
        fun ensureInjektInitialized(app: Application, http: OkHttpClient) {
            if (injektInitialized) return
            synchronized(this) {
                if (injektInitialized) return
                val networkHelper = NetworkHelper(app, http)
                val sharedJson = Json {
                    ignoreUnknownKeys = true
                    explicitNulls = false
                    isLenient = true
                }
                val sharedProto = ProtoBuf
                Injekt.importModule(object : InjektModule {
                    override fun InjektRegistrar.registerInjectables() {
                        addSingleton<Application>(app)
                        addSingleton<Context>(app)
                        addSingleton<NetworkHelper>(networkHelper)
                        addSingleton<eu.kanade.tachiyomi.network.AndroidCookieJar>(networkHelper.cookieJar)
                        addSingleton<Json>(sharedJson)
                        addSingleton<ProtoBuf>(sharedProto)
                        addSingletonFactory<OkHttpClient> { networkHelper.client }
                    }
                })
                injektInitialized = true
            }
        }
    }

    private fun loadEnabledKeys(): Set<String> =
        prefs.getStringSet("enabled_keys", emptySet()).orEmpty().toSet()

    private fun saveEnabledKeys(keys: Set<String>) {
        prefs.edit { putStringSet("enabled_keys", keys) }
        _enabledKeys.value = keys
    }

    fun restoreEnabledKeys(keys: Set<String>) {
        saveEnabledKeys(keys)
    }

    fun isRepoMediaId(id: String): Boolean =
        id.startsWith("ext-anime|") || id.startsWith("ext-manga|") ||
            id.startsWith("yz-anime|") || id.startsWith("yz-manga|")

    fun isRepoAnimeMediaId(id: String): Boolean =
        id.startsWith("ext-anime|") || id.startsWith("yz-anime|")

    fun isRepoMangaMediaId(id: String): Boolean =
        id.startsWith("ext-manga|") || id.startsWith("yz-manga|")

    fun getEnabledAnimeExtensions(hideNsfw: Boolean = false): List<RepoExtensionItem> {
        val enabled = _enabledKeys.value
        return _availableExtensions.value.filter { it.isAnime && it.key in enabled && (!hideNsfw || !it.nsfw) }
    }

    fun getEnabledMangaExtensions(hideNsfw: Boolean = false): List<RepoExtensionItem> {
        val enabled = _enabledKeys.value
        return _availableExtensions.value.filter { !it.isAnime && it.key in enabled && (!hideNsfw || !it.nsfw) }
    }

    fun findByKey(key: String): RepoExtensionItem? =
        _availableExtensions.value.firstOrNull { it.key == key }
            ?: originalSources[key.substringBefore(':')]?.firstOrNull { it.key == key }
            ?: _availableExtensions.value.filter { it.apkKey == key }.let { matches ->
                matches.firstOrNull { it.lang.startsWith("pt", ignoreCase = true) }
                    ?: matches.firstOrNull { it.lang.startsWith("en", ignoreCase = true) }
                    ?: matches.firstOrNull()
            }

    fun getRepoExtensionCount(repoId: String): Int =
        repoItems[repoId]?.size ?: 0

    @Synchronized
    fun setExtensionEnabled(key: String, enabled: Boolean) {
        val next = if (enabled) _enabledKeys.value + key else _enabledKeys.value - key
        saveEnabledKeys(next)
    }

    @Synchronized
    fun setExtensionsEnabled(keys: Collection<String>, enabled: Boolean) {
        if (keys.isEmpty()) return
        val next = if (enabled) _enabledKeys.value + keys else _enabledKeys.value - keys.toSet()
        saveEnabledKeys(next)
    }

    private fun indexCacheFile(repoId: String): File =
        File(indexCacheDir, "${repoId.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.json")

    private fun readCachedRepoItems(repoId: String): List<RepoExtensionItem>? = runCatching {
        val f = indexCacheFile(repoId)
        if (!f.exists() || f.length() == 0L) return null
        json.decodeFromString<List<RepoExtensionItem>>(f.readText())
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    private fun writeCachedRepoItems(repoId: String, items: List<RepoExtensionItem>) {
        if (items.isEmpty()) return
        runCatching {
            val f = indexCacheFile(repoId)
            val tmp = File(indexCacheDir, "${f.name}.tmp")
            tmp.writeText(json.encodeToString(items))
            if (!tmp.renameTo(f)) {
                tmp.copyTo(f, overwrite = true)
                tmp.delete()
            }
        }
    }

    @Synchronized
    fun removeRepo(repoId: String) {
        originalSources.remove(repoId)
        repoItems.remove(repoId)
        runCatching { indexCacheFile(repoId).delete() }
        val remaining = repoItems.values.flatten().sortedWith(
            compareBy<RepoExtensionItem> { langPriority(it.lang) }.thenBy { it.name.lowercase(Locale.ROOT) }
        )
        _availableExtensions.value = remaining
        val validKeys = remaining.map { it.key }.toSet()
        saveEnabledKeys(_enabledKeys.value.filter { it in validKeys }.toSet())
    }

    private fun langPriority(lang: String): Int = when {
        lang.startsWith("pt", true) -> 0
        lang.equals("all", true) -> 1
        lang.startsWith("en", true) -> 2
        lang.startsWith("es", true) -> 3
        else -> 4
    }

    suspend fun loadSavedRepos(extensions: List<ExtensionEntity>) = coroutineScope {
        val repos = extensions.filter {
            it.enabled && (it.kind == ExtensionKind.ANIKKU_REPO || it.kind == ExtensionKind.MIHON_REPO)
        }
        // Populate cached indexes from disk immediately so search/details have sources on frame 1.
        withContext(Dispatchers.IO) {
            repos.forEach { repo ->
                if (repoItems[repo.id].isNullOrEmpty()) {
                    readCachedRepoItems(repo.id)?.let { cached ->
                        publishRepo(repo.id, cached.uniqueSourceKeys())
                    }
                }
            }
        }
        repos.map { repo ->
            async { runCatching { refreshRepo(repo) } }
        }.awaitAll()
    }

    /**
     * Fetches and parses any user-supplied extension repository URL (v2 Protobuf `index.pb`,
     * `repo.json` with `index_v2` redirect, or v1 JSON `index.min.json`).
     */
    suspend fun fetchAndParseIndex(
        rawUrl: String,
        repoId: String = "probe",
        repoName: String = "Repositório",
        forceAnimeHint: Boolean? = null
    ): ParsedRepoSummary = withContext(Dispatchers.IO) {
        fetchAndParseInternal(
            indexUrl = rawUrl.trim(),
            repoId = repoId,
            repoName = repoName,
            forceAnimeHint = forceAnimeHint,
            depth = 0
        )
    }

    private fun fetchBytes(url: String): ByteArray {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Tsumugi/1.0 (Android)")
            .build()
        return sourceDownloads.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code} ao acessar repositório")
            res.body.bytes()
        }
    }

    private fun decompressIfGzipped(raw: ByteArray): ByteArray {
        if (raw.size >= 2 && raw[0] == 0x1f.toByte() && raw[1] == 0x8b.toByte()) {
            return GZIPInputStream(ByteArrayInputStream(raw)).use { it.readBytes() }
        }
        return raw
    }

    private fun fetchAndParseInternal(
        indexUrl: String,
        repoId: String,
        repoName: String,
        forceAnimeHint: Boolean?,
        depth: Int
    ): ParsedRepoSummary {
        if (depth > 3) error("Redirecionamento excessivo no índice do repositório.")
        val baseUrl = indexUrl.substringBeforeLast("/")
        val rawBytes = decompressIfGzipped(fetchBytes(indexUrl))
        val firstNonWs = rawBytes.firstOrNull { it != 0x20.toByte() && it != 0x09.toByte() && it != 0x0A.toByte() && it != 0x0D.toByte() }

        return when (firstNonWs) {
            // JSON Array: legacy v1 index.min.json
            '['.code.toByte() -> {
                val text = String(rawBytes, Charsets.UTF_8).trimStart()
                val arr = json.parseToJsonElement(text).jsonArray
                val items = parseV1JsonArray(arr, repoId, repoName, baseUrl, forceAnimeHint)
                // If v1 array contains only outdated placeholder banners, check sibling index.pb / repo.json automatically!
                if (items.isEmpty() && depth == 0) {
                    val siblingPb = "$baseUrl/index.pb"
                    val siblingRepo = "$baseUrl/repo.json"
                    runCatching {
                        return fetchAndParseInternal(siblingPb, repoId, repoName, forceAnimeHint, depth + 1)
                    }
                    runCatching {
                        return fetchAndParseInternal(siblingRepo, repoId, repoName, forceAnimeHint, depth + 1)
                    }
                }
                val isAnime = forceAnimeHint ?: (items.count { it.isAnime } >= (items.size + 1) / 2 && items.isNotEmpty())
                ParsedRepoSummary(name = null, isAnime = isAnime, items = items, resolvedIndexUrl = indexUrl)
            }

            // JSON Object: repo.json (meta + optional index_v2) OR v2 JSON store
            '{'.code.toByte() -> {
                val text = String(rawBytes, Charsets.UTF_8).trimStart()
                val obj = json.parseToJsonElement(text).jsonObject
                val repoIcon = (obj["iconUrl"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull ?: (obj["icon"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                val indexV2 = obj["index_v2"]?.jsonPrimitive?.contentOrNull
                    ?: obj["indexV2"]?.jsonPrimitive?.contentOrNull
                if (!indexV2.isNullOrBlank()) {
                    val nextUrl = if (indexV2.startsWith("http", true)) indexV2 else "$baseUrl/${indexV2.removePrefix("/")}"
                    return fetchAndParseInternal(nextUrl, repoId, repoName, forceAnimeHint, depth + 1)
                }
                // Check legacy repo.json with meta only -> load sibling index.pb or index.min.json
                val metaName = obj["meta"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                    ?: obj["name"]?.jsonPrimitive?.contentOrNull
                val extListUrl = obj["extensionListUrl"]?.jsonPrimitive?.contentOrNull
                if (!extListUrl.isNullOrBlank()) {
                    val nextUrl = if (extListUrl.startsWith("http", true)) extListUrl else "$baseUrl/${extListUrl.removePrefix("/")}"
                    val listBytes = decompressIfGzipped(fetchBytes(nextUrl))
                    val extList = decodeV2ListBytes(listBytes)
                    val items = mapV2Extensions(extList.extensions, repoId, metaName ?: repoName, baseUrl, forceAnimeHint)
                    val isAnime = forceAnimeHint ?: (items.count { it.isAnime } >= (items.size + 1) / 2 && items.isNotEmpty())
                    return ParsedRepoSummary(name = metaName, isAnime = isAnime, items = items, resolvedIndexUrl = indexUrl, iconUrl = repoIcon)
                }
                if (obj["extensionList"] != null || obj["extensions"] != null) {
                    val store = runCatching { json.decodeFromString(ExtensionStoreV2Proto.serializer(), text) }.getOrNull()
                    val list = store?.extensionList
                        ?: runCatching { json.decodeFromString(ExtensionStoreV2Proto.ExtensionListV2Proto.serializer(), text) }.getOrNull()
                    if (list != null && list.extensions.isNotEmpty()) {
                        val resolvedName = store?.name?.takeIf { it.isNotBlank() } ?: metaName
                        val items = mapV2Extensions(list.extensions, repoId, resolvedName ?: repoName, baseUrl, forceAnimeHint)
                        val isAnime = forceAnimeHint ?: (items.count { it.isAnime } >= (items.size + 1) / 2 && items.isNotEmpty())
                        return ParsedRepoSummary(name = resolvedName, isAnime = isAnime, items = items, resolvedIndexUrl = indexUrl, iconUrl = repoIcon)
                    }
                }
                if (obj["meta"] != null && depth == 0) {
                    runCatching {
                        val pbRes = fetchAndParseInternal("$baseUrl/index.pb", repoId, metaName ?: repoName, forceAnimeHint, depth + 1)
                        return pbRes.copy(name = pbRes.name ?: metaName)
                    }
                    runCatching {
                        val v1Res = fetchAndParseInternal("$baseUrl/index.min.json", repoId, metaName ?: repoName, forceAnimeHint, depth + 1)
                        return v1Res.copy(name = v1Res.name ?: metaName)
                    }
                }
                error("Objeto JSON não corresponde a um repositório de extensões compatível.")
            }

            // Binary Protocol Buffers: v2 index.pb
            else -> {
                val store = runCatching {
                    proto.decodeFromByteArray<ExtensionStoreV2Proto>(rawBytes)
                }.getOrNull()

                val rawExtList: List<ExtensionStoreV2Proto.ExtensionV2Proto> = when {
                    store?.extensionList?.extensions?.isNotEmpty() == true -> store.extensionList.extensions
                    !store?.extensionListUrl.isNullOrBlank() -> {
                        val listUrl = store!!.extensionListUrl!!.let {
                            if (it.startsWith("http", true)) it else "$baseUrl/${it.removePrefix("/")}"
                        }
                        val listBytes = decompressIfGzipped(fetchBytes(listUrl))
                        decodeV2ListBytes(listBytes).extensions
                    }
                    else -> {
                        // Fallback: raw ExtensionListV2Proto directly
                        proto.decodeFromByteArray<ExtensionStoreV2Proto.ExtensionListV2Proto>(rawBytes).extensions
                    }
                }

                if (rawExtList.isEmpty()) {
                    error("Índice Protobuf (index.pb) vazio ou não reconhecido.")
                }
                val storeName = store?.name?.takeIf { it.isNotBlank() }
                val items = mapV2Extensions(rawExtList, repoId, storeName ?: repoName, baseUrl, forceAnimeHint)
                val isAnime = forceAnimeHint ?: (items.count { it.isAnime } >= (items.size + 1) / 2 && items.isNotEmpty())
                ParsedRepoSummary(
                    iconUrl = store?.iconUrl,
                    name = storeName,
                    isAnime = isAnime,
                    items = items,
                    resolvedIndexUrl = indexUrl
                )
            }
        }
    }

    private fun decodeV2ListBytes(bytes: ByteArray): ExtensionStoreV2Proto.ExtensionListV2Proto {
        val first = bytes.firstOrNull { it != 0x20.toByte() && it != 0x09.toByte() && it != 0x0A.toByte() && it != 0x0D.toByte() }
        return if (first == '{'.code.toByte()) {
            json.decodeFromString(ExtensionStoreV2Proto.ExtensionListV2Proto.serializer(), String(bytes, Charsets.UTF_8))
        } else {
            proto.decodeFromByteArray(bytes)
        }
    }

    private fun parseV1JsonArray(
        arr: JsonArray,
        repoId: String,
        repoName: String,
        baseUrl: String,
        forceAnimeHint: Boolean?
    ): List<RepoExtensionItem> {
        return arr.flatMap { el ->
            val obj = el as? JsonObject ?: return@flatMap emptyList()
            val pkg = obj["pkg"]?.jsonPrimitive?.contentOrNull ?: return@flatMap emptyList()
            val apk = obj["apk"]?.jsonPrimitive?.contentOrNull ?: return@flatMap emptyList()
            val rawName = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@flatMap emptyList()
            if (rawName.contains("Outdated App", true) || rawName.contains("Update to Mihon", true)) {
                return@flatMap emptyList()
            }
            val lang = obj["lang"]?.jsonPrimitive?.contentOrNull ?: "all"
            val version = obj["version"]?.jsonPrimitive?.contentOrNull ?: "1.0"
            val nsfw = (obj["nsfw"]?.jsonPrimitive?.intOrNull ?: 0) != 0
            val isAnime = forceAnimeHint ?: (pkg.contains(".animeextension.") || apk.startsWith("aniyomi-", true))
            val cleanName = cleanExtensionName(rawName)
            val resolvedApkUrl = if (apk.startsWith("http", true)) apk else "$baseUrl/apk/$apk"
            val iconUrl = "$baseUrl/icon/$pkg.png"
            val apkKey = "$repoId:$pkg"

            val rawSources = obj["sources"]?.jsonArray?.mapNotNull { it as? JsonObject }.orEmpty()
            if (rawSources.size > 1) {
                val langCounts = rawSources.groupingBy {
                    (it["lang"]?.jsonPrimitive?.contentOrNull ?: lang).trim().lowercase(Locale.ROOT)
                }.eachCount()
                rawSources.map { srcObj ->
                    val srcLang = (srcObj["lang"]?.jsonPrimitive?.contentOrNull ?: lang).trim().ifBlank { "all" }
                    val srcName = cleanExtensionName(srcObj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: cleanName)
                    val srcId = srcObj["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                        ?: srcObj["id"]?.jsonPrimitive?.longOrNull
                    val normLang = srcLang.lowercase(Locale.ROOT)
                    val itemKey = if ((langCounts[normLang] ?: 0) > 1 && srcId != null) {
                        "$apkKey:$normLang:$srcId"
                    } else {
                        "$apkKey:$normLang"
                    }
                    RepoExtensionItem(
                        repoId = repoId,
                        repoName = repoName,
                        repoBaseUrl = baseUrl,
                        isAnime = isAnime,
                        name = srcName,
                        pkg = pkg,
                        apkFileName = apk.substringAfterLast("/"),
                        apkUrl = resolvedApkUrl,
                        iconUrl = iconUrl,
                        lang = srcLang,
                        version = version,
                        nsfw = nsfw,
                        sourceId = srcId,
                        apkKey = apkKey,
                        key = itemKey
                    )
                }
            } else {
                val singleSrc = rawSources.firstOrNull()
                val singleLang = singleSrc?.get("lang")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() } ?: lang
                val singleId = singleSrc?.get("id")?.jsonPrimitive?.contentOrNull?.toLongOrNull()
                    ?: singleSrc?.get("id")?.jsonPrimitive?.longOrNull
                listOf(
                    RepoExtensionItem(
                        repoId = repoId,
                        repoName = repoName,
                        repoBaseUrl = baseUrl,
                        isAnime = isAnime,
                        name = cleanName,
                        pkg = pkg,
                        apkFileName = apk.substringAfterLast("/"),
                        apkUrl = resolvedApkUrl,
                        iconUrl = iconUrl,
                        lang = singleLang,
                        version = version,
                        nsfw = nsfw,
                        sourceId = singleId,
                        apkKey = apkKey,
                        key = apkKey
                    )
                )
            }
        }
    }

    private fun mapV2Extensions(
        list: List<ExtensionStoreV2Proto.ExtensionV2Proto>,
        repoId: String,
        repoName: String,
        baseUrl: String,
        forceAnimeHint: Boolean?
    ): List<RepoExtensionItem> {
        return list.flatMap { ext ->
            val pkg = ext.packageName.trim().ifBlank { return@flatMap emptyList() }
            val rawApk = ext.resources.apkUrl.trim().ifBlank { return@flatMap emptyList() }
            val apkUrl = if (rawApk.startsWith("http", true)) rawApk else "$baseUrl/${rawApk.removePrefix("/")}"
            val rawIcon = ext.resources.iconUrl.trim()
            val iconUrl = when {
                rawIcon.isBlank() -> "$baseUrl/icon/$pkg.png"
                rawIcon.startsWith("http", true) -> rawIcon
                else -> "$baseUrl/${rawIcon.removePrefix("/")}"
            }
            val isAnime = forceAnimeHint ?: (pkg.contains(".animeextension.") || apkUrl.contains("aniyomi-", true))
            val nsfw = ext.contentWarning == 3
            val cleanExtName = cleanExtensionName(ext.name.ifBlank { pkg.substringAfterLast(".") })
            val version = ext.versionName.ifBlank { ext.versionCode.toString() }
            val apkKey = "$repoId:$pkg"

            if (ext.sources.size > 1) {
                val langCounts = ext.sources.groupingBy {
                    it.language.trim().ifBlank { "all" }.lowercase(Locale.ROOT)
                }.eachCount()
                ext.sources.map { src ->
                    val srcLang = src.language.trim().ifBlank { "all" }
                    val normLang = srcLang.lowercase(Locale.ROOT)
                    val srcName = cleanExtensionName(src.name.ifBlank { cleanExtName })
                    val srcId = src.id.takeIf { it != 0L }
                    val itemKey = if ((langCounts[normLang] ?: 0) > 1 && srcId != null) {
                        "$apkKey:$normLang:$srcId"
                    } else {
                        "$apkKey:$normLang"
                    }
                    RepoExtensionItem(
                        repoId = repoId,
                        repoName = repoName,
                        repoBaseUrl = baseUrl,
                        isAnime = isAnime,
                        name = srcName,
                        pkg = pkg,
                        apkFileName = apkUrl.substringAfterLast("/"),
                        apkUrl = apkUrl,
                        iconUrl = iconUrl,
                        lang = srcLang,
                        version = version,
                        nsfw = nsfw,
                        sourceId = srcId,
                        apkKey = apkKey,
                        key = itemKey
                    )
                }
            } else {
                val singleSrc = ext.sources.firstOrNull()
                val singleLang = singleSrc?.language?.trim()?.takeIf { it.isNotBlank() } ?: "all"
                val singleId = singleSrc?.id?.takeIf { it != 0L }
                listOf(
                    RepoExtensionItem(
                        repoId = repoId,
                        repoName = repoName,
                        repoBaseUrl = baseUrl,
                        isAnime = isAnime,
                        name = cleanExtName,
                        pkg = pkg,
                        apkFileName = apkUrl.substringAfterLast("/"),
                        apkUrl = apkUrl,
                        iconUrl = iconUrl,
                        lang = singleLang,
                        version = version,
                        nsfw = nsfw,
                        sourceId = singleId,
                        apkKey = apkKey,
                        key = apkKey
                    )
                )
            }
        }
    }

    private fun cleanExtensionName(raw: String): String = raw
        .removePrefix("Aniyomi: ")
        .removePrefix("Tachiyomi: ")
        .removePrefix("Mihon: ")
        .trim()

    suspend fun refreshRepo(repo: ExtensionEntity): List<RepoExtensionItem> = withContext(Dispatchers.IO) {
        val forceAnimeHint = when (repo.kind) {
            ExtensionKind.ANIKKU_REPO -> true
            ExtensionKind.MIHON_REPO -> false
            else -> null
        }
        val summary = fetchAndParseIndex(
            rawUrl = repo.url,
            repoId = repo.id,
            repoName = repo.name,
            forceAnimeHint = forceAnimeHint
        )
        sourceIcons.save(repo.id, summary.resolvedIndexUrl, summary.iconUrl)
        val deduped = summary.items.uniqueSourceKeys()
        writeCachedRepoItems(repo.id, deduped)
        publishRepo(repo.id, deduped)
    }

    @Synchronized
    private fun publishRepo(repoId: String, raw: List<RepoExtensionItem>): List<RepoExtensionItem> {
        originalSources[repoId] = raw
        val curEnabled = _enabledKeys.value
        val uniqueItems = raw.visibleSources(curEnabled)
        repoItems[repoId] = uniqueItems
        val allSorted = repoItems.values.flatten().sortedWith(
            compareBy<RepoExtensionItem> { langPriority(it.lang) }.thenBy { it.name.lowercase(Locale.ROOT) }
        )
        _availableExtensions.value = allSorted

        // Auto-migrate legacy multi-lang apkKeys (e.g. "$repoId:$pkg") to their PT-BR (or EN) sub-source
        val directKeys = uniqueItems.map { it.key }.toSet()
        val byApkKey = uniqueItems.groupBy { it.apkKey }
        val migrated = LinkedHashSet(curEnabled)
        // Only remove redundant selections belonging to this loaded repository.
        var changed = migrated.removeAll(raw.map { it.key }.filterNot { it in directKeys }.toSet())
        for (oldKey in curEnabled) {
            if (oldKey !in directKeys) {
                val children = byApkKey[oldKey]
                if (!children.isNullOrEmpty()) {
                    migrated.remove(oldKey)
                    val preferred = children.filter { it.lang.startsWith("pt", ignoreCase = true) }
                        .ifEmpty { children.filter { it.lang.startsWith("en", ignoreCase = true) } }
                        .ifEmpty { listOf(children.first()) }
                    preferred.forEach { migrated.add(it.key) }
                    changed = true
                }
            }
        }
        if (changed) saveEnabledKeys(migrated)

        return uniqueItems
    }

    private suspend fun ensureApkDownloaded(item: RepoExtensionItem): File = withContext(Dispatchers.IO) {
        val safeName = "${item.pkg.replace(Regex("[^a-zA-Z0-9._-]"), "_")}_v${item.version.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.apk"
        val target = File(apkDir, safeName)
        if (target.exists() && target.length() > 1024L) {
            target.setWritable(false, false)
            target.setReadOnly()
            return@withContext target
        }

        val prefix = "${item.pkg.replace(Regex("[^a-zA-Z0-9._-]"), "_")}_v"
        apkDir.listFiles()?.filter { it.name.startsWith(prefix) }?.forEach {
            runCatching { it.setWritable(true); it.delete() }
        }

        val tmp = File(apkDir, "$safeName.tmp")
        val req = Request.Builder()
            .url(item.apkUrl)
            .header("User-Agent", platformAppUserAgent())
            .build()
        sourceDownloads.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code} ao baixar ${item.name}")
            tmp.outputStream().use { out ->
                res.body.byteStream().copyTo(out)
            }
        }
        if (target.exists()) {
            target.setWritable(true)
            target.delete()
        }
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        target.setWritable(false, false)
        target.setReadOnly()
        target
    }

    // A repository refresh can replace the APK while the app remains open.
    private val RepoExtensionItem.runtimeKey get() = "$apkKey@$version"

    private suspend fun loadRawInstances(item: RepoExtensionItem): List<Any> {
        val cacheKey = item.runtimeKey
        val lock = loadLocks.getOrPut(item.apkKey) { Mutex() }
        return lock.withLock {
        if (item.isAnime) {
            loadedAnimeSources[cacheKey]?.let { if (it.isNotEmpty()) return@withLock it }
        } else {
            loadedMangaSources[cacheKey]?.let { if (it.isNotEmpty()) return@withLock it }
        }

        _loadingKeys.update { it + item.key }
        try {
            val apkFile = ensureApkDownloaded(item)
            val archive = platformInspectAndLoadExtensionApk(
                context = context,
                apkFile = apkFile,
                fallbackPkg = item.pkg,
                displayName = item.name,
                isAnime = item.isAnime
            )
            val loader = classLoaders.getOrPut(cacheKey) { archive.classLoader }

            val instances = archive.classNames.flatMap { fullClassName ->
                val cls = Class.forName(fullClassName, false, loader)
                val obj = cls.getDeclaredConstructor().newInstance()
                when (obj) {
                    is AnimeSourceFactory -> obj.createSources()
                    is SourceFactory -> obj.createSources()
                    else -> listOf(obj)
                }
            }

            val animeList = instances.filterIsInstance<AnimeSource>()
            val mangaList = instances.filterIsInstance<Source>()
            if (animeList.isNotEmpty()) loadedAnimeSources[cacheKey] = animeList
            if (mangaList.isNotEmpty()) loadedMangaSources[cacheKey] = mangaList
            _lastErrors.update { it - item.key }
            instances
        } catch (t: Throwable) {
            android.util.Log.e("TsumugiExtRepo", "Failed to load · " + t.javaClass.simpleName)
            _lastErrors.update { it + (item.key to (t.message ?: t.javaClass.simpleName)) }
            throw t
        } finally {
            _loadingKeys.update { it - item.key }
        }
        }
    }

    suspend fun loadAnimeSources(item: RepoExtensionItem): List<AnimeSource> {
        loadedAnimeSources[item.runtimeKey]?.let { if (it.isNotEmpty()) return it }
        return withContext(Dispatchers.IO) {
            loadRawInstances(item).filterIsInstance<AnimeSource>()
        }
    }

    suspend fun loadMangaSources(item: RepoExtensionItem): List<Source> {
        loadedMangaSources[item.runtimeKey]?.let { if (it.isNotEmpty()) return it }
        return withContext(Dispatchers.IO) {
            loadRawInstances(item).filterIsInstance<Source>()
        }
    }

    private fun pickMangaSource(item: RepoExtensionItem, sources: List<Source>): Source? {
        if (sources.isEmpty()) return null
        if (sources.size == 1) return sources.first()
        item.sourceId?.let { targetId ->
            sources.firstOrNull { it.id == targetId }?.let { return it }
        }
        val targetLang = item.lang.trim()
        if (targetLang.isNotBlank() && !targetLang.equals("all", ignoreCase = true)) {
            sources.firstOrNull { it.lang.equals(targetLang, ignoreCase = true) }?.let { return it }
            val baseLang = targetLang.substringBefore('-').substringBefore('_')
            sources.firstOrNull {
                it.lang.substringBefore('-').substringBefore('_').equals(baseLang, ignoreCase = true)
            }?.let { return it }
        }
        return sources.firstOrNull { it.lang.startsWith("pt", ignoreCase = true) }
            ?: sources.firstOrNull { it.lang.startsWith("en", ignoreCase = true) }
            ?: sources.first()
    }

    private fun pickAnimeSource(item: RepoExtensionItem, sources: List<AnimeSource>): AnimeSource? {
        if (sources.isEmpty()) return null
        if (sources.size == 1) return sources.first()
        item.sourceId?.let { targetId ->
            sources.firstOrNull { it.id == targetId }?.let { return it }
        }
        val targetLang = item.lang.trim()
        if (targetLang.isNotBlank() && !targetLang.equals("all", ignoreCase = true)) {
            sources.firstOrNull { it.lang.equals(targetLang, ignoreCase = true) }?.let { return it }
            val baseLang = targetLang.substringBefore('-').substringBefore('_')
            sources.firstOrNull {
                it.lang.substringBefore('-').substringBefore('_').equals(baseLang, ignoreCase = true)
            }?.let { return it }
        }
        return sources.firstOrNull { it.lang.startsWith("pt", ignoreCase = true) }
            ?: sources.firstOrNull { it.lang.startsWith("en", ignoreCase = true) }
            ?: sources.first()
    }

    private suspend fun resolveMangaSource(item: RepoExtensionItem): Source? =
        pickMangaSource(item, loadMangaSources(item))

    private suspend fun resolveAnimeSource(item: RepoExtensionItem): AnimeSource? =
        pickAnimeSource(item, loadAnimeSources(item))

    private fun registerCoverRoute(url: String?, extKey: String) {
        if (url.isNullOrBlank() || !url.startsWith("http", ignoreCase = true)) return
        if (coverExtByUrl.size > 2000) coverExtByUrl.clear()
        coverExtByUrl[url] = extKey
        val withoutFragment = url.substringBefore('#')
        if (withoutFragment != url) coverExtByUrl[withoutFragment] = extKey
    }

    /**
     * Routes Coil / DownloadManager / Gallery image requests through the owning extension's
     * [HttpSource.client] and [HttpSource.buildImageRequest] when present, so extension-specific
     * interceptors (e.g. MANGA Plus XOR decryption, MangaFire descrambling, auth headers/cookies)
     * run identically to Mihon/Komikku.
     */
    fun createImageCall(request: Request, fallbackClient: OkHttpClient): okhttp3.Call {
        val pageKey = request.header(HEADER_PAGE_KEY)
        val cachedPageEntry = pageKey?.let { cachedPages[it] }
        val urlStr = request.url.toString()
        val extKey = cachedPageEntry?.first
            ?: request.header(HEADER_EXT_KEY)
            ?: coverExtByUrl[urlStr]
            ?: coverExtByUrl[urlStr.substringBefore('#')]

        if (extKey != null) {
            val ext = findByKey(extKey)
            if (ext != null && !ext.isAnime) {
                val loaded = loadedMangaSources[ext.runtimeKey] ?: if (Looper.myLooper() != Looper.getMainLooper()) {
                    runCatching { runBlocking { loadMangaSources(ext) } }.getOrNull()
                } else null
                val httpSrc = loaded?.let { pickMangaSource(ext, it) as? HttpSource }
                if (httpSrc != null) {
                    if (cachedPageEntry != null) {
                        val extReq = runCatching { httpSrc.buildImageRequest(cachedPageEntry.second) }.getOrNull()
                        if (extReq != null) {
                            return httpSrc.client.newCall(extReq)
                        }
                    }
                    val cleanBuilder = request.newBuilder()
                        .removeHeader(HEADER_EXT_KEY)
                        .removeHeader(HEADER_PAGE_KEY)
                    val defaultHeaders = runCatching { httpSrc.headers }.getOrNull()
                    if (defaultHeaders != null) {
                        for (i in 0 until defaultHeaders.size) {
                            val name = defaultHeaders.name(i)
                            if (request.header(name) == null) {
                                cleanBuilder.header(name, defaultHeaders.value(i))
                            }
                        }
                    }
                    return httpSrc.client.newCall(cleanBuilder.build())
                }
            }
        }

        val cleanReq = if (request.header(HEADER_EXT_KEY) != null || request.header(HEADER_PAGE_KEY) != null) {
            request.newBuilder()
                .removeHeader(HEADER_EXT_KEY)
                .removeHeader(HEADER_PAGE_KEY)
                .build()
        } else {
            request
        }
        return fallbackClient.newCall(cleanReq)
    }

    suspend fun preloadExtension(item: RepoExtensionItem): Result<Int> = runCatching {
        val loaded = if (item.isAnime) loadAnimeSources(item).size else loadMangaSources(item).size
        if (loaded <= 0) error("Nenhuma fonte encontrada dentro de ${item.name}.")
        loaded
    }

    // -------------------------------------------------------------------------
    // ANIME — Browse, Details, Episodes & Stream Extraction
    // -------------------------------------------------------------------------
    private fun encodeUrl(url: String): String =
        Base64.encodeToString(url.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP)

    private fun decodeUrl(encoded: String): String =
        runCatching { String(Base64.decode(encoded, Base64.URL_SAFE), Charsets.UTF_8) }.getOrDefault(encoded)

    fun makeAnimeMediaId(extKey: String, animeUrl: String): String =
        "ext-anime|$extKey|${encodeUrl(animeUrl)}"

    fun makeMangaMediaId(extKey: String, mangaUrl: String): String =
        "ext-manga|$extKey|${encodeUrl(mangaUrl)}"

    private fun parseMediaId(mediaId: String): Pair<String, String>? {
        val parts = mediaId.split("|", limit = 3)
        if (parts.size < 3) return null
        return parts[1] to decodeUrl(parts[2])
    }

    private fun sAnimeToCatalogItem(ext: RepoExtensionItem, anime: SAnime): CatalogItem {
        val id = makeAnimeMediaId(ext.key, anime.url)
        cachedAnimes[id] = anime
        return CatalogItem(
            id = id,
            type = MediaType.VIDEO,
            subtype = VideoSubtype.ANIME,
            source = "extrepo:${ext.key}",
            title = anime.title.ifBlank { "Sem título" },
            subtitle = listOfNotNull(ext.name, anime.genre?.substringBefore(",")).joinToString(" · "),
            description = anime.description,
            coverUrl = anime.thumbnail_url,
            backdropUrl = anime.background_url ?: anime.thumbnail_url,
            language = ext.lang, credits = listOfNotNull(anime.author, anime.artist),
            genres = anime.getGenres().orEmpty()
        )
    }

    private suspend fun searchAnime(src: AnimeCatalogueSource, page: Int, query: String): eu.kanade.tachiyomi.animesource.model.AnimesPage {
        val filters = runCatching { src.getFilterList() }.getOrElse { AnimeFilterList() }
        return try {
            src.getSearchAnime(page, query, filters)
        } catch (missing: NoSuchElementException) {
            // Some sources initially expose a placeholder while their filters load.
            repeat(4) {
                kotlinx.coroutines.delay(400)
                val ready = src.getFilterList()
                if (ready.size > filters.size) return src.getSearchAnime(page, query, ready)
            }
            throw missing
        }
    }

    internal suspend fun browseOptions(item: RepoExtensionItem): RepoOptions = withContext(Dispatchers.IO) {
        if (item.isAnime) {
            val src = requireNotNull(resolveAnimeSource(item))
            RepoOptions(src.supportsLatest, anime = src.getFilterList())
        } else {
            val src = requireNotNull(resolveMangaSource(item))
            RepoOptions(src.supportsLatest, manga = src.getFilterList())
        }
    }

    internal suspend fun browsePage(
        item: RepoExtensionItem, page: Int, query: String, latest: Boolean,
        options: RepoOptions?, values: Picks
    ): SourcePage = withContext(Dispatchers.IO) {
        val sem = if (item.isAnime) animeProbeSemaphore else mangaProbeSemaphore
        sem.withPermit {
            val filtered = values.isNotEmpty()
            suspend fun load(): SourcePage {
                if (filtered) requireNotNull(options).apply(values)
                if (item.isAnime) {
                    val src = requireNotNull(resolveAnimeSource(item) as? AnimeCatalogueSource)
                    val result = when {
                        filtered -> src.getSearchAnime(page, query, requireNotNull(options?.anime))
                        query.isNotEmpty() -> searchAnime(src, page, query)
                        latest -> src.getLatestUpdates(page)
                        else -> src.getPopularAnime(page)
                    }
                    return SourcePage(result.animes.map { sAnimeToCatalogItem(item, it) }, result.hasNextPage)
                }
                val src = requireNotNull(resolveMangaSource(item))
                val result = when {
                    filtered -> src.getSearchManga(page, query, requireNotNull(options?.manga))
                    query.isNotEmpty() -> src.getSearchManga(page, query, src.getFilterList())
                    latest -> src.getLatestUpdates(page)
                    else -> src.getPopularManga(page)
                }
                return SourcePage(result.mangas.map { sMangaToCatalogItem(item, it) }, result.hasNextPage)
            }
            if (filtered) requireNotNull(options).lock.withLock { load() } else load()
        }
    }

    suspend fun browseAnime(
        item: RepoExtensionItem,
        page: Int = 1,
        query: String? = null
    ): List<CatalogItem> = withContext(Dispatchers.IO) {
        val src = withTimeoutOrNull(25_000) {
            resolveAnimeSource(item) as? AnimeCatalogueSource
        } ?: error("Anime source unavailable")
        animeProbeSemaphore.withPermit {
            withTimeoutOrNull(14_000) {
                try {
                    val pageRes = if (!query.isNullOrBlank()) {
                        searchAnime(src, page, query.trim())
                    } else {
                        src.getPopularAnime(page)
                    }
                    pageRes.animes.map { sAnimeToCatalogItem(item, it) }
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (err: Error) {
                    android.util.Log.e("TsumugiExtRepo", "Error browsing anime · " + err.javaClass.simpleName)
                    throw RuntimeException(err.message ?: err.javaClass.simpleName, err)
                }
            } ?: error("Timeout")
        }
    }

    @Suppress("DEPRECATION")
    suspend fun fetchAnimeDetailsAndEpisodes(mediaId: String): Pair<CatalogItem?, List<EpisodeItem>> =
        withContext(Dispatchers.IO) {
            val (extKey, animeUrl) = parseMediaId(mediaId) ?: return@withContext (null to emptyList())
            val ext = findByKey(extKey) ?: return@withContext (null to emptyList())
            val src = resolveAnimeSource(ext) ?: return@withContext (null to emptyList())

            val stub = cachedAnimes[mediaId] ?: SAnime.create().apply { url = animeUrl; title = "" }
            val details = runCatching { src.getAnimeDetails(stub) }.getOrDefault(stub).apply {
                if (url.isBlank()) url = animeUrl
            }
            val episodes = runCatching { src.getEpisodeList(details) }.getOrDefault(emptyList())
            val baseSeason = animeSeason(details.title) ?: animeSeason(stub.title) ?: details.season_number.toInt().takeIf { it > 0 } ?: 1
            val mappedEps = episodes.mapIndexed { idx, ep ->
                val (season, epNum) = animeNumber(ep.name, ep.episode_number, episodes.size - idx, baseSeason)
                val epId = "ext-ep|$extKey|${encodeUrl(ep.url)}"
                cachedEpisodes[epId] = ep
                val cleanEpName = ep.name.trim().trimEnd('-', ':', '·', '—', '–').trim()
                EpisodeItem(
                    id = epId,
                    title = cleanEpName.ifBlank { "Episódio $epNum" },
                    season = season,
                    episode = epNum,
                    thumbnail = ep.preview_url,
                    overview = ep.summary
                )
            }.sortedWith(compareBy<EpisodeItem> { it.season }.thenBy { it.episode })
            sAnimeToCatalogItem(ext, details) to mappedEps
        }

    suspend fun fetchStreamsForRepoEpisode(episodeId: String): List<StreamSource> =
        withContext(Dispatchers.IO) {
            val parts = episodeId.split("|", limit = 3)
            if (parts.size < 3 || (parts[0] != "ext-ep" && parts[0] != "yz-ep")) return@withContext emptyList()
            val extKey = parts[1]
            val epUrl = decodeUrl(parts[2])
            val ext = findByKey(extKey) ?: return@withContext emptyList()
            val src = resolveAnimeSource(ext) ?: return@withContext emptyList()
            extractStreamsFromSource(ext, src, epUrl, cachedEpisodes[episodeId])
        }

    @Suppress("DEPRECATION")
    private suspend fun extractStreamsFromSource(
        ext: RepoExtensionItem,
        src: AnimeSource,
        episodeUrl: String,
        cachedEp: SEpisode? = null
    ): List<StreamSource> {
        val ep = cachedEp ?: SEpisode.create().apply { url = episodeUrl; name = "" }
        val defaultHeaders = (src as? AnimeHttpSource)?.headers?.toMultimap()
            ?.mapValues { it.value.lastOrNull().orEmpty() }
            .orEmpty()

        val videos = buildList {
            val hosters = runCatching { src.getHosterList(ep) }.getOrDefault(emptyList())
            if (hosters.isNotEmpty()) {
                for (h in hosters.take(6)) {
                    val preloaded = h.videoList
                    if (!preloaded.isNullOrEmpty()) {
                        addAll(preloaded)
                    } else {
                        val resolved = runCatching {
                            withTimeoutOrNull(7_000) { src.getVideoList(h) }
                        }.getOrNull().orEmpty()
                        addAll(resolved)
                    }
                }
            }
            if (hosters.isEmpty()) {
                val legacy = runCatching {
                    withTimeoutOrNull(10_000) { src.getVideoList(ep) }
                }.getOrNull().orEmpty()
                addAll(legacy)
            }
        }

        val source = src as? AnimeHttpSource
        return videos.sortedByDescending { it.preferred }.mapIndexedNotNull { idx, raw ->
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            val v = if (source != null && !raw.initialized) {
                try {
                    withTimeoutOrNull(6_000) { source.resolveVideo(raw) } ?: return@mapIndexedNotNull null
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) { return@mapIndexedNotNull null }
            } else raw
            // Legacy url identifies the embed page, not necessarily a playable file.
            val streamUrl = v.videoUrl.trim().takeIf { it.startsWith("http", true) }
                ?: if (source != null && v.url.startsWith("http", true)) {
                    try {
                        withTimeoutOrNull(6_000) { source.getVideoUrl(v) }
                            ?.takeIf { it.startsWith("http", true) }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) { null }
                } else null
            if (streamUrl == null) return@mapIndexedNotNull null
            val mergedHeaders = java.util.TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER)
            mergedHeaders.putAll(defaultHeaders)
            for (h in listOfNotNull(raw.headers, v.headers)) {
                for (i in 0 until h.size) mergedHeaders[h.name(i)] = h.value(i)
            }
            val subs = v.subtitleTracks.mapIndexed { sIdx, tr ->
                ExternalSubtitle(
                    id = "ext-sub-${ext.pkg}-$idx-$sIdx",
                    url = tr.url,
                    language = tr.lang,
                    label = tr.lang.ifBlank { "Legenda ${sIdx + 1}" }
                )
            }
            StreamSource(
                id = "ext-${ext.pkg}-$idx-${streamUrl.hashCode()}",
                sourceName = ext.name,
                title = v.videoTitle.ifBlank { "${ext.name} · Stream ${idx + 1}" },
                description = "${ext.name} · ${ext.lang.uppercase(Locale.ROOT)}",
                url = streamUrl,
                headers = mergedHeaders,
                subtitles = subs,
                playbackClient = source?.client
            )
        }.distinctBy { it.url }
    }

    @Suppress("DEPRECATION")
    private suspend fun findAnime(src: AnimeCatalogueSource, names: AnimeNames, season: Int): SAnime? {
        for (query in names.queries) {
            val hits = try { searchAnime(src, 1, query).animes }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { continue }
            hits.filter { names.rank(it.title, season) >= 0 }
                .maxByOrNull { names.rank(it.title, season) }?.let { return it }
        }
        return null
    }

    internal suspend fun fallbackEpisodes(names: AnimeNames, hideNsfw: Boolean): List<EpisodeItem> {
        for (ext in getEnabledAnimeExtensions(hideNsfw)) {
            val episodes = withTimeoutOrNull(5500) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val src = resolveAnimeSource(ext) as? AnimeCatalogueSource ?: return@runCatching emptyList()
                        val match = findAnime(src, names, names.season ?: 1) ?: return@runCatching emptyList()
                        val id = sAnimeToCatalogItem(ext, match).id
                        fetchAnimeDetailsAndEpisodes(id).second
                    }.getOrDefault(emptyList())
                }
            }.orEmpty()
            if (episodes.isNotEmpty() && (names.season == null || episodes.any { it.season == names.season })) return episodes
        }
        return emptyList()
    }

    @Suppress("DEPRECATION")
    suspend fun fetchAnimeStreamsByTitle(
        title: String,
        episodeNumber: Int?,
        seasonNumber: Int? = null,
        hideNsfw: Boolean = false,
        onFound: ((List<StreamSource>) -> Unit)? = null,
        aliases: List<String> = emptyList(),
        isMovie: Boolean = false
    ): List<StreamSource> = coroutineScope {
        val enabled = getEnabledAnimeExtensions(hideNsfw)
        if (enabled.isEmpty() || title.isBlank()) return@coroutineScope emptyList()
        val names = AnimeNames(title, aliases, isMovie = isMovie)
        val targetEp = episodeNumber ?: 1
        val targetSeason = seasonNumber ?: names.season ?: 1

        enabled.map { ext ->
            async(Dispatchers.IO) {
                animeProbeSemaphore.withPermit {
                    withTimeoutOrNull(22_000) {
                        runCatching {
                            val src = resolveAnimeSource(ext) as? AnimeCatalogueSource
                                ?: return@runCatching emptyList()
                            val match = findAnime(src, names, targetSeason) ?: return@runCatching emptyList()
                            val details = runCatching { src.getAnimeDetails(match) }.getOrDefault(match)
                            if (details.url.isBlank()) details.url = match.url
                            val eps = src.getEpisodeList(details)
                            if (eps.isEmpty()) return@runCatching emptyList()
                            val baseSeason = animeSeason(details.title) ?: animeSeason(match.title) ?: match.season_number.toInt().takeIf { it > 0 } ?: 1
                            val epMatch = if (isMovie && eps.size == 1) {
                                eps.first()
                            } else {
                                val index = eps.indices.firstOrNull { i ->
                                    val episode = eps[i]
                                    animeNumber(episode.name, episode.episode_number, eps.size - i, baseSeason) ==
                                        AnimeNumber(targetSeason, targetEp)
                                } ?: return@runCatching emptyList()
                                eps[index]
                            }
                            extractStreamsFromSource(ext, src, epMatch.url, epMatch)
                        }.getOrDefault(emptyList())
                    }
                }.orEmpty().also { found ->
                    if (found.isNotEmpty() && onFound != null) withContext(Dispatchers.Main) { onFound(found) }
                }
            }
        }.awaitAll().flatten().distinctBy { it.url }
    }

    // -------------------------------------------------------------------------
    // MANGA — Browse, Chapters & Pages (Mihon 0.20+ tachiyomix 1.6/1.7 + Legacy)
    // -------------------------------------------------------------------------
    private fun sMangaToCatalogItem(ext: RepoExtensionItem, manga: SManga): CatalogItem {
        val id = makeMangaMediaId(ext.key, manga.url)
        cachedMangas[id] = manga
        registerCoverRoute(manga.thumbnail_url, ext.key)
        registerCoverRoute(manga.banner, ext.key)
        return CatalogItem(
            id = id,
            type = MediaType.MANGA,
            subtype = null,
            source = "extrepo:${ext.key}",
            title = runCatching { manga.title }.getOrDefault("").ifBlank { "Sem título" },
            subtitle = listOfNotNull(ext.name, manga.author).joinToString(" · "),
            description = manga.description,
            coverUrl = manga.thumbnail_url,
            backdropUrl = manga.banner ?: manga.thumbnail_url,
            language = ext.lang, credits = listOfNotNull(manga.author, manga.artist),
            genres = manga.genres
        )
    }

    suspend fun browseManga(
        item: RepoExtensionItem,
        page: Int = 1,
        query: String? = null
    ): List<CatalogItem> = withContext(Dispatchers.IO) {
        val src = withTimeoutOrNull(25_000) {
            resolveMangaSource(item)
        } ?: error("Manga source unavailable")
        mangaProbeSemaphore.withPermit {
            withTimeoutOrNull(14_000) {
                try {
                    val res = if (!query.isNullOrBlank()) {
                        val defaultFilters = runCatching { src.getFilterList() }.getOrElse { FilterList() }
                        src.getSearchManga(page, query.trim(), defaultFilters)
                    } else {
                        src.getPopularManga(page)
                    }
                    res.mangas.map { sMangaToCatalogItem(item, it) }
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (err: Error) {
                    android.util.Log.e("TsumugiExtRepo", "Error browsing manga · " + err.javaClass.simpleName)
                    throw RuntimeException(err.message ?: err.javaClass.simpleName, err)
                }
            } ?: error("Timeout")
        }
    }

    suspend fun fetchMangaChaptersByTitle(
        ext: RepoExtensionItem,
        title: String
    ): List<MangaChapter> = withContext(Dispatchers.IO) {
        val src = withTimeoutOrNull(25_000) {
            resolveMangaSource(ext)
        } ?: error("Manga source unavailable")
        mangaProbeSemaphore.withPermit {
            withTimeoutOrNull(14_000) {
                try {
                    val normTarget = normalizeTitle(title)
                    val defaultFilters = runCatching { src.getFilterList() }.getOrElse { FilterList() }
                    val res = src.getSearchManga(1, title.trim(), defaultFilters)
                    val match = res.mangas.firstOrNull { normalizeTitle(it.title) == normTarget }
                        ?: res.mangas.firstOrNull {
                            val n = normalizeTitle(it.title)
                            n.length >= 3 && normTarget.length >= 3 &&
                                (n.contains(normTarget) || normTarget.contains(n)) &&
                                minOf(n.length, normTarget.length).toDouble() / maxOf(n.length, normTarget.length) >= 0.65
                        }
                        ?: return@withTimeoutOrNull emptyList()
                    val update = src.getMangaUpdate(match, emptyList(), fetchDetails = false, fetchChapters = true)
                    val chapters = update.chapters()
                    chapters.map { ch ->
                        val chId = "ext-ch|${ext.key}|${encodeUrl(ch.url)}"
                        cachedChapters[chId] = ch
                        MangaChapter(
                            id = chId,
                            title = runCatching { ch.name }.getOrDefault("").ifBlank { "Cap. ${ch.chapter_number}" },
                            chapterNumber = ch.number?.takeUnless { it.isBlank() || it == "nan" } ?: ch.chapter_number.takeIf { it >= 0f }?.let {
                                if (it % 1f == 0f) it.toInt().toString() else it.toString()
                            },
                            language = ch.language ?: ext.lang,
                            scanlator = ch.scanlator,
                            sourceKind = "extrepo-manga:${ext.key}",
                            sourceName = ext.name,
                            chapterUrl = ch.url
                        )
                    }
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    android.util.Log.e("TsumugiExtRepo", "Error fetching chapters · " + t.javaClass.simpleName)
                    throw java.io.IOException("Chapter lookup failed", t)
                }
            } ?: throw java.net.SocketTimeoutException()
        }
    }

    suspend fun fetchMangaDetailsAndChapters(mediaId: String): Pair<CatalogItem?, List<MangaChapter>> =
        withContext(Dispatchers.IO) {
            try {
                val (extKey, mangaUrl) = requireNotNull(parseMediaId(mediaId))
                val ext = requireNotNull(findByKey(extKey))
                val src = requireNotNull(resolveMangaSource(ext))
                val stub = cachedMangas[mediaId] ?: SManga.create().apply { url = mangaUrl; title = "" }
                val update = src.getMangaUpdate(stub, emptyList(), fetchDetails = true, fetchChapters = true)
                val details = runCatching { update.manga() }.getOrDefault(stub).apply {
                    if (runCatching { url }.getOrDefault("").isBlank()) url = mangaUrl
                }
                val chapters = update.chapters()
                val mapped = chapters.map { ch ->
                    val chId = "ext-ch|${ext.key}|${encodeUrl(ch.url)}"
                    cachedChapters[chId] = ch
                    MangaChapter(
                        id = chId,
                        title = runCatching { ch.name }.getOrDefault("").ifBlank { "Cap. ${ch.chapter_number}" },
                        chapterNumber = ch.number?.takeUnless { it.isBlank() || it == "nan" } ?: ch.chapter_number.takeIf { it >= 0f }?.let {
                            if (it % 1f == 0f) it.toInt().toString() else it.toString()
                        },
                        language = ch.language ?: ext.lang,
                        scanlator = ch.scanlator,
                        sourceKind = "extrepo-manga:${ext.key}",
                        sourceName = ext.name,
                        chapterUrl = ch.url
                    )
                }
                sMangaToCatalogItem(ext, details) to mapped
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                android.util.Log.e("TsumugiExtRepo", "Error fetching manga details · " + t.javaClass.simpleName)
                throw java.io.IOException("Chapter lookup failed", t)
            }
        }

    class PageLoadFailure(cause: Throwable? = null) : java.io.IOException("Page load failed", cause)

    suspend fun fetchMangaPages(chapterId: String): List<MangaPage> = withContext(Dispatchers.IO) {
        try {
            val parts = chapterId.split("|", limit = 3)
            if (parts.size < 3 || (parts[0] != "ext-ch" && parts[0] != "yz-ch")) throw PageLoadFailure()
            val extKey = parts[1]
            val chUrl = decodeUrl(parts[2])
            val ext = findByKey(extKey) ?: throw PageLoadFailure()
            val src = resolveMangaSource(ext) ?: throw PageLoadFailure()
            val ch = cachedChapters[chapterId] ?: SChapter.create().apply {
                url = chUrl
                name = ""
            }
            val pages = src.getPageList(ch)
            if (pages.isEmpty()) return@withContext emptyList()
            val httpSrc = src as? HttpSource
            val defaultHeaders = httpSrc?.headers?.toMultimap()
                ?.mapValues { it.value.lastOrNull().orEmpty() }
                .orEmpty()

            if (cachedPages.size > 1500) cachedPages.clear()
            pages.mapIndexed { idx, page ->
                val imgUrl = page.imageUrl?.takeIf { it.isNotBlank() } ?:
                    try {
                        httpSrc?.getImageUrl(page)?.takeIf { it.isNotBlank() }
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        null
                    } ?: throw PageLoadFailure()
                val resolvedPage = if (page.imageUrl.isNullOrBlank()) {
                    Page(idx, page.url, imgUrl)
                } else {
                    page
                }
                val pageKey = "${ext.key}|${chUrl.hashCode()}|$idx|${imgUrl.hashCode()}"
                cachedPages[pageKey] = ext.key to resolvedPage
                val pageHeaders = LinkedHashMap<String, String>(defaultHeaders).apply {
                    put(HEADER_EXT_KEY, ext.key)
                    put(HEADER_PAGE_KEY, pageKey)
                }
                val address = pageAddress(imgUrl, httpSrc?.baseUrl) {
                    try {
                        httpSrc?.buildImageRequest(resolvedPage)?.url?.toString()
                    } catch (_: IllegalArgumentException) {
                        // Legacy HttpSource implementations expect an absolute URL.
                        null
                    }
                }
                MangaPage(index = idx, url = address, headers = pageHeaders)
            }.ifEmpty { throw PageLoadFailure() }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (failure: PageLoadFailure) {
            throw failure
        } catch (error: LinkageError) {
            android.util.Log.e("TsumugiExtRepo", "Incompatible manga extension", error)
            throw PageLoadFailure(error)
        } catch (error: Exception) {
            android.util.Log.e("TsumugiExtRepo", "Failed to load pages: " + error.javaClass.simpleName)
            throw PageLoadFailure(error)
        }
    }

    private fun normalizeTitle(raw: String): String = raw
        .lowercase(Locale.ROOT)
        .replace(Regex("\\([^)]*\\)"), " ")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
}
