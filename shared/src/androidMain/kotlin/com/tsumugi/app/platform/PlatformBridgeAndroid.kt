package com.tsumugi.app.platform

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.PixelCopy
import android.view.SurfaceView
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.room.Room
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.toBitmap
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.downloads.DownloadForegroundService
import com.tsumugi.app.data.extensions.ExtensionPackages
import com.tsumugi.app.data.local.TsumugiDatabase
import com.tsumugi.app.data.workers.LibraryUpdateManager
import com.tsumugi.app.data.workers.LibraryUpdateWorker
import com.tsumugi.app.data.workers.SnapshotWorker
import dalvik.system.PathClassLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile
import kotlin.coroutines.resume

@Volatile
internal var activeAndroidContainer: TsumugiContainer? = null

actual fun platformRegisterActiveContainer(container: TsumugiContainer) {
    activeAndroidContainer = container
}

actual fun platformIsDesktop(): Boolean = false

actual fun platformAppUserAgent(): String = "Tsumugi/1.0 (Android)"

actual fun platformCreateDatabase(context: Context): TsumugiDatabase {
    return Room.databaseBuilder<TsumugiDatabase>(
        context = context.applicationContext,
        name = context.applicationContext.getDatabasePath("tsumugi.db").absolutePath
    ).build()
}

actual suspend fun <R> platformDatabaseTransaction(db: TsumugiDatabase, block: suspend () -> R): R =
    db.useWriterConnection { transactor ->
        transactor.immediateTransaction { block() }
    }

@Suppress("DEPRECATION")
actual fun platformInspectAndLoadExtensionApk(
    context: Context,
    apkFile: File,
    fallbackPkg: String,
    displayName: String,
    isAnime: Boolean
): LoadedExtensionArchive {
    val pm = context.packageManager
    val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageArchiveInfo(
            apkFile.absolutePath,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_META_DATA.toLong())
        )
    } else {
        pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_META_DATA)
    } ?: error("Não foi possível ler o manifesto de $displayName.")

    val meta = pkgInfo.applicationInfo?.metaData
    val rawClasses = meta?.getString("tachiyomi.animeextension.class")
        ?: meta?.getString("tachiyomi.extension.class")
        ?: error("Classe de extensão não encontrada no manifesto de $displayName.")

    val pkgName = pkgInfo.packageName ?: fallbackPkg
    val classNames = rawClasses.split(";").map { it.trim() }.filter { it.isNotBlank() }.map { entry ->
        if (entry.startsWith(".")) "$pkgName$entry" else entry
    }
    val loader: ClassLoader = if (isAnime) {
        ExtensionPackages.load(context, apkFile, requireNotNull(pkgInfo.applicationInfo))
    } else {
        PathClassLoader(apkFile.absolutePath, context.classLoader)
    }
    return LoadedExtensionArchive(packageName = pkgName, classNames = classNames, classLoader = loader)
}

actual fun platformValidateParserJarFile(file: File) {
    val hasDex = runCatching {
        ZipFile(file).use { zip -> zip.getEntry("classes.dex") != null }
    }.getOrDefault(false)
    if (!hasDex) {
        file.delete()
        error("Este .jar não contém bytecode Android (classes.dex). Use um pacote .jar compatível compilado com d8.")
    }
}

actual fun platformLoadParserJar(context: Context, jarFile: File): ClassLoader {
    if (jarFile.canWrite()) jarFile.setReadOnly()
    return PathClassLoader(jarFile.absolutePath, context.classLoader)
}

private val nuvioBridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

