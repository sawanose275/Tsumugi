package com.tsumugi.app.platform

import android.content.Context
import androidx.room.Room
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.asyncFunction
import com.dokar.quickjs.binding.function
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.local.TsumugiDatabase
import com.tsumugi.app.data.workers.LibraryUpdateRunner
import com.tsumugi.app.data.workers.LocalSnapshots
import com.tsumugi.compat.DesktopApkLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO

@Volatile
internal var activeDesktopContainer: TsumugiContainer? = null
private val desktopBgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private var periodicUpdateJob: Job? = null
private var periodicSnapshotJob: Job? = null

actual fun platformRegisterActiveContainer(container: TsumugiContainer) {
    activeDesktopContainer = container
}

actual fun platformIsDesktop(): Boolean = true

actual fun platformAppUserAgent(): String = "Tsumugi/1.0 (Desktop)"

actual fun platformCreateDatabase(context: Context): TsumugiDatabase {
    val dbFile = File(context.filesDir, "tsumugi.db")
    dbFile.parentFile?.mkdirs()
    return Room.databaseBuilder<TsumugiDatabase>(name = dbFile.absolutePath)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}

actual suspend fun <R> platformDatabaseTransaction(db: TsumugiDatabase, block: suspend () -> R): R =
    db.useWriterConnection { transactor ->
        transactor.immediateTransaction { block() }
    }

actual fun platformInspectAndLoadExtensionApk(
    context: Context,
    apkFile: File,
    fallbackPkg: String,
    displayName: String,
    isAnime: Boolean
): LoadedExtensionArchive {
    val manifest = DesktopApkLoader.inspectApk(apkFile)
    val rawClasses = (if (isAnime) manifest.animeExtensionClasses + manifest.extensionClasses
    else manifest.extensionClasses + manifest.animeExtensionClasses).distinct()
    if (rawClasses.isEmpty()) {
        error("Classe de extensão não encontrada no manifesto de $displayName.")
    }
    val pkgName = manifest.packageName.ifBlank { fallbackPkg }
    val classNames = rawClasses.map { entry ->
        if (entry.startsWith(".")) "$pkgName$entry" else entry
    }
    val dexCacheDir = File(context.cacheDir, "dex_jars").apply { mkdirs() }
    val loader = DesktopApkLoader.createClassLoader(
        archive = apkFile,
        cacheDir = dexCacheDir,
        parent = context.classLoader
    )
    return LoadedExtensionArchive(
        packageName = pkgName,
        classNames = classNames,
        classLoader = loader
    )
}

actual fun platformValidateParserJarFile(file: File) {
    val ok = DesktopApkLoader.hasJvmClasses(file) || DesktopApkLoader.hasDexBytecode(file)
    if (!ok) {
        file.delete()
        error("Este .jar não contém classes JVM (.class) nem bytecode Android (classes.dex).")
    }
}

actual fun platformLoadParserJar(context: Context, jarFile: File): ClassLoader {
    val dexCacheDir = File(context.cacheDir, "dex_jars").apply { mkdirs() }
    return DesktopApkLoader.createClassLoader(
        archive = jarFile,
        cacheDir = dexCacheDir,
        parent = context.classLoader
    )
}

