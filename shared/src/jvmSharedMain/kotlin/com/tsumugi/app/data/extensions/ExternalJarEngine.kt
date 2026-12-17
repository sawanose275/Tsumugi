package com.tsumugi.app.data.extensions

import androidx.core.content.edit
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.tsumugi.app.data.local.ExtensionEntity
import com.tsumugi.app.data.model.CatalogItem
import com.tsumugi.app.data.model.ExtensionKind
import com.tsumugi.app.data.model.MangaChapter
import com.tsumugi.app.data.model.MangaPage
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.platform.platformEvaluateWebViewJs
import com.tsumugi.app.platform.platformLoadParserJar
import com.tsumugi.app.platform.platformValidateParserJarFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.koitharu.kotatsu.parsers.MangaLoaderContext
import org.koitharu.kotatsu.parsers.MangaParser
import org.koitharu.kotatsu.parsers.ParsersApi
import org.koitharu.kotatsu.parsers.ParsersBundle
import org.koitharu.kotatsu.parsers.bitmap.Bitmap as ContractBitmap
import org.koitharu.kotatsu.parsers.bitmap.Rect as ContractRect
import org.koitharu.kotatsu.parsers.config.ConfigKey
import org.koitharu.kotatsu.parsers.config.MangaSourceConfig
import org.koitharu.kotatsu.parsers.model.ContentType
import org.koitharu.kotatsu.parsers.model.Manga as ContractManga
import org.koitharu.kotatsu.parsers.model.MangaChapter as ContractChapter
import org.koitharu.kotatsu.parsers.model.MangaListFilter
import org.koitharu.kotatsu.parsers.model.MangaSource
import org.koitharu.kotatsu.parsers.model.MangaState
import org.koitharu.kotatsu.parsers.model.MangaTag
import org.koitharu.kotatsu.parsers.model.ParserMangaSource
import org.koitharu.kotatsu.parsers.model.SortOrder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile
import kotlin.coroutines.resume

data class ExternalMangaSource(
    val packId: String,
    val packName: String,
    val name: String,
    val title: String,
    val locale: String,
    val contentType: ContentType,
    val isBroken: Boolean,
    val key: String = "$packId:$name"
)

internal data class ExternalSourceBrowseOptions(
    val sortOrders: List<SortOrder>,
    val options: org.koitharu.kotatsu.parsers.model.MangaListFilterOptions?,
    val caps: org.koitharu.kotatsu.parsers.model.MangaListFilterCapabilities?
) {
    val tags = options?.availableTags.orEmpty().sortedBy { it.title.lowercase(Locale.ROOT) }
    val languages = options?.availableLocales.orEmpty().toList()
    val originals = languages.ifEmpty { Locale.getISOLanguages().map { Locale.forLanguageTag(it) } }

    fun filter(values: Picks, query: String?): MangaListFilter {
        val selected = values["genre"]?.toIntOrNull()
        return MangaListFilter(
            query = query?.trim()?.ifBlank { null },
            tags = tags.filterIndexed { i, tag -> i == selected || values["tag/${tag.key}"] in listOf("true", "1") }.toSet(),
            tagsExclude = tags.filter { values["tag/${it.key}"] == "2" || values["exclude/${it.key}"] == "true" }.toSet(),
            states = options?.availableStates.orEmpty().filter { values["state/$it"] == "true" }.toSet(),
            types = options?.availableContentTypes.orEmpty().filter { values["type/$it"] == "true" }.toSet(),
            contentRating = options?.availableContentRating.orEmpty().filter { values["rating/$it"] == "true" }.toSet(),
            demographics = options?.availableDemographics.orEmpty().filter { values["demo/$it"] == "true" }.toSet(),
            locale = values["language"]?.toIntOrNull()?.let { languages.getOrNull(it) },
            originalLocale = values["original"]?.toIntOrNull()?.let { originals.getOrNull(it) },
            author = values["author"]?.trim()?.ifBlank { null },
            year = values["year"]?.toIntOrNull() ?: 0,
            yearFrom = values["from"]?.toIntOrNull() ?: 0,
            yearTo = values["to"]?.toIntOrNull() ?: 0
        )
    }
}