@SuppressLint("SetJavaScriptEnabled")
actual suspend fun platformRunNuvioJsScript(
    context: Context,
    scriptCode: String,
    tmdbId: String,
    mediaType: String,
    season: Int?,
    episode: Int?,
    executeNativeHttp: (String) -> String
): String? = withTimeoutOrNull(14_000) {
    withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val main = Handler(Looper.getMainLooper())
            val webView = WebView(context)
            webView.settings.allowFileAccess = false
            webView.settings.allowContentAccess = false
            webView.settings.javaScriptEnabled = true
            webView.settings.domStorageEnabled = true

            var destroyed = false
            fun cleanup() {
                if (destroyed) return
                destroyed = true
                runCatching {
                    webView.stopLoading()
                    webView.removeJavascriptInterface("TsumugiBridge")
                    webView.destroy()
                }
            }
            cont.invokeOnCancellation { main.post { cleanup() } }

            val bridge = object {
                @JavascriptInterface
                fun finish(resultJson: String?) {
                    main.post {
                        cleanup()
                        if (cont.isActive) cont.resume(resultJson)
                    }
                }

                @JavascriptInterface
                fun httpFetch(callId: String, reqJson: String) {
                    nuvioBridgeScope.launch {
                        val responsePayload = executeNativeHttp(reqJson)
                        val escaped = JsonPrimitive(responsePayload).toString()
                        main.post {
                            if (!cont.isActive || destroyed) return@post
                            runCatching {
                                webView.evaluateJavascript(
                                    "window.__tsumugiResolveFetch && window.__tsumugiResolveFetch(${JsonPrimitive(callId)}, $escaped);",
                                    null
                                )
                            }
                        }
                    }
                }
            }

            webView.addJavascriptInterface(bridge, "TsumugiBridge")

            val seasonJs = season?.toString() ?: "null"
            val episodeJs = episode?.toString() ?: "null"
            val encodedScript = JsonPrimitive(scriptCode).toString().replace("<", "\\u003c")

            val html = """
                <!DOCTYPE html>
                <html><head><meta charset="utf-8"></head><body>
                <script>
                (function() {
                  var pending = {};
                  var seq = 1;
                  window.__tsumugiResolveFetch = function(id, payloadStr) {
                    var cb = pending[id];
                    if (!cb) return;
                    delete pending[id];
                    try {
                      var d = JSON.parse(payloadStr);
                      if (d.error) { cb.reject(new Error(d.error)); return; }
                      var hdrs = d.headers || {};
                      cb.resolve({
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
                        text: function() { return Promise.resolve(d.body || ''); },
                        json: function() { return Promise.resolve(JSON.parse(d.body || 'null')); }
                      });
                    } catch (e) { cb.reject(e); }
                  };

                  window.fetch = function(input, init) {
                    return new Promise(function(resolve, reject) {
                      var id = String(seq++);
                      pending[id] = { resolve: resolve, reject: reject };
                      var url = typeof input === 'string' ? input : (input && input.url ? input.url : '');
                      var opts = init || {};
                      TsumugiBridge.httpFetch(id, JSON.stringify({
                        url: url,
                        method: (opts.method || 'GET').toUpperCase(),
                        headers: opts.headers || {},
                        body: typeof opts.body === 'string' ? opts.body : (opts.body ? JSON.stringify(opts.body) : null)
                      }));
                    });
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

                  function wrapEls(els) {
                    var arr = Array.prototype.slice.call(els || []);
                    var obj = {
                      length: arr.length,
                      find: function(sel) {
                        var found = [];
                        arr.forEach(function(el) { if (el.querySelectorAll) found = found.concat(Array.prototype.slice.call(el.querySelectorAll(sel))); });
                        return wrapEls(found);
                      },
                      first: function() { return wrapEls(arr.length ? [arr[0]] : []); },
                      last: function() { return wrapEls(arr.length ? [arr[arr.length - 1]] : []); },
                      eq: function(i) { return wrapEls(arr[i] ? [arr[i]] : []); },
                      attr: function(name) { return arr[0] && arr[0].getAttribute ? arr[0].getAttribute(name) : undefined; },
                      text: function() { return arr.map(function(el) { return el.textContent || ''; }).join(''); },
                      html: function() { return arr[0] ? arr[0].innerHTML : ''; },
                      each: function(fn) { arr.forEach(function(el, i) { fn.call(el, i, el); }); return obj; },
                      map: function(fn) {
                        var res = arr.map(function(el, i) { return fn.call(el, i, el); });
                        return { get: function() { return res; } };
                      },
                      toArray: function() { return arr; }
                    };
                    return obj;
                  }
                  var cheerioShim = {
                    load: function(htmlStr) {
                      var doc = new DOMParser().parseFromString(String(htmlStr || ''), 'text/html');
                      var $ = function(sel) {
                        if (!sel) return wrapEls([]);
                        if (typeof sel === 'string') return wrapEls(doc.querySelectorAll(sel));
                        if (sel.nodeType) return wrapEls([sel]);
                        return wrapEls(sel);
                      };
                      $.html = function() { return doc.documentElement.outerHTML; };
                      return $;
                    }
                  };

                  window.require = function(mod) {
                    var m = String(mod || '').toLowerCase();
                    if (m.indexOf('cheerio') !== -1) return cheerioShim;
                    if (m.indexOf('axios') !== -1) return makeAxios();
                    return {};
                  };

                  var module = { exports: {} };
                  var exports = module.exports;

                  Promise.resolve().then(function() {
                    var source = $encodedScript;
                    var fn = new Function('module', 'exports', 'require', 'fetch', source + '\n; return (typeof getStreams === "function") ? getStreams : (module.exports && (module.exports.getStreams || module.exports.default || module.exports));');
                    var entry = fn(module, exports, window.require, window.fetch);
                    var getter = (typeof entry === 'function') ? entry : (entry && typeof entry.getStreams === 'function' ? entry.getStreams.bind(entry) : null);
                    if (!getter) return [];
                    return getter(${JsonPrimitive(tmdbId)}, ${JsonPrimitive(mediaType)}, $seasonJs, $episodeJs);
                  }).then(function(streams) {
                    var result = Array.isArray(streams) ? streams : (streams && (streams.streams || streams.sources || streams.results)) || [];
                    TsumugiBridge.finish(JSON.stringify(Array.isArray(result) ? result : []));
                  }).catch(function(err) {
                    TsumugiBridge.finish(JSON.stringify([]));
                  });
                })();
                </script>
                </body></html>
            """.trimIndent()

            webView.loadDataWithBaseURL("https://localhost/", html, "text/html", "UTF-8", null)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
actual suspend fun platformEvaluateWebViewJs(
    context: Context,
    baseUrl: String,
    script: String,
    timeoutMs: Long
): String? = withTimeoutOrNull(timeoutMs) {
    withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val webView = WebView(context)
            webView.settings.javaScriptEnabled = true
            webView.settings.domStorageEnabled = true
            webView.settings.allowFileAccess = false
            webView.settings.allowContentAccess = false
            webView.webViewClient = object : android.webkit.WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    view?.evaluateJavascript(script) { result ->
                        runCatching { webView.destroy() }
                        if (cont.isActive) cont.resume(result)
                    }
                }
            }
            cont.invokeOnCancellation {
                Handler(Looper.getMainLooper()).post { runCatching { webView.destroy() } }
            }
            webView.loadUrl(baseUrl)
        }
    }
}