actual suspend fun platformRunNuvioJsScript(
    context: Context,
    scriptCode: String,
    tmdbId: String,
    mediaType: String,
    season: Int?,
    episode: Int?,
    executeNativeHttp: (String) -> String
): String? = withTimeoutOrNull(14_000) {
    withContext(Dispatchers.Default) {
        val docs = ConcurrentHashMap<Int, Document>()
        val nodePools = ConcurrentHashMap<Int, List<Element>>()
        val idSeq = AtomicInteger(1)
        var capturedResult: String? = null

        QuickJs.create(Dispatchers.Default).use { qjs ->
            qjs.function("__finish") { args ->
                capturedResult = args.firstOrNull()?.toString()
            }
            qjs.asyncFunction("__nativeFetch") { args ->
                val reqJson = args.firstOrNull()?.toString() ?: "{}"
                withContext(Dispatchers.IO) { executeNativeHttp(reqJson) }
            }

            qjs.function("__cheerioLoad") { args ->
                val html = args.firstOrNull()?.toString().orEmpty()
                val docId = idSeq.getAndIncrement()
                val doc = Jsoup.parse(html)
                docs[docId] = doc
                docId
            }

            qjs.function("__cheerioSelect") { args ->
                val docId = (args.getOrNull(0) as? Number)?.toInt() ?: return@function 0
                val parentPoolId = (args.getOrNull(1) as? Number)?.toInt() ?: 0
                val selector = args.getOrNull(2)?.toString().orEmpty()
                val found: List<Element> = runCatching {
                    if (parentPoolId > 0) {
                        nodePools[parentPoolId].orEmpty().flatMap { it.select(selector) }
                    } else {
                        docs[docId]?.select(selector)?.toList().orEmpty()
                    }
                }.getOrDefault(emptyList())
                val newPoolId = idSeq.getAndIncrement()
                nodePools[newPoolId] = found
                newPoolId
            }

            qjs.function("__cheerioSlice") { args ->
                val poolId = (args.getOrNull(0) as? Number)?.toInt() ?: return@function 0
                val index = (args.getOrNull(1) as? Number)?.toInt() ?: 0
                val list = nodePools[poolId].orEmpty()
                val target = list.getOrNull(if (index < 0) list.size + index else index)
                val newPoolId = idSeq.getAndIncrement()
                nodePools[newPoolId] = if (target != null) listOf(target) else emptyList()
                newPoolId
            }

            qjs.function("__cheerioMeta") { args ->
                val poolId = (args.getOrNull(0) as? Number)?.toInt() ?: return@function "{}"
                val op = args.getOrNull(1)?.toString().orEmpty()
                val arg = args.getOrNull(2)?.toString().orEmpty()
                val list = nodePools[poolId].orEmpty()
                when (op) {
                    "len" -> list.size.toString()
                    "attr" -> list.firstOrNull()?.attr(arg)?.takeIf { list.first().hasAttr(arg) } ?: ""
                    "hasAttr" -> if (list.firstOrNull()?.hasAttr(arg) == true) "1" else "0"
                    "text" -> list.joinToString("") { it.text() }
                    "html" -> list.firstOrNull()?.html().orEmpty()
                    "docHtml" -> docs[poolId]?.outerHtml().orEmpty()
                    else -> ""
                }
            }

            val seasonJs = season?.toString() ?: "null"
            val episodeJs = episode?.toString() ?: "null"
            val encodedScript = JsonPrimitive(scriptCode).toString()

            val runner = """
                (async function() {
                  globalThis.fetch = async function(input, init) {
                    var url = typeof input === 'string' ? input : (input && input.url ? input.url : '');
                    var opts = init || {};
                    var raw = await __nativeFetch(JSON.stringify({
                      url: url,
                      method: (opts.method || 'GET').toUpperCase(),
                      headers: opts.headers || {},
                      body: typeof opts.body === 'string' ? opts.body : (opts.body ? JSON.stringify(opts.body) : null)
                    }));
                    var d = JSON.parse(raw);
                    if (d.error) throw new Error(d.error);
                    var hdrs = d.headers || {};
                    return {
                      ok: d.status >= 200 && d.status < 300,
                      status: d.status,
                      url: d.url || '',
                      headers: {
                        get: function(k) {
                          var kl = String(k).toLowerCase();
                          for (var key in hdrs) {
                            if (key.toLowerCase() === kl) return hdrs[key];
                          }
                          return null;
                        }
                      },
                      text: async function() { return d.body || ''; },
                      json: async function() { return JSON.parse(d.body || 'null'); }
                    };
                  };

                  function makeAxios() {
                    function req(cfg) {
                      var opts = { method: (cfg.method || 'GET').toUpperCase(), headers: cfg.headers || {} };
                      if (cfg.data !== undefined) opts.body = typeof cfg.data === 'string' ? cfg.data : JSON.stringify(cfg.data);
                      return fetch(cfg.url, opts).then(function(r) {
                        return r.text().then(function(txt) {
                          var data = txt;
                          try { data = JSON.parse(txt); } catch (_) {}
                          return { status: r.status, data: data, headers: {} };
                        });
                      });
                    }
                    req.get = function(url, cfg) { return req(Object.assign({}, cfg || {}, { url: url, method: 'GET' })); };
                    req.post = function(url, data, cfg) { return req(Object.assign({}, cfg || {}, { url: url, method: 'POST', data: data })); };
                    req.create = function() { return makeAxios(); };
                    return req;
                  }

                  function wrapPool(docId, poolId) {
                    var len = Number(__cheerioMeta(poolId, 'len', '')) || 0;
                    var obj = {
                      __poolId: poolId,
                      length: len,
                      find: function(sel) { return wrapPool(docId, __cheerioSelect(docId, poolId, String(sel))); },
                      first: function() { return wrapPool(docId, __cheerioSlice(poolId, 0)); },
                      last: function() { return wrapPool(docId, __cheerioSlice(poolId, -1)); },
                      eq: function(i) { return wrapPool(docId, __cheerioSlice(poolId, Number(i))); },
                      attr: function(name) {
                        return __cheerioMeta(poolId, 'hasAttr', String(name)) === '1'
                          ? __cheerioMeta(poolId, 'attr', String(name))
                          : undefined;
                      },
                      text: function() { return __cheerioMeta(poolId, 'text', ''); },
                      html: function() { return __cheerioMeta(poolId, 'html', ''); },
                      each: function(fn) {
                        for (var i = 0; i < len; i++) {
                          var item = wrapPool(docId, __cheerioSlice(poolId, i));
                          fn.call(item, i, item);
                        }
                        return obj;
                      },
                      map: function(fn) {
                        var res = [];
                        for (var i = 0; i < len; i++) {
                          var item = wrapPool(docId, __cheerioSlice(poolId, i));
                          res.push(fn.call(item, i, item));
                        }
                        return { get: function() { return res; } };
                      },
                      toArray: function() {
                        var res = [];
                        for (var i = 0; i < len; i++) res.push(wrapPool(docId, __cheerioSlice(poolId, i)));
                        return res;
                      }
                    };
                    return obj;
                  }

                  var cheerioShim = {
                    load: function(htmlStr) {
                      var docId = __cheerioLoad(String(htmlStr || ''));
                      var $ = function(sel) {
                        if (!sel) return wrapPool(docId, 0);
                        if (typeof sel === 'string') return wrapPool(docId, __cheerioSelect(docId, 0, sel));
                        if (sel.__poolId !== undefined) return sel;
                        return wrapPool(docId, 0);
                      };
                      $.html = function() { return __cheerioMeta(docId, 'docHtml', ''); };
                      return $;
                    }
                  };

                  globalThis.require = function(mod) {
                    var m = String(mod || '').toLowerCase();
                    if (m.indexOf('cheerio') !== -1) return cheerioShim;
                    if (m.indexOf('axios') !== -1) return makeAxios();
                    return {};
                  };

                  var module = { exports: {} };
                  var exports = module.exports;
                  try {
                    var source = $encodedScript;
                    var fn = new Function('module', 'exports', 'require', 'fetch', source + '\n; return (typeof getStreams === "function") ? getStreams : (module.exports && (module.exports.getStreams || module.exports.default || module.exports));');
                    var entry = fn(module, exports, globalThis.require, globalThis.fetch);
                    var getter = (typeof entry === 'function') ? entry : (entry && typeof entry.getStreams === 'function' ? entry.getStreams.bind(entry) : null);
                    if (!getter) { __finish('[]'); return; }
                    var streams = await getter(${JsonPrimitive(tmdbId)}, ${JsonPrimitive(mediaType)}, $seasonJs, $episodeJs);
                    var result = Array.isArray(streams) ? streams : (streams && (streams.streams || streams.sources || streams.results)) || [];
                    __finish(JSON.stringify(Array.isArray(result) ? result : []));
                  } catch (e) {
                    __finish('[]');
                  }
                })()
            """.trimIndent()

            qjs.evaluate<Any?>(runner)
            capturedResult
        }
    }
}

