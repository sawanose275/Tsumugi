package com.tsumugi.app.data.downloads

import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import android.content.Context
import android.net.Uri
import com.tsumugi.app.platform.platformIsWifiConnected
import com.tsumugi.app.platform.platformRegisterNetworkWatcher
import com.tsumugi.app.platform.platformSyncDownloadService
import com.tsumugi.app.data.extensions.ExternalJarEngine
import com.tsumugi.app.data.extensions.ExternalRepoEngine
import com.tsumugi.app.data.local.TsumugiDatabase
import com.tsumugi.app.data.local.DownloadEntity
import com.tsumugi.app.data.local.DownloadKind
import com.tsumugi.app.data.local.DownloadStatus
import com.tsumugi.app.data.local.SettingsStore
import com.tsumugi.app.data.model.ExternalSubtitle
import com.tsumugi.app.data.model.MangaChapter
import com.tsumugi.app.data.model.MangaPage
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.model.StreamSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Unified offline download queue for Tsumugi:
 * - Resumable direct HTTP video (.mp4 / .mkv via Range requests)
 * - HLS (.m3u8) video downloaded segment-by-segment into an offline local playlist
 * - External subtitle sidecar (.srt / .vtt)
 * - Manga chapters as image folders or .cbz archives
 */
class TsumugiDownloadManager(
    private val appContext: Context,
    private val http: OkHttpClient,
    private val database: TsumugiDatabase,
    private val settingsStore: SettingsStore,
    private val externalJarEngine: ExternalJarEngine,
    private val externalRepoEngine: ExternalRepoEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val schedulerMutex = Mutex()
    private val runningJobs = ConcurrentHashMap<String, Job>()

    private val _speedsBytesPerSec = MutableStateFlow<Map<String, Long>>(emptyMap())
    val speedsBytesPerSec: StateFlow<Map<String, Long>> = _speedsBytesPerSec.asStateFlow()
    private val live = MutableStateFlow<Map<String, TransferProgress>>(emptyMap())
    internal val liveProgress = live.asStateFlow()
    private val checkpoints = ConcurrentHashMap<String, Long>()

    private val _foregroundActive = MutableStateFlow(false)
    val foregroundActive: StateFlow<Boolean> = _foregroundActive.asStateFlow()

    data class NotificationSnapshot(
        val title: String,
        val text: String,
        val progress: Int,
        val indeterminate: Boolean
    )

    @Volatile
    private var latestNotificationSnapshot: NotificationSnapshot? = null

    fun currentNotificationSnapshot(): NotificationSnapshot? = latestNotificationSnapshot

    internal fun setForegroundServiceRunning(running: Boolean) {
        _foregroundActive.value = running
    }

    private val rootDir = File(appContext.filesDir, "downloads").apply { mkdirs() }
    private val videoDir = File(rootDir, "video").apply { mkdirs() }
    private val mangaDir = File(rootDir, "manga").apply { mkdirs() }

    companion object {
        const val CHANNEL_ID = "tsumugi_downloads"
    }

    private val downloadHttp: OkHttpClient by lazy {
        http.newBuilder()
            .cache(null)
            .callTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
            .build()
    }

    fun resumePendingOnStartup() {
        scope.launch {
            schedulerMutex.withLock { database.downloadDao().requeueInterrupted() }
            platformRegisterNetworkWatcher(appContext) {
                scope.launch { pumpQueue() }
            }
            settingsStore.settings.map { it.downloadWifiOnly to it.downloadConcurrency }
                .distinctUntilChanged().collect { pumpQueue() }
        }
    }

    /**
     * Enqueues a video stream download. Returns an error string if unsupported, or null on success.
     */
    suspend fun enqueueVideo(
        mediaId: String,
        title: String,
        coverUrl: String?,
        unitId: String,
        unitLabel: String,
        stream: StreamSource,
        subtitle: ExternalSubtitle? = null
    ): String? {
        val url = stream.url.trim()
        if (url.startsWith("magnet:", ignoreCase = true) || url.endsWith(".torrent", ignoreCase = true)) {
            return "Este formato de link não é suportado para download local."
        }
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return "URL de stream inválida para download."
        }
        val cleanUrl = url.substringBefore('?').lowercase(Locale.ROOT)
        val kind = if (cleanUrl.endsWith(".m3u8") || cleanUrl.contains("/hls/") || url.contains("m3u8", ignoreCase = true)) {
            DownloadKind.VIDEO_HLS
        } else {
            DownloadKind.VIDEO_DIRECT
        }
        val id = "vid|${mediaId}|$unitId"
        val headersJson = if (stream.headers.isNotEmpty()) json.encodeToString(stream.headers) else null
        val chosenSub = subtitle ?: stream.subtitles.firstOrNull { isPtLang(it.language) } ?: stream.subtitles.firstOrNull()
        val enqueued = schedulerMutex.withLock {
            val existing = database.downloadDao().getById(id)
            if (existing?.status == DownloadStatus.RUNNING || existing?.status == DownloadStatus.QUEUED) return@withLock false
            if (existing != null && existing.status == DownloadStatus.COMPLETED && existing.localPath != null && File(existing.localPath).exists()) {
                return@withLock false
            }
            // If re-enqueuing with a different stream URL or kind, remove stale partial files to prevent corruption.
            if (existing != null && (existing.url != url || existing.kind != kind)) {
                deleteFilesFor(existing)
            }
            database.downloadDao().upsert(
                DownloadEntity(
                    id = id,
                    kind = kind,
                    mediaId = mediaId,
                    mediaType = MediaType.VIDEO,
                    title = title,
                    coverUrl = coverUrl,
                    unitId = unitId,
                    unitLabel = unitLabel,
                    sourceName = stream.sourceName,
                    url = url,
                    headersJson = headersJson,
                    subtitleUrl = chosenSub?.url,
                    subtitleLang = chosenSub?.language,
                    status = DownloadStatus.QUEUED,
                    sortOrder = System.currentTimeMillis()
                )
            )
            true
        }
        if (enqueued) pumpQueue()
        return null
    }

    suspend fun enqueueMangaChapter(
        mediaId: String,
        title: String,
        coverUrl: String?,
        chapter: MangaChapter
    ) {
        val id = "mng|$mediaId|${chapter.id}"
        val existing = database.downloadDao().getById(id)
        if (existing?.status == DownloadStatus.RUNNING || existing?.status == DownloadStatus.QUEUED) return
        if (existing != null && existing.status == DownloadStatus.COMPLETED && existing.localPath != null && File(existing.localPath).exists()) {
            return
        }
        val label = chapter.chapterNumber?.let { "Cap. $it · ${chapter.title}" } ?: chapter.title
        database.downloadDao().upsert(
            DownloadEntity(
                id = id,
                kind = DownloadKind.MANGA_CHAPTER,
                mediaId = mediaId,
                mediaType = MediaType.MANGA,
                title = title,
                coverUrl = coverUrl,
                unitId = chapter.id,
                unitLabel = label,
                sourceName = chapter.sourceName,
                url = chapter.id,
                sourceKind = chapter.sourceKind,
                status = DownloadStatus.QUEUED,
                sortOrder = System.currentTimeMillis()
            )
        )
        pumpQueue()
    }

    suspend fun enqueueMangaChapters(
        mediaId: String,
        title: String,
        coverUrl: String?,
        chapters: List<MangaChapter>
    ) {
        val baseOrder = System.currentTimeMillis()
        chapters.forEachIndexed { idx, ch ->
            val id = "mng|$mediaId|${ch.id}"
            val existing = database.downloadDao().getById(id)
            if (existing != null && existing.status == DownloadStatus.COMPLETED && existing.localPath != null && File(existing.localPath).exists()) {
                return@forEachIndexed
            }
            val label = ch.chapterNumber?.let { "Cap. $it · ${ch.title}" } ?: ch.title
            database.downloadDao().insertIgnore(
                DownloadEntity(
                    id = id,
                    kind = DownloadKind.MANGA_CHAPTER,
                    mediaId = mediaId,
                    mediaType = MediaType.MANGA,
                    title = title,
                    coverUrl = coverUrl,
                    unitId = ch.id,
                    unitLabel = label,
                    sourceName = ch.sourceName,
                    url = ch.id,
                    sourceKind = ch.sourceKind,
                    status = DownloadStatus.QUEUED,
                    sortOrder = baseOrder + idx
                )
            )
        }
        pumpQueue()
    }

    // Serialize queue commands. A file must have only one writer, even on rapid retries.
    private fun queueCommand(action: suspend () -> Unit) {
        scope.launch {
            schedulerMutex.withLock { action() }
            pumpQueue()
        }
    }

    fun pause(id: String) = queueCommand {
        runningJobs.remove(id)?.cancelAndJoin()
        clearSpeed(id)
        val dao = database.downloadDao()
        when (dao.getById(id)?.status) {
            DownloadStatus.QUEUED, DownloadStatus.RUNNING -> dao.setStatus(id, DownloadStatus.PAUSED)
            else -> Unit
        }
    }

    fun resume(id: String) = queueCommand {
        val dao = database.downloadDao()
        when (dao.getById(id)?.status) {
            DownloadStatus.PAUSED, DownloadStatus.FAILED -> dao.setStatus(id, DownloadStatus.QUEUED)
            else -> Unit
        }
    }

    fun pauseAll() = queueCommand {
        val jobs = runningJobs.values.toList()
        runningJobs.clear()
        jobs.forEach { it.cancel() }
        jobs.forEach { it.join() }
        _speedsBytesPerSec.value = emptyMap()
        database.downloadDao().pauseAll()
        cancelNotification()
    }

    fun resumeAll() = queueCommand {
        database.downloadDao().resumeAll()
    }

    fun moveInQueue(id: String, up: Boolean) {
        scope.launch {
            val active = database.downloadDao().getAll()
                .filter { it.status != DownloadStatus.COMPLETED }
            val idx = active.indexOfFirst { it.id == id }
            if (idx < 0) return@launch
            val swapIdx = if (up) idx - 1 else idx + 1
            if (swapIdx !in active.indices) return@launch
            val a = active[idx]
            val b = active[swapIdx]
            database.downloadDao().setSortOrder(a.id, b.sortOrder)
            database.downloadDao().setSortOrder(b.id, a.sortOrder)
        }
    }

    fun cancelAndDelete(id: String) = queueCommand {
        runningJobs.remove(id)?.cancelAndJoin()
        clearSpeed(id)
        val dao = database.downloadDao()
        dao.getById(id)?.let { deleteFilesFor(it) }
        dao.deleteById(id)
    }

    fun pauseWork(mediaId: String) = queueCommand {
        val dao = database.downloadDao()
        val items = dao.getAll().filter { it.mediaId == mediaId && (it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED) }
        items.forEach { item ->
            runningJobs.remove(item.id)?.cancelAndJoin()
            clearSpeed(item.id)
            dao.setStatus(item.id, DownloadStatus.PAUSED)
        }
    }

    fun resumeWork(mediaId: String) = queueCommand {
        val dao = database.downloadDao()
        val items = dao.getAll().filter { it.mediaId == mediaId && (it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED) }
        items.forEach { item ->
            dao.setStatus(item.id, DownloadStatus.QUEUED, null)
        }
    }

    fun deleteWork(mediaId: String, onlyCompleted: Boolean = false, onlyQueue: Boolean = false) = queueCommand {
        val dao = database.downloadDao()
        val items = dao.getAll().filter { item ->
            item.mediaId == mediaId && when {
                onlyCompleted -> item.status == DownloadStatus.COMPLETED
                onlyQueue -> item.status != DownloadStatus.COMPLETED
                else -> true
            }
        }
        items.forEach { item ->
            runningJobs.remove(item.id)?.cancelAndJoin()
            clearSpeed(item.id)
            deleteFilesFor(item)
            dao.deleteById(item.id)
        }
        cleanupEmptyWorkDir(mediaId)
    }

    fun deleteDownloads(ids: Collection<String>) = queueCommand {
        if (ids.isEmpty()) return@queueCommand
        val dao = database.downloadDao()
        val touchedMedia = mutableSetOf<String>()
        ids.forEach { id ->
            runningJobs.remove(id)?.cancelAndJoin()
            clearSpeed(id)
            dao.getById(id)?.let { entity ->
                touchedMedia += entity.mediaId
                deleteFilesFor(entity)
            }
            dao.deleteById(id)
        }
        touchedMedia.forEach { cleanupEmptyWorkDir(it) }
    }

    private fun cleanupEmptyWorkDir(mediaId: String) {
        val safeMedia = safeName(mediaId)
        listOf(File(videoDir, safeMedia), File(mangaDir, safeMedia)).forEach { dir ->
            if (dir.exists() && dir.isDirectory && dir.listFiles().isNullOrEmpty()) {
                dir.delete()
            }
        }
    }

    suspend fun deleteCompletedIfAutoCleanup(mediaId: String, unitId: String) = schedulerMutex.withLock {
        if (!settingsStore.settings.value.downloadDeleteAfterFinish) return@withLock
        val dl = database.downloadDao().completedFor(mediaId, unitId) ?: return@withLock
        deleteFilesFor(dl)
        database.downloadDao().deleteById(dl.id)
        cleanupEmptyWorkDir(mediaId)
    }

    /** Returns (videoFileOrM3u8, optionalLocalSubtitleFile) if completed and present on disk. */
    suspend fun resolveLocalVideo(mediaId: String, unitId: String): Pair<File, File?>? = withContext(Dispatchers.IO) {
        val dl = database.downloadDao().completedFor(mediaId, unitId) ?: return@withContext null
        val path = dl.localPath ?: return@withContext null
        val f = File(path)
        if (!f.exists()) return@withContext null
        val sub = dl.localSubtitlePath?.let { File(it) }?.takeIf { it.exists() }
        f to sub
    }

    /** Returns offline MangaPages from either a downloaded folder or a downloaded .cbz archive. */
    suspend fun resolveLocalMangaPages(mediaId: String, chapterId: String): List<MangaPage>? = withContext(Dispatchers.IO) {
        val dl = database.downloadDao().completedFor(mediaId, chapterId) ?: return@withContext null
        val path = dl.localPath ?: return@withContext null
        val f = File(path)
        if (!f.exists()) return@withContext null
        if (f.isDirectory) {
            val imgs = f.listFiles()
                ?.filter { it.isFile && isImageExt(it.name) }
                ?.sortedBy { it.name }
                .orEmpty()
            if (imgs.isEmpty()) return@withContext null
            return@withContext imgs.mapIndexed { idx, file ->
                MangaPage(index = idx, url = Uri.fromFile(file).toString())
            }
        }
        if (f.isFile && f.name.endsWith(".cbz", ignoreCase = true)) {
            val extractDir = File(appContext.cacheDir, "dl_cbz_${safeName(dl.id)}_${f.lastModified()}")
            val existing = extractDir.listFiles()?.filter { it.isFile && isImageExt(it.name) }?.sortedBy { it.name }.orEmpty()
            if (existing.isNotEmpty() && (dl.itemsTotal <= 0 || existing.size == dl.itemsTotal) && existing.all { it.length() > 0 }) {
                return@withContext existing.mapIndexed { idx, file -> MangaPage(idx, Uri.fromFile(file).toString()) }
            }
            val tmpDir = File(appContext.cacheDir, "dl_cbz_tmp_${safeName(dl.id)}_${System.currentTimeMillis()}").apply { mkdirs() }
            val maxEntries = 2_000
            val maxBytes = 500L * 1024L * 1024L
            var totalExtractedBytes = 0L
            val extracted = runCatching {
                val outList = mutableListOf<File>()
                ZipFile(f).use { zip ->
                    val entries = zip.entries().toList()
                        .filter { !it.isDirectory && isImageExt(it.name) }
                        .sortedBy { it.name }
                        .take(maxEntries)
                    val buf = ByteArray(16 * 1024)
                    entries.forEachIndexed { idx, entry ->
                        val ext = entry.name.substringAfterLast('.', "jpg")
                            .lowercase(Locale.ROOT)
                            .takeIf { it in setOf("jpg", "jpeg", "png", "webp", "avif", "gif") } ?: "jpg"
                        val out = File(tmpDir, "%04d.%s".format(idx + 1, ext))
                        zip.getInputStream(entry).use { input ->
                            out.outputStream().use { output ->
                                while (true) {
                                    val r = input.read(buf)
                                    if (r == -1) break
                                    totalExtractedBytes += r
                                    if (totalExtractedBytes > maxBytes) error("CBZ exceeds extraction safety limit")
                                    output.write(buf, 0, r)
                                }
                            }
                        }
                        outList.add(out)
                    }
                }
                outList
            }.getOrElse {
                tmpDir.deleteRecursively()
                return@withContext null
            }
            if (extracted.isEmpty()) {
                tmpDir.deleteRecursively()
                return@withContext null
            }
            extractDir.deleteRecursively()
            if (tmpDir.renameTo(extractDir)) {
                val finalImgs = extractDir.listFiles()?.filter { it.isFile && isImageExt(it.name) }?.sortedBy { it.name }.orEmpty()
                return@withContext finalImgs.mapIndexed { idx, file -> MangaPage(idx, Uri.fromFile(file).toString()) }
            }
            return@withContext extracted.mapIndexed { idx, file -> MangaPage(idx, Uri.fromFile(file).toString()) }
        }
        null
    }

    fun computeTotalStorageBytes(): Long = folderSize(rootDir)

    private fun folderSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { folderSize(it) } ?: 0L
    }

    private fun deleteFilesFor(entity: DownloadEntity) {
        entity.localPath?.let { p ->
            val f = File(p)
            if (f.exists()) {
                if (f.name == "index.m3u8" && f.parentFile != null) {
                    f.parentFile?.deleteRecursively()
                } else {
                    f.deleteRecursively()
                }
            }
        }
        entity.localSubtitlePath?.let { File(it).delete() }
        // Clean potential partial files
        val safeMedia = safeName(entity.mediaId)
        val safeUnit = safeName(entity.unitId)
        File(videoDir, "$safeMedia/$safeUnit.part").delete()
        File(videoDir, "$safeMedia/$safeUnit").deleteRecursively()
        File(mangaDir, "$safeMedia/$safeUnit").deleteRecursively()
        File(mangaDir, "$safeMedia/$safeUnit.cbz").delete()
    }

    private suspend fun pumpQueue(): Unit = schedulerMutex.withLock {
        val settings = settingsStore.settings.value
        val maxConcurrent = settings.downloadConcurrency.coerceIn(1, 4)

        // Check Wi-Fi only restriction: stop already-running downloads and requeue them when leaving Wi-Fi
        if (settings.downloadWifiOnly && !isOnWifi()) {
            if (runningJobs.isNotEmpty()) {
                val jobs = runningJobs.values.toList()
                runningJobs.clear()
                jobs.forEach { it.cancel() }
                jobs.forEach { runCatching { it.join() } }
                _speedsBytesPerSec.value = emptyMap()
                database.downloadDao().requeueInterrupted()
            }
            cancelNotification()
            return@withLock
        }

        while (runningJobs.size < maxConcurrent) {
            val next = database.downloadDao().nextQueued() ?: break
            if (runningJobs.containsKey(next.id)) break
            database.downloadDao().setStatus(next.id, DownloadStatus.RUNNING, null)
            val job = scope.launch {
                try {
                    when (next.kind) {
                        DownloadKind.VIDEO_DIRECT -> runDirectVideoDownload(next)
                        DownloadKind.VIDEO_HLS -> runHlsVideoDownload(next)
                        DownloadKind.MANGA_CHAPTER -> runMangaChapterDownload(next)
                    }
                } catch (_: CancellationException) {
                    withContext(kotlinx.coroutines.NonCancellable) { flushProgress(next.id) }
                    // Pause or cancel handled by caller
                } catch (e: Exception) {
                    flushProgress(next.id)
                    database.downloadDao().setStatus(
                        next.id,
                        DownloadStatus.FAILED,
                        e.message ?: "Erro durante o download"
                    )
                } finally {
                    live.update { it - next.id }
                    checkpoints.remove(next.id)
                }
            }
            runningJobs[next.id] = job
            job.invokeOnCompletion {
                queueCommand {
                    if (runningJobs.remove(next.id, job)) clearSpeed(next.id)
                }
            }
        }
        updateNotification()
    }

    private suspend fun flushProgress(id: String) {
        val p = live.value[id] ?: return
        database.downloadDao().setProgress(id, p.percent, p.done, p.total, p.parts, p.count)
    }

    private suspend fun reportProgress(id: String, progress: TransferProgress) {
        live.update { it + (id to progress) }
        val now = android.os.SystemClock.elapsedRealtime()
        if (shouldCheckpoint(checkpoints[id], now)) {
            flushProgress(id)
            checkpoints[id] = now
            updateNotification()
        }
    }

    private suspend fun runDirectVideoDownload(item: DownloadEntity) {
        val targetDir = File(videoDir, safeName(item.mediaId)).apply { mkdirs() }
        val ext = guessVideoExt(item.url)
        val partFile = File(targetDir, "${safeName(item.unitId)}.part")
        val finalFile = File(targetDir, "${safeName(item.unitId)}.$ext")
        val headers = parseHeaders(item.headersJson)
        var downloaded = 0L
        var totalBytes = 0L
        var attempt = 0
        while (true) {
            val existingBytes = if (partFile.exists()) partFile.length() else 0L
            val reqBuilder = Request.Builder().url(item.url)
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            if (existingBytes > 0L) {
                reqBuilder.header("Range", "bytes=$existingBytes-")
            }
            val call = downloadHttp.newCall(reqBuilder.build())
            val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { if (it != null) call.cancel() }
            var retryFromZero = false
            try {
                call.execute().use { res ->
                    if (res.code == 416 && existingBytes > 0L && attempt == 0) {
                        partFile.delete()
                        retryFromZero = true
                        return@use
                    }
                    if (!res.isSuccessful && res.code != 206) {
                        error("HTTP ${res.code} ao baixar vídeo")
                    }
                    if (res.code == 206) check(validByteRange(res.header("Content-Range"), existingBytes, res.body.contentLength())) {
                        "O servidor retornou uma faixa de bytes incompatível"
                    }
                    val isResume = res.code == 206 && existingBytes > 0L
                    val contentLen = res.body.contentLength().coerceAtLeast(0L)
                    totalBytes = if (isResume && contentLen > 0L) existingBytes + contentLen else contentLen
                    downloaded = if (isResume) existingBytes else 0L

                    FileOutputStream(partFile, isResume).use { out ->
                        val buf = ByteArray(32 * 1024)
                        val stream = res.body.byteStream()
                        var lastReportAt = System.currentTimeMillis()
                        var bytesSinceReport = 0L

                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = stream.read(buf)
                            if (read == -1) break
                            out.write(buf, 0, read)
                            downloaded += read
                            bytesSinceReport += read

                            val now = System.currentTimeMillis()
                            if (now - lastReportAt >= 450L) {
                                val elapsedSec = ((now - lastReportAt) / 1000.0).coerceAtLeast(0.1)
                                setSpeed(item.id, (bytesSinceReport / elapsedSec).toLong())
                                val pct = if (totalBytes > 0L) ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 99) else 0
                                reportProgress(item.id, TransferProgress(pct, downloaded, totalBytes))
                                lastReportAt = now
                                bytesSinceReport = 0L
                            }
                        }
                    }
                }
            } finally {
                cancelHandle?.dispose()
            }
            if (retryFromZero) {
                attempt++
                continue
            }
            break
        }

        currentCoroutineContext().ensureActive()
        check(downloaded > 0 && (totalBytes <= 0 || downloaded == totalBytes)) { "Download incompleto" }
        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
        }

        val subPath = maybeDownloadSubtitle(item, targetDir, safeName(item.unitId))
        val finalSize = finalFile.length()
        database.downloadDao().upsert(
            item.copy(
                status = DownloadStatus.COMPLETED,
                progress = 100,
                bytesDone = finalSize,
                bytesTotal = finalSize,
                localPath = finalFile.absolutePath,
                localSubtitlePath = subPath,
                error = null,
                completedAt = System.currentTimeMillis()
            )
        )
    }

    private suspend fun runHlsVideoDownload(item: DownloadEntity) {
        val hlsDir = File(videoDir, "${safeName(item.mediaId)}/${safeName(item.unitId)}").apply { mkdirs() }
        val headers = parseHeaders(item.headersJson)

        val (mediaPlaylistUrl, mediaPlaylistText) = resolveHlsMediaPlaylist(item.url, headers)
        val lines = mediaPlaylistText.lines()

        // Parse segments & optional EXT-X-MAP / EXT-X-KEY URIs
        val segmentEntries = mutableListOf<Pair<Int, String>>()
        lines.forEachIndexed { idx, raw ->
            val trimmed = raw.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                segmentEntries.add(idx to resolveRelativeUrl(mediaPlaylistUrl, trimmed))
            }
        }
        if (segmentEntries.isEmpty()) error("Playlist HLS vazia ou protegida.")

        val rewrittenLines = lines.toMutableList()

        // Download any EXT-X-MAP init segment or EXT-X-KEY file locally so offline playback works
        lines.forEachIndexed { idx, raw ->
            val trimmed = raw.trim()
            if (trimmed.startsWith("#EXT-X-MAP:") || trimmed.startsWith("#EXT-X-KEY:")) {
                val uriMatch = Regex("URI=\"([^\"]+)\"").find(trimmed)
                if (uriMatch != null) {
                    val absUri = resolveRelativeUrl(mediaPlaylistUrl, uriMatch.groupValues[1])
                    val localName = if (trimmed.startsWith("#EXT-X-KEY:")) "key_$idx.key" else "init_$idx.mp4"
                    val outFile = File(hlsDir, localName)
                    if (!outFile.exists() || outFile.length() == 0L) {
                        downloadSmallFile(absUri, headers, outFile)
                    }
                    rewrittenLines[idx] = trimmed.replace(uriMatch.value, """URI="$localName"""")
                }
            }
        }

        val totalSegs = segmentEntries.size
        var totalBytes = 0L
        var lastSpeedAt = System.currentTimeMillis()
        var bytesSinceSpeed = 0L

        segmentEntries.forEachIndexed { segIdx, (lineIdx, segUrl) ->
            currentCoroutineContext().ensureActive()
            val rawExt = segUrl.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase(Locale.ROOT)
            val segExt = rawExt.takeIf { it in setOf("ts", "m4s", "mp4", "aac", "vtt", "cmfv", "cmfa") } ?: "ts"
            val segFileName = "seg_%05d.%s".format(segIdx, segExt)
            val segFile = File(hlsDir, segFileName)

            if (!segFile.exists() || segFile.length() == 0L) {
                val segBytes = downloadSmallFile(segUrl, headers, segFile)
                totalBytes += segBytes
                bytesSinceSpeed += segBytes
            } else {
                totalBytes += segFile.length()
            }
            rewrittenLines[lineIdx] = segFileName

            val now = System.currentTimeMillis()
            if (now - lastSpeedAt >= 500L || segIdx == totalSegs - 1) {
                val sec = ((now - lastSpeedAt) / 1000.0).coerceAtLeast(0.1)
                setSpeed(item.id, (bytesSinceSpeed / sec).toLong())
                val pct = (((segIdx + 1) * 100) / totalSegs).coerceIn(0, 99)
                reportProgress(item.id, TransferProgress(pct, totalBytes, 0L, segIdx + 1, totalSegs))
                lastSpeedAt = now
                bytesSinceSpeed = 0L
            }
        }

        val localPlaylist = File(hlsDir, "index.m3u8")
        localPlaylist.writeText(rewrittenLines.joinToString("\n"))

        val subPath = maybeDownloadSubtitle(item, hlsDir, "subtitle")
        database.downloadDao().upsert(
            item.copy(
                status = DownloadStatus.COMPLETED,
                progress = 100,
                bytesDone = totalBytes,
                bytesTotal = totalBytes,
                itemsDone = totalSegs,
                itemsTotal = totalSegs,
                localPath = localPlaylist.absolutePath,
                localSubtitlePath = subPath,
                error = null,
                completedAt = System.currentTimeMillis()
            )
        )
    }

    private fun resolveHlsMediaPlaylist(url: String, headers: Map<String, String>): Pair<String, String> {
        val text = fetchText(url, headers)
        if (!text.contains("#EXT-X-STREAM-INF")) return url to text

        // Pick highest bandwidth variant from master playlist
        val lines = text.lines()
        var bestUrl: String? = null
        var bestBw = -1L
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (line.startsWith("#EXT-X-STREAM-INF")) {
                val bw = Regex("BANDWIDTH=(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                val nextUrl = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.trim()
                if (nextUrl != null && bw >= bestBw) {
                    bestBw = bw
                    bestUrl = resolveRelativeUrl(url, nextUrl)
                }
            }
            i++
        }
        val target = bestUrl ?: return url to text
        return target to fetchText(target, headers)
    }

    private suspend fun runMangaChapterDownload(item: DownloadEntity) {
        val pages = if (item.sourceKind?.startsWith("extrepo-manga:") == true || item.url.startsWith("ext-ch|")) {
            externalRepoEngine.fetchMangaPages(item.url)
        } else {
            externalJarEngine.fetchPages(item.url)
        }
        if (pages.isEmpty()) error("Não foi possível obter as páginas do capítulo. Abra a obra novamente e tente de novo.")

        val chapterDir = File(mangaDir, "${safeName(item.mediaId)}/${safeName(item.unitId)}").apply { mkdirs() }
        val totalPages = pages.size
        var totalBytes = 0L
        var lastSpeedAt = System.currentTimeMillis()
        var bytesSinceSpeed = 0L

        pages.forEachIndexed { idx, page ->
            currentCoroutineContext().ensureActive()
            val ext = page.url.substringBefore('#').substringBefore('?').substringAfterLast('.', "jpg")
                .lowercase(Locale.ROOT)
                .takeIf { it in setOf("jpg", "jpeg", "png", "webp", "gif", "avif") } ?: "jpg"
            val pageFile = File(chapterDir, "%04d.%s".format(idx + 1, ext))
            if (!pageFile.exists() || pageFile.length() == 0L) {
                val downloaded = downloadSmallFile(page.url, page.headers, pageFile)
                totalBytes += downloaded
                bytesSinceSpeed += downloaded
            } else {
                totalBytes += pageFile.length()
            }

            val now = System.currentTimeMillis()
            if (now - lastSpeedAt >= 400L || idx == totalPages - 1) {
                val sec = ((now - lastSpeedAt) / 1000.0).coerceAtLeast(0.1)
                setSpeed(item.id, (bytesSinceSpeed / sec).toLong())
                val pct = (((idx + 1) * 100) / totalPages).coerceIn(0, 99)
                reportProgress(item.id, TransferProgress(pct, totalBytes, 0L, idx + 1, totalPages))
                lastSpeedAt = now
                bytesSinceSpeed = 0L
            }
        }

        val finalPath = if (settingsStore.settings.value.downloadMangaAsCbz) {
            val cbzFile = File(chapterDir.parentFile, "${safeName(item.unitId)}.cbz")
            packFolderAsCbz(chapterDir, cbzFile)
            chapterDir.deleteRecursively()
            totalBytes = cbzFile.length()
            cbzFile.absolutePath
        } else {
            chapterDir.absolutePath
        }

        database.downloadDao().upsert(
            item.copy(
                status = DownloadStatus.COMPLETED,
                progress = 100,
                bytesDone = totalBytes,
                bytesTotal = totalBytes,
                itemsDone = totalPages,
                itemsTotal = totalPages,
                localPath = finalPath,
                error = null,
                completedAt = System.currentTimeMillis()
            )
        )
    }

    private fun packFolderAsCbz(dir: File, outCbz: File) {
        val files = dir.listFiles()?.filter { it.isFile && isImageExt(it.name) }?.sortedBy { it.name }.orEmpty()
        check(files.isNotEmpty()) { "Nenhuma página para compactar" }
        val tmp = File(outCbz.parentFile, "${outCbz.name}.tmp")
        try {
            ZipOutputStream(tmp.outputStream().buffered()).use { zos ->
                files.forEach { file ->
                    zos.putNextEntry(ZipEntry(file.name))
                    file.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            if (outCbz.exists()) outCbz.delete()
            check(tmp.renameTo(outCbz)) { "Falha ao salvar arquivo CBZ" }
        } finally {
            tmp.delete()
        }
    }

    private fun maybeDownloadSubtitle(item: DownloadEntity, dir: File, baseName: String): String? {
        if (!settingsStore.settings.value.downloadSubtitles) return null
        val subUrl = item.subtitleUrl?.takeIf { it.startsWith("http") } ?: return null
        return runCatching {
            val clean = subUrl.substringBefore('?').lowercase(Locale.ROOT)
            val ext = when {
                clean.endsWith(".vtt") -> "vtt"
                clean.endsWith(".ass") -> "ass"
                else -> "srt"
            }
            val subFile = File(dir, "$baseName.$ext")
            downloadSmallFile(subUrl, emptyMap(), subFile)
            subFile.absolutePath
        }.getOrNull()
    }

    private fun fetchText(url: String, headers: Map<String, String>): String {
        val req = Request.Builder().url(url).apply {
            headers.forEach { (k, v) -> header(k, v) }
        }.build()
        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code} ao baixar playlist")
            return res.body.string()
        }
    }

    private fun downloadSmallFile(url: String, headers: Map<String, String>, target: File): Long {
        val req = Request.Builder().url(url).apply {
            headers.forEach { (k, v) -> header(k, v) }
        }.build()
        externalRepoEngine.createImageCall(req, http).execute().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code} ao baixar segmento")
            val temp = File(target.parentFile, target.name + ".part")
            try {
                val size = temp.outputStream().use { res.body.byteStream().copyTo(it) }
                check(size > 0 && (res.body.contentLength() < 0 || size == res.body.contentLength())) { "Arquivo incompleto" }
                check(temp.renameTo(target)) { "Falha ao salvar arquivo" }
                return size
            } finally {
                temp.delete()
            }
        }
    }

    private fun resolveRelativeUrl(baseUrl: String, relative: String): String {
        if (relative.startsWith("http://") || relative.startsWith("https://")) return relative
        return runCatching { URI(baseUrl).resolve(relative).toString() }.getOrDefault(relative)
    }

    private fun parseHeaders(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
    }

    private fun setSpeed(id: String, bps: Long) {
        _speedsBytesPerSec.update { it + (id to bps) }
    }

    private fun clearSpeed(id: String) {
        _speedsBytesPerSec.update { it - id }
    }

    private fun isOnWifi(): Boolean = platformIsWifiConnected(appContext)

    private suspend fun updateNotification() {
        val active = database.downloadDao().getActive()
        if (active.isEmpty()) {
            latestNotificationSnapshot = null
            cancelNotification()
            return
        }
        val running = active.firstOrNull { it.status == DownloadStatus.RUNNING } ?: active.first()
        val workCount = active.map { it.mediaId }.distinct().size
        val title = if (workCount > 1) {
            "Baixando (${active.size} itens · $workCount obras)"
        } else {
            "Baixando ${running.title} (${active.size} na fila)"
        }
        val text = buildString {
            append(running.unitLabel)
            if (running.progress > 0) append(" · ${running.progress}%")
        }
        val snapshot = NotificationSnapshot(
            title = title,
            text = text,
            progress = running.progress,
            indeterminate = running.progress <= 0
        )
        latestNotificationSnapshot = snapshot
        platformSyncDownloadService(
            context = appContext,
            activeCount = active.size,
            title = snapshot.title,
            text = snapshot.text,
            progressPercent = snapshot.progress,
            indeterminate = snapshot.indeterminate
        )
    }

    private fun cancelNotification() {
        latestNotificationSnapshot = null
        platformSyncDownloadService(
            context = appContext,
            activeCount = 0,
            title = null,
            text = null,
            progressPercent = 0,
            indeterminate = false
        )
    }

    private fun safeName(raw: String): String =
        downloadFileKey(raw)

    private fun guessVideoExt(url: String): String {
        val clean = url.substringBefore('?').lowercase(Locale.ROOT)
        return when {
            clean.endsWith(".mkv") -> "mkv"
            clean.endsWith(".webm") -> "webm"
            clean.endsWith(".ts") -> "ts"
            else -> "mp4"
        }
    }

    private fun isImageExt(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
            lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".avif")
    }

    private fun isPtLang(lang: String): Boolean {
        val l = lang.lowercase(Locale.ROOT)
        return l == "pob" || l == "pt-br" || l == "pt_br" || l == "por" || l == "pt"
    }
}