actual fun platformIsWifiConnected(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
}

actual fun platformRegisterNetworkWatcher(context: Context, onChanged: () -> Unit) {
    runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = onChanged()
            override fun onLost(network: Network) = onChanged()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = onChanged()
        })
    }
}

actual fun platformSyncDownloadService(
    context: Context,
    activeCount: Int,
    title: String?,
    text: String?,
    progressPercent: Int,
    indeterminate: Boolean
) {
    if (activeCount > 0) {
        runCatching { DownloadForegroundService.start(context) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val notif = DownloadForegroundService.buildNotification(
            context = context,
            title = title ?: "Tsumugi · Downloads",
            text = text ?: "$progressPercent%",
            progress = progressPercent,
            indeterminate = indeterminate
        )
        runCatching { NotificationManagerCompat.from(context).notify(DownloadForegroundService.NOTIF_ID, notif) }
    } else {
        runCatching { DownloadForegroundService.stop(context) }
        runCatching { NotificationManagerCompat.from(context).cancel(DownloadForegroundService.NOTIF_ID) }
    }
}

actual fun platformScheduleLibraryUpdates(context: Context, intervalHours: Int, wifiOnly: Boolean) {
    val wm = WorkManager.getInstance(context.applicationContext)
    if (intervalHours <= 0) {
        wm.cancelUniqueWork("tsumugi_library_updates_periodic")
        return
    }
    val constraints = Constraints.Builder()
        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .build()
    val req = PeriodicWorkRequestBuilder<LibraryUpdateWorker>(
        intervalHours.toLong().coerceAtLeast(6L),
        TimeUnit.HOURS
    ).setConstraints(constraints).build()
    wm.enqueueUniquePeriodicWork("tsumugi_library_updates_periodic", ExistingPeriodicWorkPolicy.UPDATE, req)
}

actual fun platformRunLibraryUpdateNow(context: Context) {
    val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()
    val req = OneTimeWorkRequestBuilder<LibraryUpdateWorker>()
        .setConstraints(constraints)
        .build()
    WorkManager.getInstance(context.applicationContext)
        .enqueueUniqueWork("tsumugi_library_updates_now", ExistingWorkPolicy.KEEP, req)
}

actual fun platformPostUpdatesNotification(context: Context, newCount: Int) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
    }
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val ch = NotificationChannel(
            LibraryUpdateManager.CHANNEL_ID,
            "Novidades da biblioteca",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        nm.createNotificationChannel(ch)
    }
    val notif = NotificationCompat.Builder(context, LibraryUpdateManager.CHANNEL_ID)
        .setSmallIcon(android.R.drawable.stat_notify_sync)
        .setContentTitle("Tsumugi · Novidades na biblioteca")
        .setContentText("$newCount novo(s) capítulo(s) ou episódio(s) disponíveis.")
        .setAutoCancel(true)
        .build()
    runCatching { NotificationManagerCompat.from(context).notify(2001, notif) }
}