private interface LoadedPackAdapter {
    val packId: String
    val packName: String
    val sources: List<ExternalMangaSource>
    val bundleOrNull: ParsersBundle?
    fun createParser(sourceName: String, context: MangaLoaderContext): MangaParser?
}

private class BundlePackAdapter(
    override val packId: String,
    override val packName: String,
    private val bundle: ParsersBundle
) : LoadedPackAdapter {
    override val bundleOrNull: ParsersBundle = bundle
    private val sourceMap = bundle.sources.associateBy { it.name }

    override val sources: List<ExternalMangaSource> = bundle.sources.map { s ->
        ExternalMangaSource(
            packId = packId,
            packName = packName,
            name = s.name,
            title = s.title,
            locale = s.locale,
            contentType = s.contentType,
            isBroken = s.isBroken
        )
    }

    override fun createParser(sourceName: String, context: MangaLoaderContext): MangaParser? {
        val src = sourceMap[sourceName] ?: return null
        return bundle.newParser(src, context)
    }
}

private class LegacyEnumPackAdapter(
    override val packId: String,
    override val packName: String,
    private val enumByName: Map<String, Any>,
    override val sources: List<ExternalMangaSource>,
    private val factoryMethod: java.lang.reflect.Method,
    private val contextFirst: Boolean
) : LoadedPackAdapter {
    override val bundleOrNull: ParsersBundle? = null

    override fun createParser(sourceName: String, context: MangaLoaderContext): MangaParser? {
        val enumConst = enumByName[sourceName] ?: return null
        val obj = if (contextFirst) {
            factoryMethod.invoke(null, context, enumConst)
        } else {
            factoryMethod.invoke(null, enumConst, context)
        }
        return obj as? MangaParser
    }
}