actual suspend fun platformEvaluateWebViewJs(
    context: Context,
    baseUrl: String,
    script: String,
    timeoutMs: Long
): String? = withTimeoutOrNull(timeoutMs) {
    withContext(Dispatchers.Default) {
        runCatching {
            QuickJs.create(Dispatchers.Default).use { qjs ->
                qjs.evaluate<String?>("(function(){ var r = ($script); return r == null ? null : String(r); })()")
            }
        }.getOrNull()
    }
}

actual fun platformIsWifiConnected(context: Context): Boolean = true

actual fun platformRegisterNetworkWatcher(context: Context, onChanged: () -> Unit) {
    // Desktop assumes persistent LAN/Wi-Fi connectivity.
}

actual fun platformSyncDownloadService(
    context: Context,
    activeCount: Int,
    title: String?,
    text: String?,
    progressPercent: Int,
    indeterminate: Boolean
) {
    // No foreground service required on Desktop.
}

actual fun platformScheduleLibraryUpdates(context: Context, intervalHours: Int, wifiOnly: Boolean) {
    periodicUpdateJob?.cancel()
    if (intervalHours <= 0) return
    val intervalMs = intervalHours.toLong().coerceAtLeast(6L) * 3_600_000L
    periodicUpdateJob = desktopBgScope.launch {
        while (isActive) {
            delay(intervalMs)
            val c = activeDesktopContainer ?: continue
            runCatching { LibraryUpdateRunner.run(context, c) }
        }
    }
}