actual fun platformScheduleLocalSnapshots(context: Context, enabled: Boolean) {
    val manager = WorkManager.getInstance(context)
    val work = "library.snapshots.daily"
    if (enabled) {
        manager.enqueueUniquePeriodicWork(
            work,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SnapshotWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiresStorageNotLow(true).build())
                .build()
        )
    } else {
        manager.cancelUniqueWork(work)
    }
}

actual fun platformCaptureVideoFrame(surface: Any?, outFile: File, onDone: (Boolean) -> Unit) {
    val sv = surface as? SurfaceView
    if (sv == null || !sv.holder.surface.isValid || sv.width <= 0) {
        onDone(false)
        return
    }
    val bitmap = createBitmap(480, (480L * sv.height / sv.width).toInt().coerceIn(180, 800))
    runCatching {
        PixelCopy.request(sv, bitmap, { result ->
            if (result != PixelCopy.SUCCESS) {
                bitmap.recycle()
                onDone(false)
                return@request
            }
            CoroutineScope(Dispatchers.IO).launch {
                val ok = try {
                    outFile.parentFile?.mkdirs()
                    val temp = File(outFile.parentFile, "frame.tmp")
                    temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) } && temp.renameTo(outFile)
                } catch (_: Exception) {
                    false
                } finally {
                    bitmap.recycle()
                }
                onDone(ok)
            }
        }, Handler(Looper.getMainLooper()))
    }.onFailure {
        bitmap.recycle()
        onDone(false)
    }
}

actual fun platformOpenInputStream(context: Context, uriOrPath: String): InputStream? {
    return runCatching {
        if (uriOrPath.startsWith("content://") || uriOrPath.startsWith("file://")) {
            context.contentResolver.openInputStream(uriOrPath.toUri())
        } else {
            File(uriOrPath).takeIf { it.isFile }?.inputStream()
        }
    }.getOrNull()
}

actual fun platformDisplayName(context: Context, uriOrPath: String): String? {
    if (uriOrPath.startsWith("content://")) {
        runCatching {
            context.contentResolver.query(uriOrPath.toUri(), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) return c.getString(0)
            }
        }
    }
    return uriOrPath.substringAfterLast('/').substringAfterLast('\\').ifBlank { null }
}

actual suspend fun platformDecodeImageToPng(context: Context, model: Any, maxDimension: Int): ByteArray =
    withContext(Dispatchers.IO) {
        val loader = SingletonImageLoader.get(context)
        val request = ImageRequest.Builder(context)
            .data(model)
            .size(maxDimension, maxDimension)
            .precision(Precision.INEXACT)
            .allowHardware(false)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .build()
        val result = loader.execute(request) as? SuccessResult ?: error("Imagem indisponível")
        val bmp = result.image.toBitmap()
        val out = ByteArrayOutputStream()
        check(bmp.compress(Bitmap.CompressFormat.PNG, 100, out))
        out.toByteArray()
    }

actual suspend fun platformSaveCoverToPublicGallery(context: Context, title: String, pngBytes: ByteArray) =
    withContext(Dispatchers.IO) {
        val base = title.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(64).ifBlank { "Capa" }
        val name = "$base-${System.currentTimeMillis()}.png"
        if (Build.VERSION.SDK_INT >= 29) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Tsumugi/Capas")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
            try {
                checkNotNull(resolver.openOutputStream(uri)).use { it.write(pngBytes) }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                check(resolver.update(uri, values, null, null) > 0)
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val folder = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Tsumugi/Capas")
            folder.mkdirs()
            val file = File(folder, name)
            try {
                file.writeBytes(pngBytes)
                MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/png"), null)
            } catch (e: Exception) {
                file.delete()
                throw e
            }
        }
    }

actual fun platformOpenExternalUrl(context: Context, url: String): Boolean = runCatching {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
    true
}.getOrDefault(false)

actual fun platformOpenExternalVideo(
    context: Context,
    url: String,
    title: String,
    headers: Map<String, String>
): Boolean = runCatching {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(Uri.parse(url), "video/*")
        putExtra("title", title)
        if (headers.isNotEmpty()) {
            putExtra("headers", headers.entries.flatMap { listOf(it.key, it.value) }.toTypedArray())
        }
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(Intent.createChooser(intent, "Abrir com player externo").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
}.getOrDefault(false)

actual fun platformCopyToClipboard(context: Context, label: String, text: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}

actual fun platformReadLegalAsset(context: Context, name: String): String? = runCatching {
    context.assets.open("legal/$name").bufferedReader().use { it.readText() }
}.getOrNull()

actual fun platformClearAllAppData(context: Context, container: TsumugiContainer) {
    runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        am?.clearApplicationUserData()
    }
}