private class SyncedCookieJar : CookieJar {
    private val memory = ConcurrentHashMap<String, MutableList<Cookie>>()
    private val webCookies: CookieManager? by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        runCatching { CookieManager.getInstance() }.getOrNull()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val list = memory.getOrPut(url.host) { mutableListOf() }
        synchronized(list) {
            for (c in cookies) {
                list.removeAll { it.name == c.name && it.path == c.path }
                if (c.expiresAt > System.currentTimeMillis()) list.add(c)
                runCatching { webCookies?.setCookie(url.toString(), c.toString()) }
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val combined = LinkedHashMap<String, Cookie>()

        // 1. Cookies from WebView (e.g. Cloudflare / JS verification)
        runCatching {
            val raw = webCookies?.getCookie(url.toString()).orEmpty()
            if (raw.isNotBlank()) {
                raw.split(";").forEach { pair ->
                    val trimmed = pair.trim()
                    if (trimmed.isNotEmpty()) {
                        Cookie.parse(url, trimmed)?.let { c -> combined[c.name] = c }
                    }
                }
            }
        }

        // 2. Cookies from OkHttp responses
        val list = memory[url.host]
        if (list != null) {
            synchronized(list) {
                list.removeAll { it.expiresAt <= now }
                list.filter { it.matches(url) }.forEach { c -> combined[c.name] = c }
            }
        }
        return combined.values.toList()
    }
}

private class AndroidContractBitmap(
    val bitmap: android.graphics.Bitmap
) : ContractBitmap {
    override val width: Int get() = bitmap.width
    override val height: Int get() = bitmap.height

    override fun drawBitmap(sourceBitmap: ContractBitmap, src: ContractRect, dst: ContractRect) {
        val srcAndroid = (sourceBitmap as? AndroidContractBitmap)?.bitmap ?: return
        val canvas = Canvas(bitmap)
        canvas.drawBitmap(
            srcAndroid,
            android.graphics.Rect(src.left, src.top, src.right, src.bottom),
            android.graphics.Rect(dst.left, dst.top, dst.right, dst.bottom),
            null
        )
    }
}

private object EmptyParsersBundle : ParsersBundle {
    override val apiVersion: Int = ParsersApi.VERSION
    override val version: Long = 0L
    override val revision: String = "empty"
    override val sources: List<ParserMangaSource> = emptyList()
    override fun findSource(name: String): ParserMangaSource? = null
    override fun newParser(source: ParserMangaSource, context: MangaLoaderContext): MangaParser {
        throw IllegalArgumentException("Nenhum pacote de parsers carregado para ${source.name}")
    }
    override suspend fun resolveLink(context: MangaLoaderContext, link: HttpUrl): ContractManga? = null
}

class TsumugiDynamicLoaderContext(
    private val appContext: Context,
    baseHttp: OkHttpClient,
    private val bundleProvider: () -> ParsersBundle
) : MangaLoaderContext() {

    override val cookieJar: CookieJar = SyncedCookieJar()

    override val httpClient: OkHttpClient = baseHttp.newBuilder()
        .cookieJar(cookieJar)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    override val parsers: ParsersBundle
        get() = bundleProvider()

    override fun getDefaultUserAgent(): String =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    override fun getPreferredLocales(): List<Locale> = listOf(Locale("pt", "BR"), Locale.ENGLISH)

    override fun getConfig(source: MangaSource): MangaSourceConfig = object : MangaSourceConfig {
        override fun <T> get(key: ConfigKey<T>): T = key.defaultValue
    }

    override fun createBitmap(width: Int, height: Int): ContractBitmap {
        val bmp = android.graphics.Bitmap.createBitmap(
            width.coerceAtLeast(1),
            height.coerceAtLeast(1),
            android.graphics.Bitmap.Config.ARGB_8888
        )
        return AndroidContractBitmap(bmp)
    }

    override fun redrawImageResponse(
        response: Response,
        redraw: (image: ContractBitmap) -> ContractBitmap
    ): Response {
        val body = response.body
        val bytes = body.bytes()
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return response.newBuilder()
            .body(bytes.toResponseBody(body.contentType()))
            .build()
        val outBmp = redraw(AndroidContractBitmap(decoded))
        val androidOut = (outBmp as? AndroidContractBitmap)?.bitmap ?: decoded
        val stream = ByteArrayOutputStream()
        androidOut.compress(android.graphics.Bitmap.CompressFormat.PNG, 95, stream)
        return response.newBuilder()
            .body(stream.toByteArray().toResponseBody("image/png".toMediaType()))
            .build()
    }

    @Deprecated("Provide a base url")
    override suspend fun evaluateJs(script: String): String? = evaluateJs("", script, 10_000L)

    override suspend fun evaluateJs(baseUrl: String, script: String, timeout: Long): String? =
        platformEvaluateWebViewJs(appContext, baseUrl, script, timeout.coerceIn(3_000L, 20_000L))

    @SuppressLint("SetJavaScriptEnabled")
    override suspend fun captureWebViewUrls(
        pageUrl: String,
        urlPattern: Regex,
        timeout: Long
    ): List<String> {
        val captured = CopyOnWriteArrayList<String>()
        withTimeoutOrNull(timeout.coerceIn(4_000L, 25_000L)) {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine<Unit> { cont ->
                    val webView = WebView(appContext)
                    webView.settings.javaScriptEnabled = true
                    webView.settings.domStorageEnabled = true
                    webView.settings.allowFileAccess = false
                    webView.settings.allowContentAccess = false
                    webView.settings.userAgentString = getDefaultUserAgent()
                    val cleanup = {
                        runCatching {
                            webView.stopLoading()
                            webView.destroy()
                        }
                    }
                    cont.invokeOnCancellation {
                        android.os.Handler(android.os.Looper.getMainLooper()).post { cleanup() }
                    }
                    webView.webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString().orEmpty()
                            if (reqUrl.isNotEmpty() && urlPattern.containsMatchIn(reqUrl)) {
                                captured.add(reqUrl)
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (captured.isNotEmpty() && cont.isActive) {
                                cleanup()
                                cont.resume(Unit)
                            }
                        }
                    }
                    webView.loadUrl(pageUrl)
                }
            }
        }
        return captured.distinct()
    }
}

/**
 * Dynamically loads user-added external parser `.jar` packs (Kotatsu-Redo / kotatsu-multi-parsers format)
 * into Tsumugi's private sandbox with ZERO built-in scrapers or pre-installed sources.
 */