actual fun platformRunLibraryUpdateNow(context: Context) {
    desktopBgScope.launch {
        val c = activeDesktopContainer ?: return@launch
        runCatching { LibraryUpdateRunner.run(context, c) }
    }
}

actual fun platformPostUpdatesNotification(context: Context, newCount: Int) {
    // Updates are surfaced directly in the Updates badge inside the desktop shell.
}

actual fun platformScheduleLocalSnapshots(context: Context, enabled: Boolean) {
    periodicSnapshotJob?.cancel()
    if (!enabled) return
    periodicSnapshotJob = desktopBgScope.launch {
        while (isActive) {
            delay(24L * 3_600_000L)
            val c = activeDesktopContainer ?: continue
            if (LocalSnapshots.enabled(context)) {
                runCatching { LocalSnapshots.create(context, c) }
            }
        }
    }
}

actual fun platformCaptureVideoFrame(surface: Any?, outFile: File, onDone: (Boolean) -> Unit) {
    val img = surface as? BufferedImage
    if (img == null) {
        onDone(false)
        return
    }
    desktopBgScope.launch {
        val ok = runCatching {
            outFile.parentFile?.mkdirs()
            val temp = File(outFile.parentFile, "frame.tmp")
            ImageIO.write(img, "jpg", temp) && temp.renameTo(outFile)
        }.getOrDefault(false)
        onDone(ok)
    }
}

actual fun platformOpenInputStream(context: Context, uriOrPath: String): InputStream? {
    return runCatching {
        val file = if (uriOrPath.startsWith("file://")) File(URI(uriOrPath)) else File(uriOrPath)
        file.takeIf { it.isFile }?.inputStream()
    }.getOrNull()
}

