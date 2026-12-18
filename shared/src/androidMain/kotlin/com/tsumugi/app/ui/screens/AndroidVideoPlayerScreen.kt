package com.tsumugi.app.ui.screens

import com.tsumugi.app.ui.theme.TsumugiSpacing
import androidx.core.net.toUri
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.local.ProgressEntity
import com.tsumugi.app.data.model.EpisodeItem
import com.tsumugi.app.data.model.ExternalSubtitle
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.model.StreamSource
import com.tsumugi.app.ui.components.QuietEmptyState
import com.tsumugi.app.ui.theme.TsumugiType
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.LocalTsumugiStrings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private tailrec fun Context.findVideoActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findVideoActivity()
    else -> null
}

private fun formatClock(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private data class PlayerTrackOption(
    val id: String,
    val label: String,
    val subtitle: String?,
    val group: Tracks.Group,
    val trackIndex: Int,
    val selected: Boolean
)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private enum class VideoAspectOption(val label: String, val resizeMode: Int) {
    FIT("Ajustar", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    ZOOM("Zoom", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    FILL("Preencher", AspectRatioFrameLayout.RESIZE_MODE_FILL),
    WIDTH("Largura", AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH)
}

private enum class ActivePlayerSheet { NONE, STREAMS, AUDIO, SUBTITLES, SPEED, EPISODES }

private fun guessSubtitleMime(url: String): String {
    val clean = url.substringBefore('?').lowercase(Locale.ROOT)
    return when {
        clean.endsWith(".vtt") -> MimeTypes.TEXT_VTT
        clean.endsWith(".ass") || clean.endsWith(".ssa") -> MimeTypes.TEXT_SSA
        clean.endsWith(".ttml") || clean.endsWith(".xml") -> MimeTypes.APPLICATION_TTML
        else -> MimeTypes.APPLICATION_SUBRIP
    }
}

private fun isPortugueseCode(lang: String): Boolean {
    val l = lang.lowercase(Locale.ROOT)
    return l == "pob" || l == "pt-br" || l == "pt_br" || l == "por" || l == "pt" || l.startsWith("pt-")
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AndroidVideoPlayerScreen(
    container: TsumugiContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val s = LocalTsumugiStrings.current
    val activity = remember(context) { context.findVideoActivity() }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val scope = rememberCoroutineScope()
    val palette = LocalTsumugiPalette.current
    val session = container.videoSession

    if (session == null) {
        Box(
            modifier = Modifier.fillMaxSize().background(palette.bg),
            contentAlignment = Alignment.Center
        ) {
            QuietEmptyState(
                icon = Icons.Outlined.PlayArrow,
                title = s.noStream,
                message = "Escolha um filme ou episódio na tela de detalhes.",
                actionLabel = "Voltar",
                onAction = onBack
            )
        }
        return
    }

    var currentEpisode by remember { mutableStateOf(session.currentEpisode) }
    var currentEpisodeLabel by remember { mutableStateOf(session.episodeLabel) }
    var allStreams by remember { mutableStateOf(session.allStreams) }
    var currentStream by remember { mutableStateOf(session.stream) }
    var externalSubtitles by remember { mutableStateOf(session.stream.subtitles) }
    var activeExternalSub by remember {
        mutableStateOf(session.stream.subtitles.firstOrNull { isPortugueseCode(it.language) } ?: session.stream.subtitles.firstOrNull())
    }
    var autoSubCheckedForKey by remember { mutableStateOf<String?>(null) }
    var loadingEpisode by remember { mutableStateOf(false) }
    var playbackEnded by remember { mutableStateOf(false) }
    val extensionsOrNull by container.extensionsState.collectAsState()
    val extensions = extensionsOrNull.orEmpty()

    var resumePositionMs by remember { mutableLongStateOf(session.startPositionMs) }
    var playing by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var currentMs by remember { mutableLongStateOf(session.startPositionMs) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var speed by remember { mutableFloatStateOf(1f) }
    var aspectOption by remember { mutableStateOf(VideoAspectOption.FIT) }
    var isLandscape by remember { mutableStateOf(true) }
    var showRemaining by remember { mutableStateOf(false) }

    var menuOpen by remember { mutableStateOf(false) }
    var hudVisible by remember { mutableStateOf(true) }
    var inPipMode by remember { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var activeSheet by remember { mutableStateOf(ActivePlayerSheet.NONE) }
    var tracksSnapshot by remember { mutableStateOf<Tracks>(Tracks.EMPTY) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    val nextEpisode = remember(currentEpisode, session.episodes) {
        val cur = currentEpisode ?: return@remember null
        val idx = session.episodes.indexOfFirst { it.id == cur.id }
        if (idx < 0) null else session.episodes.getOrNull(idx + 1)?.takeIf { (it.season == 0) == (cur.season == 0) }
    }

    // Transient HUD feedback pills (double tap seek / brightness / volume / aspect)
    var toastBadge by remember { mutableStateOf<String?>(null) }
    var gestureHudLabel by remember { mutableStateOf<String?>(null) }
    var gestureHudFraction by remember { mutableFloatStateOf(0f) }
    var gestureHudIsBrightness by remember { mutableStateOf(true) }
    var currentBrightness by remember { mutableFloatStateOf(0.6f) }

    fun flashToast(msg: String) {
        toastBadge = msg
        scope.launch {
            delay(1400)
            if (toastBadge == msg) toastBadge = null
        }
    }

    // Immersive full-screen + keep screen on (cleanup only when leaving VideoPlayerScreen)
    DisposableEffect(activity) {
        val window = activity?.window
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (activity != null && window != null) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val attrs = window.attributes
                attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = attrs
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
    LaunchedEffect(activity, isLandscape, inPipMode) {
        val window = activity?.window ?: return@LaunchedEffect
        if (!inPipMode) {
            activity.requestedOrientation = if (isLandscape) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Callbacks and disposal belong to this episode, even during a switch.
    val playbackId = currentEpisode?.id ?: session.episodeId
    val playbackLabel = currentEpisodeLabel
    val triedUrls = remember(playbackId) { mutableSetOf<String>() }
    var forceHls by remember(playbackId, currentStream.url) { mutableStateOf(false) }
    val detectedHls = remember(playbackId, currentStream.url, reloadNonce) { java.util.concurrent.atomic.AtomicBoolean(false) }
    fun buildMediaItem(extSub: ExternalSubtitle?): MediaItem {
        val mediaItemBuilder = MediaItem.Builder().setUri(currentStream.url)
        if (forceHls) mediaItemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
        if (extSub != null) {
            val subConfig = MediaItem.SubtitleConfiguration.Builder(extSub.url.toUri())
                .setMimeType(guessSubtitleMime(extSub.url))
                .setLanguage(extSub.language)
                .setLabel(extSub.label)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            mediaItemBuilder.setSubtitleConfigurations(listOf(subConfig))
        }
        return mediaItemBuilder.build()
    }
    val initialSubForPlayer = remember(playbackId, currentStream, reloadNonce, forceHls) { activeExternalSub }
    val exoPlayer = remember(playbackId, currentStream, reloadNonce, forceHls) {
        val baseClient = currentStream.playbackClient ?: container.http
        val url = currentStream.url
        val videoHost = runCatching { java.net.URI(url).host }.getOrNull()
        val needsProbe = !forceHls && !url.substringBefore('?').endsWith(".m3u8", true)
        // Strip NetworkHelper's 2-minute callTimeout & disk cache so progressive streams never abort mid-episode,
        // and scope stream headers to the video host only so third-party subtitle servers never receive video auth/cookies.
        val playbackClient = baseClient.newBuilder()
            .callTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
            .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .cache(null)
            .apply {
                if (currentStream.headers.isNotEmpty() && !videoHost.isNullOrBlank()) {
                    addInterceptor { chain ->
                        val req = chain.request()
                        if (req.url.host.equals(videoHost, ignoreCase = true)) {
                            val b = req.newBuilder()
                            currentStream.headers.forEach { (k, v) -> b.header(k, v) }
                            chain.proceed(b.build())
                        } else {
                            chain.proceed(req)
                        }
                    }
                }
                if (needsProbe) {
                    addInterceptor { chain ->
                        val request = chain.request()
                        val response = chain.proceed(request)
                        if (response.isSuccessful && request.method == "GET" &&
                            (videoHost.isNullOrBlank() || request.url.host.equals(videoHost, ignoreCase = true))
                        ) {
                            val prefix = runCatching { response.peekBody(16).string() }.getOrNull()
                            if (prefix?.trimStart()?.startsWith("#EXTM3U") == true) detectedHls.set(true)
                        }
                        response
                    }
                }
            }
            .build()
        val okHttpFactory = OkHttpDataSource.Factory(playbackClient)
        val dataSourceFactory = DefaultDataSource.Factory(context, okHttpFactory)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                if (initialSubForPlayer != null) {
                    trackSelectionParameters = trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setPreferredTextLanguage(initialSubForPlayer.language)
                        .build()
                }
                setMediaItem(buildMediaItem(initialSubForPlayer))
                playbackParameters = PlaybackParameters(speed)
                prepare()
                if (resumePositionMs > 0L) seekTo(resumePositionMs)
                playWhenReady = true
            }
    }

    // Update external subtitle in-place on the active ExoPlayer without destroying audio/track overrides
    var appliedSubUrl by remember(exoPlayer) { mutableStateOf(initialSubForPlayer?.url) }
    LaunchedEffect(exoPlayer, activeExternalSub?.url) {
        if (appliedSubUrl == activeExternalSub?.url) return@LaunchedEffect
        appliedSubUrl = activeExternalSub?.url
        val pos = maxOf(exoPlayer.currentPosition, resumePositionMs).coerceAtLeast(0L)
        val wasPlaying = exoPlayer.playWhenReady
        if (activeExternalSub != null) {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setPreferredTextLanguage(activeExternalSub!!.language)
                .build()
        }
        exoPlayer.setMediaItem(buildMediaItem(activeExternalSub), pos)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = wasPlaying
    }

    // Fetch external subtitles from Stremio subtitle addons + merge stream-attached subtitles, auto-enabling PT-BR
    val currentPlayerState by androidx.compose.runtime.rememberUpdatedState(exoPlayer)
    LaunchedEffect(currentEpisode?.id, currentStream.url, extensions) {
        val videoId = currentEpisode?.id ?: session.stremioVideoId ?: session.mediaId
        val isLocal = currentStream.url.startsWith("file://", ignoreCase = true)
        val isInternalId = videoId.startsWith("al-") || videoId.startsWith("mal-") ||
            videoId.startsWith("appletv-") || videoId.startsWith("lb-") ||
            videoId.startsWith("ext-") || videoId.startsWith("yz-")
        val remoteSubs = if (isLocal || isInternalId) emptyList() else runCatching {
            container.stremioService.fetchSubtitles(extensions, session.stremioType, videoId)
        }.getOrDefault(emptyList())
        val merged = (currentStream.subtitles + remoteSubs).distinctBy { it.url }
        externalSubtitles = merged

        val subKey = "${currentStream.url}|$videoId"
        if (autoSubCheckedForKey != subKey && activeExternalSub == null && merged.isNotEmpty()) {
            autoSubCheckedForKey = subKey
            val ptSub = merged.firstOrNull { isPortugueseCode(it.language) }
            if (ptSub != null) {
                resumePositionMs = maxOf(resumePositionMs, currentPlayerState.currentPosition).coerceAtLeast(0L)
                activeExternalSub = ptSub
                flashToast("Legenda PT-BR ativada")
            }
        }
    }

    val surface = remember { java.util.concurrent.atomic.AtomicReference<android.view.SurfaceView?>() }
    fun snapshot() {
        if (exoPlayer.currentPosition >= 2000 && exoPlayer.duration > 0) {
            container.activityLog.snapshot(surface.get(), session.mediaId, playbackId)
        }
    }
    LaunchedEffect(playing, exoPlayer) {
        if (!playing) return@LaunchedEffect
        var start = android.os.SystemClock.elapsedRealtime()
        try {
            while (true) {
                kotlinx.coroutines.delay(15000)
                val now = android.os.SystemClock.elapsedRealtime()
                container.activityLog.record(now - start)
                start = now
                snapshot()
            }
        } finally { container.activityLog.record(android.os.SystemClock.elapsedRealtime() - start) }
    }

    fun persistNow(posMs: Long, durMs: Long, allowAutoCleanup: Boolean = false) {
        if (durMs <= 0L || posMs < 2000L) return
        val pct = ((posMs * 100) / durMs).toInt().coerceIn(0, 100)
        val unitBase = playbackLabel?.split(" · ")?.take(2)?.joinToString(" · ") ?: "Filme"
        container.saveProgress(
            ProgressEntity(
                mediaId = session.mediaId,
                mediaType = MediaType.VIDEO,
                title = session.title,
                subtitle = session.subtitle,
                coverUrl = session.coverUrl,
                backdropUrl = session.backdropUrl,
                episodeId = playbackId,
                unitLabel = "$unitBase · ${formatClock(posMs)} / ${formatClock(durMs)}",
                position = posMs / 1000L,
                duration = durMs / 1000L,
                percent = pct,
                updatedAt = System.currentTimeMillis()
            ),
            unitId = playbackId,
            allowAutoCleanup = allowAutoCleanup
        )
    }

    fun switchEpisode(target: EpisodeItem) {
        val fetcher = session.fetchStreamsForEpisode
        if (loadingEpisode || target.id == currentEpisode?.id) {
            activeSheet = ActivePlayerSheet.NONE
            return
        }
        activeSheet = ActivePlayerSheet.NONE
        loadingEpisode = true
        persistNow(exoPlayer.currentPosition, exoPlayer.duration, allowAutoCleanup = true)
        scope.launch {
            val localVideo = runCatching {
                container.downloadManager.resolveLocalVideo(session.mediaId, target.id)
            }.getOrNull()
            val savedState = runCatching {
                container.database.unitStateDao().getFor(session.mediaId).firstOrNull { it.unitId == target.id }
            }.getOrNull()
            val nextResumeMs = if (savedState != null && !savedState.completed) savedState.position * 1000L else 0L

            val found = if (localVideo != null) {
                val (file, subFile) = localVideo
                val sub = subFile?.let {
                    ExternalSubtitle(
                        id = "offline-sub-${target.id}",
                        url = Uri.fromFile(it).toString(),
                        language = "pt-BR",
                        label = "Legenda offline"
                    )
                }
                listOf(
                    StreamSource(
                        id = "offline-${target.id}",
                        sourceName = "Offline",
                        title = "Download local",
                        url = Uri.fromFile(file).toString(),
                        subtitles = listOfNotNull(sub)
                    )
                )
            } else {
                if (fetcher != null) runCatching { fetcher(target) }.getOrDefault(emptyList()) else emptyList()
            }
            loadingEpisode = false
            if (found.isNotEmpty()) {
                currentEpisode = target
                currentEpisodeLabel = "T${target.season} · E${target.episode.toString().padStart(2, '0')} · ${target.title}"
                allStreams = found
                resumePositionMs = nextResumeMs
                currentMs = nextResumeMs
                bufferedMs = 0L
                durationMs = 0L
                activeExternalSub = found.first().subtitles.firstOrNull { isPortugueseCode(it.language) } ?: found.first().subtitles.firstOrNull()
                autoSubCheckedForKey = null
                playbackEnded = false
                errorText = null
                currentStream = found.first()
                flashToast("T${target.season} · E${target.episode.toString().padStart(2, '0')}")
            } else {
                flashToast("Nenhuma fonte encontrada para E${target.episode}")
            }
        }
    }

    DisposableEffect(exoPlayer) {
        errorText = null
        buffering = true
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                if (!isPlaying) snapshot()
                if (!isPlaying) persistNow(exoPlayer.currentPosition, exoPlayer.duration)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
                playbackEnded = playbackState == Player.STATE_ENDED
                if (playbackState == Player.STATE_READY) {
                    errorText = null
                    playbackEnded = false
                }
                if (playbackState == Player.STATE_ENDED) {
                    hudVisible = true
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                tracksSnapshot = tracks
            }

            override fun onPlayerError(error: PlaybackException) {
                buffering = false
                val cause = generateSequence<Throwable>(error) { it.cause }
                val status = cause.filterIsInstance<androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException>()
                    .firstOrNull()?.responseCode
                val failed = currentStream
                val badContainer = error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                    error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
                if (badContainer && detectedHls.get() && !forceHls && !loadingEpisode) {
                    forceHls = true
                    errorText = null
                    return
                }
                if ((badContainer || error.errorCode in 2000..2999) && !loadingEpisode) {
                    triedUrls.add(failed.url)
                    val failedHost = failed.url.toUri().host
                    val alternate = allStreams.asSequence().filter {
                        it.sourceName == failed.sourceName && it.url !in triedUrls && it.url.startsWith("http", true)
                    }.minByOrNull { it.url.toUri().host == failedHost }
                    if (alternate != null && triedUrls.size < 4) {
                        resumePositionMs = maxOf(resumePositionMs, exoPlayer.currentPosition)
                        currentStream = alternate
                        activeExternalSub = null
                        autoSubCheckedForKey = null
                        flashToast(alternate.title)
                        return
                    }
                }
                errorText = if (status != null) "${failed.sourceName} · HTTP $status"
                    else "${failed.sourceName} · ${error.errorCodeName.removePrefix("ERROR_CODE_")}"
                hudVisible = true
            }
        }
        playing = exoPlayer.isPlaying
        exoPlayer.addListener(listener)
        onDispose {
            snapshot()
            persistNow(exoPlayer.currentPosition, exoPlayer.duration, allowAutoCleanup = true)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Pause and persist on ON_STOP (screen lock, Home button, or closing PiP window)
    val lifecycleOwner = activity as? androidx.lifecycle.LifecycleOwner
    if (lifecycleOwner != null) {
        DisposableEffect(lifecycleOwner, exoPlayer) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                    persistNow(exoPlayer.currentPosition, exoPlayer.duration)
                    exoPlayer.pause()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }

    val supportsPip = android.os.Build.VERSION.SDK_INT >= 26 && activity != null &&
        context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)
    var playerBounds by remember { mutableStateOf<android.graphics.Rect?>(null) }
    if (supportsPip && activity is androidx.activity.ComponentActivity) {
        DisposableEffect(activity) {
            val listener = androidx.core.util.Consumer<androidx.core.app.PictureInPictureModeChangedInfo> {
                inPipMode = it.isInPictureInPictureMode
                hudVisible = !it.isInPictureInPictureMode
                if (it.isInPictureInPictureMode) { menuOpen = false; activeSheet = ActivePlayerSheet.NONE }
            }
            activity.addOnPictureInPictureModeChangedListener(listener)
            onDispose {
                activity.removeOnPictureInPictureModeChangedListener(listener)
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    runCatching { activity.setPictureInPictureParams(android.app.PictureInPictureParams.Builder().setAutoEnterEnabled(false).build()) }
                }
            }
        }
        LaunchedEffect(playing, playerBounds, activeSheet, menuOpen, errorText) {
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                val params = android.app.PictureInPictureParams.Builder()
                    .setAspectRatio(android.util.Rational(16, 9))
                if (playing && activeSheet == ActivePlayerSheet.NONE && !menuOpen && errorText == null) {
                    params.setAutoEnterEnabled(true)
                } else {
                    params.setAutoEnterEnabled(false)
                }
                playerBounds?.let { params.setSourceRectHint(it) }
                runCatching { activity.setPictureInPictureParams(params.build()) }
            }
        }
    }

    TrackActiveTime("watching", playing && !buffering)
    // Periodic progress & clock sync
    LaunchedEffect(exoPlayer) {
        var tick = 0
        while (true) {
            if (!isScrubbing) {
                currentMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            }
            if (hudVisible) bufferedMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            if (tick % 5 == 0 && playing) {
                persistNow(currentMs, durationMs)
            }
            tick++
            delay(500)
        }
    }

    // Auto-hide HUD after 4 seconds while playing
    LaunchedEffect(hudVisible, playing, activeSheet, isLocked, menuOpen) {
        if (menuOpen) return@LaunchedEffect
        if (hudVisible && playing && activeSheet == ActivePlayerSheet.NONE && !isLocked && errorText == null) {
            delay(4000)
            hudVisible = false
        }
    }

    fun extractTracks(trackType: Int): List<PlayerTrackOption> {
        val result = mutableListOf<PlayerTrackOption>()
        tracksSnapshot.groups.forEachIndexed { gIdx, group ->
            if (group.type != trackType) return@forEachIndexed
            for (tIdx in 0 until group.length) {
                if (!group.isTrackSupported(tIdx)) continue
                val fmt = group.getTrackFormat(tIdx)
                val langCode = fmt.language?.takeUnless { it == "und" }
                val langDisplay = langCode?.let { Locale(it).getDisplayLanguage(Locale("pt", "BR")) }
                    ?.replaceFirstChar { it.uppercase() }
                val baseLabel = fmt.label?.takeIf { it.isNotBlank() }
                    ?: langDisplay
                    ?: if (trackType == C.TRACK_TYPE_AUDIO) "Faixa de áudio ${result.size + 1}" else "Legenda ${result.size + 1}"
                val metaParts = buildList {
                    if (langCode != null && !baseLabel.equals(langDisplay, ignoreCase = true)) {
                        add(langCode.uppercase())
                    }
                    if (trackType == C.TRACK_TYPE_AUDIO && fmt.channelCount > 0) {
                        add(if (fmt.channelCount >= 6) "5.1" else "${fmt.channelCount}.0")
                    }
                    if (fmt.bitrate > 0) {
                        add("${fmt.bitrate / 1000} kbps")
                    }
                }
                result.add(
                    PlayerTrackOption(
                        id = "$gIdx-$tIdx",
                        label = baseLabel,
                        subtitle = metaParts.joinToString(" · ").ifBlank { null },
                        group = group,
                        trackIndex = tIdx,
                        selected = group.isTrackSelected(tIdx)
                    )
                )
            }
        }
        return result
    }

    val audioTracks = remember(tracksSnapshot) { extractTracks(C.TRACK_TYPE_AUDIO) }
    val subtitleTracks = remember(tracksSnapshot) { extractTracks(C.TRACK_TYPE_TEXT) }
    val subtitlesDisabled = exoPlayer.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)

    fun switchStream(target: StreamSource) {
        if (target.url == currentStream.url) {
            activeSheet = ActivePlayerSheet.NONE
            return
        }
        resumePositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        activeExternalSub = null
        autoSubCheckedForKey = null
        triedUrls.clear()
        currentStream = target
        activeSheet = ActivePlayerSheet.NONE
        flashToast("Fonte: ${target.title}")
    }

    fun launchExternalPlayer() {
        runCatching {
            exoPlayer.pause()
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(currentStream.url.toUri(), "video/*")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Full-screen ExoPlayer Video Surface (custom Nuvio/Stremio HUD rendered on top)
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    surface.set(videoSurfaceView as? android.view.SurfaceView)
                    player = exoPlayer
                    useController = false
                    resizeMode = aspectOption.resizeMode
                    keepScreenOn = true
                }
            },
            update = { pv ->
                if (pv.player !== exoPlayer) pv.player = exoPlayer
                pv.resizeMode = aspectOption.resizeMode
            },
            modifier = Modifier.fillMaxSize().onGloballyPositioned { coordinates ->
                if (!inPipMode) {
                    val rect = coordinates.boundsInWindow()
                    if (!rect.isEmpty) {
                        val nextBounds = android.graphics.Rect(rect.left.toInt(), rect.top.toInt(), rect.right.toInt(), rect.bottom.toInt())
                        if (nextBounds != playerBounds) playerBounds = nextBounds
                    }
                }
            }
        )

        // Gesture Layer (Tap, Double-Tap Seek, Left Brightness Drag, Right Volume Drag)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLocked, exoPlayer, inPipMode) {
                    if (inPipMode) return@pointerInput
                    detectTapGestures(
                        onTap = {
                            hudVisible = !hudVisible
                        },
                        onDoubleTap = { tapOffset ->
                            if (isLocked) return@detectTapGestures
                            val half = size.width / 2f
                            if (tapOffset.x < half) {
                                exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                flashToast("« 10s")
                            } else {
                                exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L)
                                flashToast("10s »")
                            }
                        }
                    )
                }
                .pointerInput(isLocked, inPipMode) {
                    if (inPipMode) return@pointerInput
                    var dragOnLeft = true
                    var dragVolFrac = 0.5f
                    detectVerticalDragGestures(
                        onDragStart = { start ->
                            if (isLocked) return@detectVerticalDragGestures
                            dragOnLeft = start.x < size.width / 2f
                            if (dragOnLeft) {
                                val winBrightness = activity?.window?.attributes?.screenBrightness ?: -1f
                                currentBrightness = if (winBrightness in 0f..1f) winBrightness else currentBrightness
                            } else {
                                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                dragVolFrac = (curVol.toFloat() / maxVol).coerceIn(0f, 1f)
                            }
                        },
                        onDragEnd = { gestureHudLabel = null },
                        onDragCancel = { gestureHudLabel = null },
                        onVerticalDrag = { change, dragAmount ->
                            if (isLocked) return@detectVerticalDragGestures
                            change.consume()
                            val delta = -dragAmount / (size.height.toFloat().coerceAtLeast(1f) * 0.7f)
                            if (dragOnLeft) {
                                currentBrightness = (currentBrightness + delta).coerceIn(0.05f, 1f)
                                activity?.window?.let { w ->
                                    val attrs = w.attributes
                                    attrs.screenBrightness = currentBrightness
                                    w.attributes = attrs
                                }
                                gestureHudIsBrightness = true
                                gestureHudFraction = currentBrightness
                                gestureHudLabel = "${(currentBrightness * 100).roundToInt()}%"
                            } else {
                                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                dragVolFrac = (dragVolFrac + delta).coerceIn(0f, 1f)
                                val nextVol = (dragVolFrac * maxVol).roundToInt().coerceIn(0, maxVol)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                gestureHudIsBrightness = false
                                gestureHudFraction = dragVolFrac
                                gestureHudLabel = "${(dragVolFrac * 100).roundToInt()}%"
                            }
                        }
                    )
                }
        )

        // Buffering spinner
        if ((buffering || loadingEpisode) && errorText == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(42.dp),
                    color = LocalTsumugiPalette.current.accentOnDark,
                    strokeWidth = 2.5.dp
                )
                if (loadingEpisode) {
                    Text(
                        s.loadingStreams,
                        style = TsumugiType.caption,
                        color = palette.onMedia,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.scrimStrong)
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Auto "Próximo episódio" Floating Pill (appears near end of episode or on completion)
        val nearEnd by remember {
            androidx.compose.runtime.derivedStateOf {
                durationMs > 120_000L && durationMs - currentMs <= 90_000L
            }
        }
        val showNextEpPrompt = nextEpisode != null &&
            !inPipMode &&
            !isLocked &&
            errorText == null &&
            !loadingEpisode &&
            (playbackEnded || nearEnd)
        AnimatedVisibility(
            visible = showNextEpPrompt && !hudVisible && activeSheet == ActivePlayerSheet.NONE,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 20.dp, bottom = 28.dp)
        ) {
            nextEpisode?.let { ep ->
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.accent)
                        .clickable { switchEpisode(ep) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SkipNext,
                        contentDescription = null,
                        tint = palette.accentText,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "${s.playerNextEpisode} · T${ep.season}·E${ep.episode.toString().padStart(2, '0')}",
                        style = TsumugiType.subheadMedium,
                        color = palette.accentText
                    )
                }
            }
        }

        // Brightness / Volume Gesture Pill
        if (gestureHudLabel != null) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 56.dp)
                    .clip(CircleShape)
                    .background(palette.scrimStrong)
                    .border(1.dp, palette.onMedia.copy(.14f), CircleShape)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (gestureHudIsBrightness) Icons.Outlined.Brightness6 else Icons.AutoMirrored.Outlined.VolumeUp,
                    contentDescription = null,
                    tint = palette.onMedia,
                    modifier = Modifier.size(18.dp)
                )
                Box(
                    modifier = Modifier
                        .width(88.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(palette.onMedia.copy(.2f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(gestureHudFraction)
                            .fillMaxHeight()
                            .background(palette.onMedia)
                    )
                }
                Text(gestureHudLabel!!, style = TsumugiType.caption, color = palette.onMedia)
            }
        }

        // Quick Feedback Toast Pill (Double-tap seek / Aspect / Stream switch)
        AnimatedVisibility(
            visible = toastBadge != null && gestureHudLabel == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(palette.scrimStrong)
                    .border(1.dp, palette.onMedia.copy(.14f), CircleShape)
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Text(toastBadge.orEmpty(), style = TsumugiType.subheadMedium, color = palette.onMedia)
            }
        }

        // Locked Screen Floating Unlock Pill
        if (isLocked && hudVisible) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 24.dp)
                    .clip(CircleShape)
                    .background(palette.scrimStrong)
                    .border(1.dp, palette.onMedia.copy(.16f), CircleShape)
                    .clickable {
                        isLocked = false
                        hudVisible = true
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.LockOpen, "Desbloquear", tint = palette.onMedia, modifier = Modifier.size(18.dp))
                Text(s.playerUnlock, style = TsumugiType.subheadMedium, color = palette.onMedia)
            }
        }

        // Playback Error Recovery Overlay
        if (errorText != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(s.playError, style = TsumugiType.headline, color = palette.label)
                Text(
                    text = errorText!!,
                    style = TsumugiType.caption,
                    color = palette.labelSecondary,
                    textAlign = TextAlign.Center
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (allStreams.size > 1) {
                        PlayerActionPill(
                            icon = Icons.Outlined.SwapHoriz,
                            label = s.switchSource,
                            highlighted = true,
                            onClick = { activeSheet = ActivePlayerSheet.STREAMS }
                        )
                    }
                    PlayerActionPill(
                        icon = Icons.Outlined.Refresh,
                        label = s.retry,
                        onClick = {
                            resumePositionMs = maxOf(resumePositionMs, currentMs)
                            if (currentStream.playbackClient == null || currentEpisode == null ||
                                session.fetchStreamsForEpisode == null) {
                                reloadNonce++
                            } else if (!loadingEpisode) {
                                val target = currentEpisode!!
                                val failed = currentStream
                                loadingEpisode = true
                                scope.launch {
                                    try {
                                        val fresh = runCatching { session.fetchStreamsForEpisode.invoke(target) }
                                            .getOrDefault(emptyList()).filter { it.sourceName == failed.sourceName }
                                        if (target.id == currentEpisode?.id && failed == currentStream) {
                                            triedUrls.clear()
                                            if (fresh.isNotEmpty()) {
                                                allStreams = fresh + allStreams.filterNot { it.sourceName == failed.sourceName }
                                                currentStream = fresh.firstOrNull { it.title == failed.title } ?: fresh.first()
                                            }
                                            reloadNonce++
                                        }
                                    } finally { loadingEpisode = false }
                                }
                            }
                        }
                    )
                    PlayerActionPill(
                        icon = Icons.AutoMirrored.Outlined.OpenInNew,
                        label = s.externalPlayerTitle,
                        onClick = { launchExternalPlayer() }
                    )
                }
            }
        }

        // Complete Nuvio / Stremio HUD Overlay
        AnimatedVisibility(
            visible = hudVisible && !isLocked && errorText == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top Scrim + Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(listOf(palette.scrimStrong, Color.Transparent))
                        )
                        .statusBarsPadding().displayCutoutPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayerIconCircle(
                        icon = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Voltar",
                        onClick = onBack
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentEpisodeLabel ?: session.title,
                            style = TsumugiType.headline,
                            color = palette.onMedia,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    PlayerIconCircle(Icons.Outlined.Subtitles, s.playerSubtitles) {
                        activeSheet = ActivePlayerSheet.SUBTITLES
                    }
                    Spacer(Modifier.width(6.dp))
                    Box {
                        PlayerIconCircle(Icons.Outlined.MoreVert, s.settingsTitle) { menuOpen = true }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            containerColor = palette.surfaceElevated
                        ) {
                            @Composable fun option(icon: ImageVector, title: String, action: () -> Unit) {
                                DropdownMenuItem(
                                    text = { Text(title, color = palette.label, style = TsumugiType.subheadMedium) },
                                    leadingIcon = { Icon(icon, null, tint = palette.label, modifier = Modifier.size(20.dp)) },
                                    onClick = { menuOpen = false; action() }
                                )
                            }
                            if (session.episodes.size > 1 && session.fetchStreamsForEpisode != null) {
                                option(Icons.AutoMirrored.Outlined.FormatListBulleted, s.episodes) { activeSheet = ActivePlayerSheet.EPISODES }
                            }
                            option(Icons.Outlined.SwapHoriz, s.playerSources) { activeSheet = ActivePlayerSheet.STREAMS }
                            option(Icons.Outlined.Audiotrack, s.playerAudio) { activeSheet = ActivePlayerSheet.AUDIO }
                            option(Icons.Outlined.Speed, "${s.playerSpeed} · ${speed}×") { activeSheet = ActivePlayerSheet.SPEED }
                            option(Icons.Outlined.FastForward, "+85 s") {
                                exoPlayer.seekTo(exoPlayer.currentPosition + 85_000L)
                                flashToast("+85 s")
                            }
                            option(Icons.Outlined.AspectRatio, aspectOption.label) {
                                val all = VideoAspectOption.entries
                                aspectOption = all[(all.indexOf(aspectOption) + 1) % all.size]
                                flashToast(aspectOption.label)
                            }
                            option(Icons.Outlined.ScreenRotation, s.rotate) { isLandscape = !isLandscape }
                            option(Icons.Outlined.Lock, s.playerLock) { isLocked = true; hudVisible = false }
                            if (supportsPip) {
                                option(Icons.Outlined.PictureInPictureAlt, s.pip) {
                                    val params = android.app.PictureInPictureParams.Builder()
                                        .setAspectRatio(android.util.Rational(16, 9)).build()
                                    hudVisible = false
                                    if (!runCatching { activity.enterPictureInPictureMode(params) }.getOrDefault(false)) {
                                        hudVisible = true
                                        flashToast("Janela flutuante indisponível")
                                    }
                                }
                            }
                            option(Icons.AutoMirrored.Outlined.OpenInNew, s.externalPlayerTitle) { launchExternalPlayer() }
                        }
                    }
                }

                // Center Transport Controls (-10s | Play/Pause | +10s)
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(palette.badgeBg)
                            .border(1.dp, palette.onMedia.copy(.16f), CircleShape)
                            .clickable {
                                exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                flashToast("« 10s")
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Replay10, "-10s", tint = palette.onMedia, modifier = Modifier.size(26.dp))
                    }

                    Box(
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                            .clickable {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = palette.accentText,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(palette.badgeBg)
                            .border(1.dp, palette.onMedia.copy(.16f), CircleShape)
                            .clickable {
                                exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L)
                                flashToast("10s »")
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Forward10, "+10s", tint = palette.onMedia, modifier = Modifier.size(26.dp))
                    }
                }

                // One transport line, with the remaining controls in the overflow menu.
                Row(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, palette.scrimStrong)))
                        .navigationBarsPadding().displayCutoutPadding()
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(formatClock(currentMs), style = TsumugiType.caption, color = palette.onMedia, maxLines = 1)
                    // Seekbar with subtle buffered track
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (durationMs > 0L) {
                            val bufFrac = (bufferedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(palette.onMedia.copy(.13f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(bufFrac)
                                        .fillMaxHeight()
                                        .background(palette.onMedia.copy(.28f))
                                )
                            }
                        }
                        val sliderPos = if (isScrubbing) scrubFraction
                            else if (durationMs > 0L) (currentMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                        Slider(
                            value = sliderPos,
                            onValueChange = { frac ->
                                isScrubbing = true
                                scrubFraction = frac
                                if (durationMs > 0L) {
                                    currentMs = (frac * durationMs).toLong()
                                }
                            },
                            onValueChangeFinished = {
                                if (durationMs > 0L) {
                                    exoPlayer.seekTo((scrubFraction * durationMs).toLong())
                                }
                                isScrubbing = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = LocalTsumugiPalette.current.accentOnDark,
                                activeTrackColor = LocalTsumugiPalette.current.accentOnDark,
                                inactiveTrackColor = Color.Transparent
                            )
                        )
                    }

                    Text(
                        text = if (showRemaining && durationMs > 0L) "-" + formatClock((durationMs - currentMs).coerceAtLeast(0L))
                            else formatClock(durationMs),
                        style = TsumugiType.caption, color = palette.onMedia, maxLines = 1,
                        modifier = Modifier.clickable { showRemaining = !showRemaining }.padding(vertical = 12.dp)
                    )
                    if (nextEpisode != null && session.fetchStreamsForEpisode != null) {
                        PlayerIconCircle(Icons.Outlined.SkipNext, s.playerNextEpisode) { switchEpisode(nextEpisode) }
                    }
                }
            }
        }
    }

    // Bottom Sheets: Stream Switcher / Audio Tracks / Subtitles / Playback Speed
    if (activeSheet != ActivePlayerSheet.NONE) {
        ModalBottomSheet(
            onDismissRequest = { activeSheet = ActivePlayerSheet.NONE },
            containerColor = LocalTsumugiPalette.current.surface,
            contentColor = LocalTsumugiPalette.current.label
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = TsumugiSpacing.sheet, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (activeSheet) {
                    ActivePlayerSheet.STREAMS -> {
                        Text("${s.playerSources} (${allStreams.size})", style = TsumugiType.headline, color = LocalTsumugiPalette.current.label)
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().height(260.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(allStreams, key = { it.id }) { stream ->
                                val selected = stream.url == currentStream.url
                                PlayerSheetRow(
                                    title = stream.title,
                                    subtitle = listOfNotNull(stream.sourceName, stream.description).joinToString(" · "),
                                    selected = selected,
                                    onClick = { switchStream(stream) }
                                )
                            }
                        }
                    }

                    ActivePlayerSheet.AUDIO -> {
                        Text(s.playerAudio, style = TsumugiType.headline, color = LocalTsumugiPalette.current.label)
                        if (audioTracks.isEmpty()) {
                            Text(
                                "Apenas a faixa de áudio padrão está disponível neste stream.",
                                style = TsumugiType.subhead,
                                color = LocalTsumugiPalette.current.labelSecondary,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().height(220.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(audioTracks, key = { it.id }) { track ->
                                    PlayerSheetRow(
                                        title = track.label,
                                        subtitle = track.subtitle,
                                        selected = track.selected,
                                        onClick = {
                                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                                .buildUpon()
                                                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                                                .addOverride(TrackSelectionOverride(track.group.mediaTrackGroup, track.trackIndex))
                                                .build()
                                            activeSheet = ActivePlayerSheet.NONE
                                            flashToast("Áudio: ${track.label}")
                                        }
                                    )
                                }
                            }
                        }
                    }

                    ActivePlayerSheet.SUBTITLES -> {
                        Text(s.playerSubtitles, style = TsumugiType.headline, color = LocalTsumugiPalette.current.label)
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().height(290.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                PlayerSheetRow(
                                    title = s.playerSubtitlesOff,
                                    subtitle = "Sem legendas na tela",
                                    selected = activeExternalSub == null && (subtitlesDisabled || subtitleTracks.none { it.selected }),
                                    onClick = {
                                        if (activeExternalSub != null) {
                                            resumePositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                            activeExternalSub = null
                                        }
                                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                            .buildUpon()
                                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                            .build()
                                        activeSheet = ActivePlayerSheet.NONE
                                        flashToast("Legendas desativadas")
                                    }
                                )
                            }
                            if (externalSubtitles.isNotEmpty()) {
                                item {
                                    Text(
                                        "EXTRAS / ADDONS (PT-BR PRIORITÁRIO)",
                                        style = TsumugiType.micro,
                                        color = LocalTsumugiPalette.current.accent,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                    )
                                }
                                items(externalSubtitles, key = { it.id }) { sub ->
                                    val isSelected = activeExternalSub?.url == sub.url
                                    PlayerSheetRow(
                                        title = sub.label,
                                        subtitle = sub.language.uppercase(Locale.ROOT),
                                        selected = isSelected,
                                        onClick = {
                                            resumePositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                            activeExternalSub = sub
                                            activeSheet = ActivePlayerSheet.NONE
                                            flashToast("Legenda: ${sub.label}")
                                        }
                                    )
                                }
                            }
                            if (subtitleTracks.isNotEmpty()) {
                                item {
                                    Text(
                                        "EMBUTIDAS NO VÍDEO",
                                        style = TsumugiType.micro,
                                        color = LocalTsumugiPalette.current.labelSecondary,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                    )
                                }
                                items(subtitleTracks, key = { it.id }) { track ->
                                    PlayerSheetRow(
                                        title = track.label,
                                        subtitle = track.subtitle,
                                        selected = activeExternalSub == null && !subtitlesDisabled && track.selected,
                                        onClick = {
                                            if (activeExternalSub != null) {
                                                resumePositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                                activeExternalSub = null
                                            }
                                            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                                .buildUpon()
                                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                                .addOverride(TrackSelectionOverride(track.group.mediaTrackGroup, track.trackIndex))
                                                .build()
                                            activeSheet = ActivePlayerSheet.NONE
                                            flashToast("Legenda: ${track.label}")
                                        }
                                    )
                                }
                            } else if (externalSubtitles.isEmpty()) {
                                item {
                                    Text(
                                        "Nenhuma legenda detectada. Instale um addon de legendas (ex: OpenSubtitles) em Ajustes → Fontes.",
                                        style = TsumugiType.caption,
                                        color = LocalTsumugiPalette.current.labelSecondary,
                                        modifier = Modifier.padding(top = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    ActivePlayerSheet.EPISODES -> {
                        Text("${s.episodes} (${session.episodes.size})", style = TsumugiType.headline, color = LocalTsumugiPalette.current.label)
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().height(290.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(session.episodes, key = { it.id }) { ep ->
                                val isCurrent = ep.id == currentEpisode?.id
                                val code = "T${ep.season} · E${ep.episode.toString().padStart(2, '0')}"
                                PlayerSheetRow(
                                    title = "$code · ${ep.title}",
                                    subtitle = ep.overview,
                                    selected = isCurrent,
                                    onClick = { switchEpisode(ep) }
                                )
                            }
                        }
                    }

                    ActivePlayerSheet.SPEED -> {
                        Text(s.playerSpeed, style = TsumugiType.headline, color = LocalTsumugiPalette.current.label)
                        val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            speeds.forEach { s ->
                                val active = speed == s
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (active) LocalTsumugiPalette.current.accent else LocalTsumugiPalette.current.surfaceElevated)
                                        .border(1.dp, LocalTsumugiPalette.current.border, CircleShape)
                                        .clickable {
                                            speed = s
                                            exoPlayer.playbackParameters = PlaybackParameters(s)
                                            activeSheet = ActivePlayerSheet.NONE
                                            flashToast("Velocidade: ${s}x")
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "${s}x",
                                        style = TsumugiType.subheadMedium,
                                        color = if (active) LocalTsumugiPalette.current.accentText else LocalTsumugiPalette.current.label
                                    )
                                }
                            }
                        }
                    }

                    ActivePlayerSheet.NONE -> {}
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun PlayerIconCircle(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(palette.badgeBg)
            .border(0.5.dp, palette.onMedia.copy(.15f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = palette.onMedia, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun PlayerActionPill(
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (highlighted) LocalTsumugiPalette.current.accent else palette.badgeBg)
            .border(1.dp, if (highlighted) LocalTsumugiPalette.current.accent else palette.onMedia.copy(.14f), CircleShape)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlighted) LocalTsumugiPalette.current.accentText else palette.onMedia,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = TsumugiType.caption,
            color = if (highlighted) LocalTsumugiPalette.current.accentText else palette.onMedia
        )
    }
}

@Composable
private fun PlayerSheetRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) LocalTsumugiPalette.current.accentSoft else LocalTsumugiPalette.current.surfaceElevated)
            .border(1.dp, if (selected) LocalTsumugiPalette.current.accent.copy(alpha = 0.40f) else LocalTsumugiPalette.current.border, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = TsumugiType.bodyMedium, color = LocalTsumugiPalette.current.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = TsumugiType.caption, color = LocalTsumugiPalette.current.labelSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (selected) {
            Icon(Icons.Outlined.Check, null, tint = LocalTsumugiPalette.current.accent, modifier = Modifier.size(18.dp))
        }
    }
}