class ExternalJarEngine(
    private val appContext: Context,
    private val http: OkHttpClient
) {
    private val sourceDownloads = http.forSourceDownloads()
    private val jarsDir = File(appContext.filesDir, "parser_jars").apply { mkdirs() }
    private val prefs = appContext.getSharedPreferences("tsumugi_external_jar_sources", Context.MODE_PRIVATE)

    private val nsfwTypes = setOf(
        ContentType.HENTAI,
        ContentType.DOUJINSHI,
        ContentType.IMAGE_SET,
        ContentType.ARTIST_CG,
        ContentType.GAME_CG
    )

    private val loadedPacks = ConcurrentHashMap<String, LoadedPackAdapter>()
    private val parserPool = ConcurrentHashMap<String, MangaParser>()
    private val mangaCache = ConcurrentHashMap<String, Pair<ExternalMangaSource, ContractManga>>()
    private val chapterCache = ConcurrentHashMap<String, Pair<ExternalMangaSource, ContractChapter>>()
    private val verifiedChaptersCache = ConcurrentHashMap<String, Pair<CatalogItem, List<MangaChapter>>>()

    val loaderContext = TsumugiDynamicLoaderContext(appContext, http) {
        loadedPacks.values.firstNotNullOfOrNull { it.bundleOrNull } ?: EmptyParsersBundle
    }

    private val _availableSources = MutableStateFlow<List<ExternalMangaSource>>(emptyList())
    val availableSources: StateFlow<List<ExternalMangaSource>> = _availableSources.asStateFlow()

    private val _enabledKeys = MutableStateFlow(loadInitialEnabled())
    val enabledKeys: StateFlow<Set<String>> = _enabledKeys.asStateFlow()

    private val _loadedPackCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val loadedPackCounts: StateFlow<Map<String, Int>> = _loadedPackCounts.asStateFlow()

    private fun loadInitialEnabled(): Set<String> {
        return prefs.getStringSet(KEY_ENABLED, null)?.toSet() ?: emptySet()
    }

    fun isEnabled(source: ExternalMangaSource): Boolean = source.key in _enabledKeys.value

    fun setEnabled(source: ExternalMangaSource, enabled: Boolean) {
        val next = _enabledKeys.value.toMutableSet()
        if (enabled) next.add(source.key) else next.remove(source.key)
        prefs.edit { putStringSet(KEY_ENABLED, next) }
        _enabledKeys.value = next
    }

    fun setManyEnabled(keys: Collection<String>, enabled: Boolean) {
        if (keys.isEmpty()) return
        val next = _enabledKeys.value.toMutableSet()
        if (enabled) next.addAll(keys) else next.removeAll(keys.toSet())
        prefs.edit { putStringSet(KEY_ENABLED, next) }
        _enabledKeys.value = next
    }

    fun restoreEnabledKeys(keys: Set<String>) {
        prefs.edit { putStringSet(KEY_ENABLED, keys) }
        _enabledKeys.value = keys
    }

    fun getEnabledSources(): List<ExternalMangaSource> {
        val active = _enabledKeys.value
        return _availableSources.value.filter { it.key in active }
    }

    fun findSourceByKey(key: String): ExternalMangaSource? =
        _availableSources.value.firstOrNull { it.key == key }

    fun isExternalJarMediaId(mediaId: String): Boolean = mediaId.startsWith("extjar|")

    fun sourceFromMediaId(mediaId: String): ExternalMangaSource? {
        if (!mediaId.startsWith("extjar|")) return null
        val parts = mediaId.split("|")
        val packId = parts.getOrNull(1) ?: return null
        val srcName = parts.getOrNull(2) ?: return null
        return findSourceByKey("$packId:$srcName")
    }

    private fun jarFileFor(packId: String): File {
        val safe = packId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(jarsDir, "$safe.jar")
    }

    /**
     * Loads any previously downloaded `.jar` packs saved in Room on startup.
     */
    suspend fun loadSavedPacks(extensions: List<ExtensionEntity>) = withContext(Dispatchers.IO) {
        extensions
            .filter { it.kind == ExtensionKind.PARSER_JAR && it.enabled }
            .forEach { ext ->
                val f = jarFileFor(ext.id)
                if (f.isFile && f.length() > 0L) {
                    runCatching { loadJarIntoMemory(ext.id, ext.name, f) }
                }
            }
        publishState()
    }

    /**
     * Downloads an external `.jar` pack from a user-provided URL into private storage,
     * validates it as a DEX `.jar`, marks read-only (Android 14+), and loads it into memory.
     */
    suspend fun downloadAndLoadPack(ext: ExtensionEntity): Int = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(ext.url)
            .header("User-Agent", loaderContext.getDefaultUserAgent())
            .build()

        val tempFile = File(jarsDir, "${ext.id.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.tmp")
        sourceDownloads.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code} ao baixar pacote .jar")
            val body = res.body
            tempFile.outputStream().use { out ->
                body.byteStream().copyTo(out)
            }
        }

        platformValidateParserJarFile(tempFile)

        val target = jarFileFor(ext.id)
        if (target.exists()) {
            target.setWritable(true)
            target.delete()
        }
        if (!tempFile.renameTo(target)) {
            tempFile.copyTo(target, overwrite = true)
            tempFile.delete()
        }
        target.setReadOnly()

        val adapter = loadJarIntoMemory(ext.id, ext.name, target)
        publishState()
        adapter.sources.count { !it.isBroken && it.contentType !in nsfwTypes }
    }

    fun removePack(packId: String) {
        loadedPacks.remove(packId)
        parserPool.keys.removeAll { it.startsWith("$packId:") }
        val file = jarFileFor(packId)
        if (file.exists()) {
            file.setWritable(true)
            file.delete()
        }
        val nextEnabled = _enabledKeys.value.filterNot { it.startsWith("$packId:") }.toSet()
        prefs.edit { putStringSet(KEY_ENABLED, nextEnabled) }
        _enabledKeys.value = nextEnabled
        publishState()
    }

    private fun loadJarIntoMemory(packId: String, packName: String, jarFile: File): LoadedPackAdapter {
        val classLoader = platformLoadParserJar(appContext, jarFile)

        // 1. Kotatsu-Redo ParsersBundle contract (ParsersApi v1)
        val bundleAdapter = runCatching {
            val implClass = classLoader.loadClass("org.koitharu.kotatsu.parsers.core.ParsersBundleImpl")
            val instance = implClass.getField("INSTANCE").get(null) as ParsersBundle
            BundlePackAdapter(packId, packName, instance)
        }.getOrNull()

        if (bundleAdapter != null) {
            loadedPacks[packId] = bundleAdapter
            return bundleAdapter
        }

        // 2. Classic Kotatsu enum JAR (Gekkoushi / hany18h / glitch-228 / skepsun)
        val enumAdapter = runCatching {
            val enumClass = classLoader.loadClass("org.koitharu.kotatsu.parsers.model.MangaParserSource")
            val constants = enumClass.enumConstants ?: error("Enum MangaParserSource vazio")
            val nameMethod = enumClass.getMethod("name")
            val titleMethod = enumClass.getMethod("getTitle")
            val localeMethod = enumClass.getMethod("getLocale")
            val typeMethod = enumClass.getMethod("getContentType")
            val brokenMethod = enumClass.getMethod("isBroken")

            val enumMap = LinkedHashMap<String, Any>()
            val list = mutableListOf<ExternalMangaSource>()
            for (c in constants) {
                val n = nameMethod.invoke(c) as String
                val t = titleMethod.invoke(c) as String
                val loc = (localeMethod.invoke(c) as? String).orEmpty()
                val ct = (typeMethod.invoke(c) as? ContentType) ?: ContentType.MANGA
                val broken = (brokenMethod.invoke(c) as? Boolean) ?: false
                enumMap[n] = c
                list.add(ExternalMangaSource(packId, packName, n, t, loc, ct, broken))
            }

            // Locate generated factory method: MangaParserSource.newParser(MangaLoaderContext)
            val factoryCandidates = listOf(
                "org.koitharu.kotatsu.parsers.MangaParserFactoryKt",
                "org.koitharu.kotatsu.parsers.model.MangaParserSourceKt",
                "org.koitharu.kotatsu.parsers.ParsersFactoryKt"
            )
            var foundMethod: java.lang.reflect.Method? = null
            var ctxFirst = false
            for (clsName in factoryCandidates) {
                val cls = runCatching { classLoader.loadClass(clsName) }.getOrNull() ?: continue
                foundMethod = cls.declaredMethods.firstOrNull { m ->
                    m.name == "newParser" && m.parameterTypes.size == 2
                }
                if (foundMethod != null) {
                    foundMethod.isAccessible = true
                    ctxFirst = MangaLoaderContext::class.java.isAssignableFrom(foundMethod.parameterTypes[0])
                    break
                }
            }
            val method = foundMethod ?: error("Fábrica de parsers não encontrada neste .jar")
            LegacyEnumPackAdapter(packId, packName, enumMap, list, method, ctxFirst)
        }.getOrElse { err ->
            error("Formato de .jar incompatível: ${err.message}")
        }

        loadedPacks[packId] = enumAdapter
        return enumAdapter
    }

    private fun publishState() {
        val counts = mutableMapOf<String, Int>()
        val all = mutableListOf<ExternalMangaSource>()
        loadedPacks.values.forEach { adapter ->
            val usable = adapter.sources.filter { !it.isBroken && it.contentType !in nsfwTypes }
            counts[adapter.packId] = usable.size
            all.addAll(usable)
        }
        _loadedPackCounts.value = counts
        _availableSources.value = all.sortedWith(
            compareBy<ExternalMangaSource>(
                {
                    when {
                        it.locale.startsWith("pt", ignoreCase = true) -> 0
                        it.locale.isBlank() -> 1
                        it.locale.startsWith("en", ignoreCase = true) -> 2
                        else -> 3
                    }
                },
                { it.title.lowercase(Locale.ROOT) }
            )
        )
    }

    private fun getParser(source: ExternalMangaSource): MangaParser? {
        return parserPool.getOrPut(source.key) {
            val adapter = loadedPacks[source.packId] ?: return null
            adapter.createParser(source.name, loaderContext) ?: return null
        }
    }

    internal suspend fun getBrowseOptions(source: ExternalMangaSource): ExternalSourceBrowseOptions =
        withContext(Dispatchers.IO) {
            val parser = requireNotNull(getParser(source))
            ExternalSourceBrowseOptions(
                parser.availableSortOrders.toList(),
                runCatching { parser.getFilterOptions() }.getOrNull(),
                runCatching { parser.filterCapabilities }.getOrNull()
            )
        }

    internal suspend fun browseSource(
        source: ExternalMangaSource, options: ExternalSourceBrowseOptions?,
        values: Picks, query: String, offset: Int
    ): List<CatalogItem> = withContext(Dispatchers.IO) {
        val parser = requireNotNull(getParser(source))
        val orders = parser.availableSortOrders
        val resolvedOrder = values["order"]?.toIntOrNull()?.let { options?.sortOrders?.getOrNull(it) }
            ?: when {
                query.isNotBlank() && SortOrder.RELEVANCE in orders -> SortOrder.RELEVANCE
                SortOrder.POPULARITY in orders -> SortOrder.POPULARITY
                else -> orders.firstOrNull() ?: SortOrder.UPDATED
            }
        val filter = options?.filter(values, query) ?: MangaListFilter(query = query.ifBlank { null })
        val list = parser.getList(offset = offset, order = resolvedOrder, filter = filter)
        list.map { m ->
            val itemId = "extjar|${source.packId}|${source.name}|${m.id}"
            mangaCache[itemId] = source to m
            toCatalogItem(itemId, source, m)
        }
    }

    suspend fun searchSource(source: ExternalMangaSource, query: String): List<CatalogItem> =
        withContext(Dispatchers.IO) {
            val parser = getParser(source) ?: error("Pacote não carregado")
            val order = when {
                SortOrder.RELEVANCE in parser.availableSortOrders -> SortOrder.RELEVANCE
                SortOrder.POPULARITY in parser.availableSortOrders -> SortOrder.POPULARITY
                else -> parser.availableSortOrders.firstOrNull() ?: SortOrder.UPDATED
            }
            val list = parser.getList(
                offset = 0,
                order = order,
                filter = MangaListFilter(query = query.trim())
            )
            list.take(20).map { m ->
                val itemId = "extjar|${source.packId}|${source.name}|${m.id}"
                mangaCache[itemId] = source to m
                toCatalogItem(itemId, source, m)
            }
        }

    /**
     * Searches a `.jar` manga source and verifies in parallel that each returned manga has at least
     * 1 real chapter in this source, streaming verified items immediately via [onItemVerified] and
     * caching the resolved chapters so opening DetailsScreen is instant.
     */
    suspend fun searchSourceWithChapters(
        source: ExternalMangaSource,
        query: String,
        onItemVerified: suspend (CatalogItem) -> Unit = {}
    ): List<CatalogItem> = withContext(Dispatchers.IO) {
        val parser = getParser(source) ?: error("Pacote não carregado")
        val order = when {
            SortOrder.RELEVANCE in parser.availableSortOrders -> SortOrder.RELEVANCE
            SortOrder.POPULARITY in parser.availableSortOrders -> SortOrder.POPULARITY
            else -> parser.availableSortOrders.firstOrNull() ?: SortOrder.UPDATED
        }
        val candidates = parser.getList(
            offset = 0,
            order = order,
            filter = MangaListFilter(query = query.trim())
        ).take(14)

        if (candidates.isEmpty()) return@withContext emptyList()

        val sem = Semaphore(4)
        val verified = coroutineScope {
            candidates.map { m ->
                async {
                    sem.withPermit {
                        val itemId = "extjar|${source.packId}|${source.name}|${m.id}"
                        val cachedVerified = verifiedChaptersCache[itemId]
                        if (cachedVerified != null) {
                            if (cachedVerified.second.isNotEmpty()) {
                                onItemVerified(cachedVerified.first)
                                return@withPermit cachedVerified.first
                            }
                            return@withPermit null
                        }
                        runCatching {
                            withTimeoutOrNull(5_500) {
                                val detailed = parser.getDetails(m)
                                val chapters = mapChapters(source, detailed.chapters.orEmpty())
                                if (chapters.isEmpty()) return@withTimeoutOrNull null
                                mangaCache[itemId] = source to detailed
                                val item = toCatalogItem(itemId, source, detailed)
                                verifiedChaptersCache[itemId] = item to chapters
                                onItemVerified(item)
                                item
                            }
                        }.getOrNull()
                    }
                }
            }.awaitAll().filterNotNull()
        }
        verified
    }

    suspend fun fetchDetailsAndChapters(mediaId: String): Pair<CatalogItem?, List<MangaChapter>> =
        withContext(Dispatchers.IO) {
            verifiedChaptersCache[mediaId]?.let { (cachedItem, cachedChs) ->
                if (cachedChs.isNotEmpty()) return@withContext cachedItem to cachedChs
            }
            val pair = mangaCache[mediaId] ?: return@withContext (null to emptyList())
            val (source, cached) = pair
            val parser = getParser(source) ?: return@withContext (null to emptyList())
            val detailed = parser.getDetails(cached)
            mangaCache[mediaId] = source to detailed
            val chapters = mapChapters(source, detailed.chapters.orEmpty())
            val item = toCatalogItem(mediaId, source, detailed)
            if (chapters.isNotEmpty()) {
                verifiedChaptersCache[mediaId] = item to chapters
            }
            item to chapters
        }

    suspend fun fetchChaptersByTitle(source: ExternalMangaSource, title: String): List<MangaChapter> =
        withContext(Dispatchers.IO) {
            val parser = getParser(source) ?: return@withContext emptyList()
            val order = when {
                SortOrder.RELEVANCE in parser.availableSortOrders -> SortOrder.RELEVANCE
                SortOrder.POPULARITY in parser.availableSortOrders -> SortOrder.POPULARITY
                else -> parser.availableSortOrders.firstOrNull() ?: SortOrder.UPDATED
            }
            val results = parser.getList(
                offset = 0,
                order = order,
                filter = MangaListFilter(query = title.trim())
            )
            if (results.isEmpty()) return@withContext emptyList()
            val normalized = title.trim().lowercase(Locale.ROOT)
            val best = results.firstOrNull { it.title.trim().lowercase(Locale.ROOT) == normalized }
                ?: results.firstOrNull {
                    val cand = it.title.trim().lowercase(Locale.ROOT)
                    cand.length >= 3 && normalized.length >= 3 &&
                        (cand.contains(normalized) || normalized.contains(cand)) &&
                        minOf(cand.length, normalized.length).toDouble() / maxOf(cand.length, normalized.length) >= 0.65
                }
                ?: return@withContext emptyList()
            val detailed = parser.getDetails(best)
            mapChapters(source, detailed.chapters.orEmpty())
        }

    suspend fun fetchPages(chapterId: String): List<MangaPage> = withContext(Dispatchers.IO) {
        val pair = chapterCache[chapterId] ?: return@withContext emptyList()
        val (source, ch) = pair
        val parser = getParser(source) ?: return@withContext emptyList()
        val rawPages = parser.getPages(ch)
        val headersMap = buildMap<String, String> {
            val reqHeaders = parser.getRequestHeaders()
            for (i in 0 until reqHeaders.size) {
                put(reqHeaders.name(i), reqHeaders.value(i))
            }
            if (!containsKey("User-Agent")) {
                put("User-Agent", loaderContext.getDefaultUserAgent())
            }
            if (!containsKey("Referer")) {
                put("Referer", "https://${parser.domain}/")
            }
        }
        rawPages.mapIndexedNotNull { idx, page ->
            val resolved = runCatching { parser.getPageUrl(page) }.getOrNull().orEmpty().ifBlank { page.url }
            val finalUrl = when {
                resolved.startsWith("http://") || resolved.startsWith("https://") -> resolved
                resolved.startsWith("//") -> "https:$resolved"
                resolved.startsWith("/") -> "https://${parser.domain}$resolved"
                else -> resolved
            }
            if (finalUrl.isBlank()) null
            else MangaPage(index = idx, url = finalUrl, headers = headersMap)
        }
    }

    private fun mapChapters(source: ExternalMangaSource, chapters: List<ContractChapter>): List<MangaChapter> {
        val langCode = source.locale.ifBlank { "multi" }
        return chapters.map { ch ->
            val chId = "extjar-ch|${source.packId}|${source.name}|${ch.id}"
            chapterCache[chId] = source to ch
            val numStr = ch.numberString()
            val cleanTitle = ch.title?.takeIf { it.isNotBlank() }
                ?: if (numStr != null) "Capítulo $numStr" else "Capítulo"
            MangaChapter(
                id = chId,
                title = cleanTitle,
                chapterNumber = numStr,
                language = ch.branch?.takeIf { it.length in 2..6 } ?: langCode,
                scanlator = ch.scanlator ?: ch.branch,
                sourceKind = "extjar:${source.key}",
                sourceName = source.title,
                chapterUrl = ch.url
            )
        }.reversed()
    }

    private fun toCatalogItem(itemId: String, source: ExternalMangaSource, m: ContractManga): CatalogItem {
        val cleanDesc = m.description?.replace(Regex("<[^>]+>"), "")?.trim()
        val langBadge = if (source.locale.isBlank()) "Multi" else source.locale.uppercase(Locale.ROOT)
        return CatalogItem(
            id = itemId,
            type = MediaType.MANGA,
            source = "extjar:${source.key}",
            title = m.title,
            subtitle = "${source.title} · $langBadge",
            description = cleanDesc,
            coverUrl = m.largeCoverUrl ?: m.coverUrl,
            backdropUrl = m.largeCoverUrl ?: m.coverUrl,
            rating = if (m.rating > 0f) String.format(Locale.US, "%.1f", m.rating * 10f) else null,
            language = source.locale,
            format = source.contentType.name,
            publication = m.state?.name,
            credits = m.authors.toList(),
            alternateTitles = m.altTitles.toList(),
            genres = m.tags.map { it.title }
        )
    }

    companion object {
        private const val KEY_ENABLED = "enabled_external_sources_v1"
    }
}