actual fun platformDisplayName(context: Context, uriOrPath: String): String? {
    val file = runCatching {
        if (uriOrPath.startsWith("file://")) File(URI(uriOrPath)) else File(uriOrPath)
    }.getOrNull()
    return file?.name ?: uriOrPath.substringAfterLast('/').substringAfterLast('\\').ifBlank { null }
}

actual suspend fun platformDecodeImageToPng(context: Context, model: Any, maxDimension: Int): ByteArray =
    withContext(Dispatchers.IO) {
        val rawBytes: ByteArray = when (model) {
            is File -> model.readBytes()
            is String -> when {
                model.startsWith("http://") || model.startsWith("https://") -> {
                    val client = activeDesktopContainer?.http ?: okhttp3.OkHttpClient()
                    client.newCall(Request.Builder().url(model).build()).execute().use { res ->
                        if (!res.isSuccessful) error("HTTP ${res.code}")
                        res.body.bytes()
                    }
                }
                model.startsWith("file://") -> File(URI(model)).readBytes()
                else -> File(model).readBytes()
            }
            is android.net.Uri -> {
                val s = model.toString()
                if (s.startsWith("file://")) File(URI(s)).readBytes() else File(s).readBytes()
            }
            else -> error("Fonte de imagem não suportada")
        }
        val img = ImageIO.read(rawBytes.inputStream()) ?: error("Imagem inválida")
        val scale = minOf(1.0, maxDimension.toDouble() / maxOf(img.width, img.height).coerceAtLeast(1))
        val target = if (scale < 0.999) {
            val w = (img.width * scale).toInt().coerceAtLeast(1)
            val h = (img.height * scale).toInt().coerceAtLeast(1)
            BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).also { scaled ->
                val g = scaled.createGraphics()
                g.drawImage(img, 0, 0, w, h, null)
                g.dispose()
            }
        } else img
        val out = ByteArrayOutputStream()
        check(ImageIO.write(target, "png", out))
        out.toByteArray()
    }

actual suspend fun platformSaveCoverToPublicGallery(context: Context, title: String, pngBytes: ByteArray) =
    withContext(Dispatchers.IO) {
        val base = title.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(64).ifBlank { "Capa" }
        val name = "$base-${System.currentTimeMillis()}.png"
        val pictures = File(System.getProperty("user.home"), "Pictures/Tsumugi/Capas").apply { mkdirs() }
        File(pictures, name).writeBytes(pngBytes)
    }

actual fun platformOpenExternalUrl(context: Context, url: String): Boolean = runCatching {
    if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
        Desktop.getDesktop().browse(URI(url))
        true
    } else {
        false
    }
}.getOrDefault(false)

actual fun platformOpenExternalVideo(
    context: Context,
    url: String,
    title: String,
    headers: Map<String, String>
): Boolean {
    val candidates = listOf("mpv", "vlc")
    for (bin in candidates) {
        val started = runCatching {
            val cmd = mutableListOf(bin)
            if (bin == "mpv") {
                if (title.isNotBlank()) cmd += "--force-media-title=$title"
                if (headers.isNotEmpty()) {
                    val headerArg = headers.entries.joinToString(",") { "${it.key}: ${it.value}" }
                    cmd += "--http-header-fields=$headerArg"
                }
            }
            cmd += url
            ProcessBuilder(cmd).start()
            true
        }.getOrDefault(false)
        if (started) return true
    }
    return platformOpenExternalUrl(context, url)
}

actual fun platformCopyToClipboard(context: Context, label: String, text: String) {
    runCatching {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    }
}

actual fun platformReadLegalAsset(context: Context, name: String): String? = runCatching {
    val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("legal/$name")
    if (stream != null) return@runCatching stream.bufferedReader().use { it.readText() }
    listOf(File(name), File("../$name")).firstOrNull { it.isFile }?.readText()
}.getOrNull()

actual fun platformClearAllAppData(context: Context, container: TsumugiContainer) {
    runCatching {
        container.database.close()
        context.filesDir.parentFile?.listFiles()?.forEach { it.deleteRecursively() }
    }
}
