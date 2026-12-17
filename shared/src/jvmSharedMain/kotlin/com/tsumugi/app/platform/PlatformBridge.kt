package com.tsumugi.app.platform

import android.content.Context
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.local.TsumugiDatabase
import java.io.File
import java.io.InputStream

data class LoadedExtensionArchive(
    val packageName: String,
    val classNames: List<String>,
    val classLoader: ClassLoader
)

expect fun platformIsDesktop(): Boolean
expect fun platformAppUserAgent(): String
expect fun platformCreateDatabase(context: Context): TsumugiDatabase
expect suspend fun <R> platformDatabaseTransaction(db: TsumugiDatabase, block: suspend () -> R): R

expect fun platformInspectAndLoadExtensionApk(
    context: Context,
    apkFile: File,
    fallbackPkg: String,
    displayName: String,
    isAnime: Boolean
): LoadedExtensionArchive

expect fun platformValidateParserJarFile(file: File)
expect fun platformLoadParserJar(context: Context, jarFile: File): ClassLoader

expect suspend fun platformRunNuvioJsScript(
    context: Context,
    scriptCode: String,
    tmdbId: String,
    mediaType: String,
    season: Int?,
    episode: Int?,
    executeNativeHttp: (String) -> String
): String?

expect suspend fun platformEvaluateWebViewJs(
    context: Context,
    baseUrl: String,
    script: String,
    timeoutMs: Long
): String?

expect fun platformIsWifiConnected(context: Context): Boolean
expect fun platformRegisterNetworkWatcher(context: Context, onChanged: () -> Unit)
expect fun platformSyncDownloadService(
    context: Context,
    activeCount: Int,
    title: String?,
    text: String?,
    progressPercent: Int,
    indeterminate: Boolean
)

expect fun platformScheduleLibraryUpdates(context: Context, intervalHours: Int, wifiOnly: Boolean)
expect fun platformRunLibraryUpdateNow(context: Context)
expect fun platformPostUpdatesNotification(context: Context, newCount: Int)
expect fun platformScheduleLocalSnapshots(context: Context, enabled: Boolean)
expect fun platformRegisterActiveContainer(container: TsumugiContainer)

expect fun platformCaptureVideoFrame(surface: Any?, outFile: File, onDone: (Boolean) -> Unit)
expect fun platformOpenInputStream(context: Context, uriOrPath: String): InputStream?
expect fun platformDisplayName(context: Context, uriOrPath: String): String?
expect suspend fun platformDecodeImageToPng(context: Context, model: Any, maxDimension: Int): ByteArray
expect suspend fun platformSaveCoverToPublicGallery(context: Context, title: String, pngBytes: ByteArray)

expect fun platformOpenExternalUrl(context: Context, url: String): Boolean
expect fun platformOpenExternalVideo(
    context: Context,
    url: String,
    title: String,
    headers: Map<String, String>
): Boolean
expect fun platformCopyToClipboard(context: Context, label: String, text: String)
expect fun platformReadLegalAsset(context: Context, name: String): String?
expect fun platformClearAllAppData(context: Context, container: TsumugiContainer)
