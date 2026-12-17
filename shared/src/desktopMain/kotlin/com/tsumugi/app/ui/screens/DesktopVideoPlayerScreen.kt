package com.tsumugi.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.local.ProgressEntity
import com.tsumugi.app.data.model.EpisodeItem
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.model.StreamSource
import com.tsumugi.app.platform.LocalAppContext
import com.tsumugi.app.platform.platformOpenExternalVideo
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image as SkiaImage
import org.jetbrains.skia.ImageInfo
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import uk.co.caprica.vlcj.player.embedded.videosurface.CallbackVideoSurface
import uk.co.caprica.vlcj.player.embedded.videosurface.VideoSurfaceAdapters
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormat
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormatCallbackAdapter
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.RenderCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.format.RV32BufferFormat
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicReference

private enum class DesktopPlayerSheet { NONE, STREAMS, EPISODES, AUDIO, SUBTITLES, SPEED }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesktopVideoPlayerScreen(
    container: TsumugiContainer,
    onBack: () -> Unit
) {
    val session = container.videoSession
    if (session == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val context = LocalAppContext.current
    val palette = LocalTsumugiPalette.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }

    var activeStream by remember { mutableStateOf(session.stream) }
    var availableStreams by remember { mutableStateOf(session.allStreams.ifEmpty { listOf(session.stream) }) }
    var activeEpisode by remember { mutableStateOf(session.currentEpisode) }
    var episodeLabel by remember { mutableStateOf(session.episodeLabel) }
    var episodeId by remember { mutableStateOf(session.episodeId) }

    var vlcAvailable by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember { mutableLongStateOf(session.startPositionMs) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var volume by remember { mutableIntStateOf(100) }
    var muted by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var showControls by remember { mutableStateOf(true) }
    var activeSheet by remember { mutableStateOf(DesktopPlayerSheet.NONE) }
    var frameBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    val playerRef = remember { AtomicReference<EmbeddedMediaPlayer?>(null) }
    val factoryRef = remember { AtomicReference<MediaPlayerFactory?>(null) }

    fun persistProgress(pos: Long = positionMs, dur: Long = durationMs) {
        if (dur <= 0L) return
        val pct = ((pos.toDouble() / dur.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        container.saveProgress(
            entry = ProgressEntity(
                mediaId = session.mediaId,
                mediaType = MediaType.VIDEO,
                title = session.title,
                subtitle = session.subtitle,
                coverUrl = session.coverUrl,
                backdropUrl = session.backdropUrl,
                unitLabel = episodeLabel ?: "Filme",
                position = pos,
                duration = dur,
                percent = pct,
                episodeId = episodeId,
                updatedAt = System.currentTimeMillis()
            ),
            unitId = episodeId,
            completed = pct >= 90,
            allowAutoCleanup = pct >= 92
        )
    }

    fun buildVlcOptions(stream: StreamSource): Array<String> {
        val opts = mutableListOf<String>()
        stream.headers.forEach { (k, v) ->
            when (k.lowercase()) {
                "user-agent" -> opts += ":http-user-agent=$v"
                "referer", "referrer" -> opts += ":http-referrer=$v"
            }
        }
        stream.subtitles.firstOrNull()?.url?.let { subUrl ->
            opts += ":input-slave=$subUrl"
        }
        return opts.toTypedArray()
    }

    fun playStream(stream: StreamSource, startMs: Long = 0L) {
        val mp = playerRef.get() ?: return
        isBuffering = true
        errorMessage = null
        val opts = buildVlcOptions(stream)
        mp.media().play(stream.url, *opts)
        if (startMs > 2_000L) {
            scope.launch {
                delay(700)
                runCatching { mp.controls().setTime(startMs) }
            }
        }
    }

    DisposableEffect(Unit) {
        val foundVlc = runCatching {
            val bundledDir = File("vlc").takeIf { it.isDirectory }
                ?: File(System.getProperty("user.dir"), "vlc").takeIf { it.isDirectory }
            if (bundledDir != null) {
                com.sun.jna.NativeLibrary.addSearchPath("libvlc", bundledDir.absolutePath)
                com.sun.jna.NativeLibrary.addSearchPath("vlc", bundledDir.absolutePath)
            }
            NativeDiscovery().discover() || bundledDir != null
        }.getOrDefault(false)

        if (!foundVlc) {
            vlcAvailable = false
            isBuffering = false
            onDispose { }
        } else {
            val initResult = runCatching {
                val factory = MediaPlayerFactory("--no-video-title-show", "--quiet")
                val mp = factory.mediaPlayers().newEmbeddedMediaPlayer()
                var pixelBuffer = ByteArray(0)
                val surface = CallbackVideoSurface(
                    object : BufferFormatCallbackAdapter() {
                        override fun getBufferFormat(sourceWidth: Int, sourceHeight: Int): BufferFormat =
                            RV32BufferFormat(sourceWidth, sourceHeight)
                    },
                    object : RenderCallback {
                        override fun lock(mediaPlayer: MediaPlayer) {}
                        override fun display(
                            mediaPlayer: MediaPlayer,
                            nativeBuffers: Array<ByteBuffer>,
                            bufferFormat: BufferFormat,
                            displayWidth: Int,
                            displayHeight: Int
                        ) {
                            val w = bufferFormat.width
                            val h = bufferFormat.height
                            if (w <= 0 || h <= 0) return
                            val buf: ByteBuffer = nativeBuffers[0]
                            val needed = w * h * 4
                            if (pixelBuffer.size != needed) pixelBuffer = ByteArray(needed)
                            buf.rewind()
                            buf.get(pixelBuffer, 0, needed)
                            val skia = SkiaImage.makeRaster(
                                ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.OPAQUE),
                                pixelBuffer,
                                w * 4
                            )
                            frameBitmap = skia.toComposeImageBitmap()
                        }
                        override fun unlock(mediaPlayer: MediaPlayer) {}
                    },
                    true,
                    VideoSurfaceAdapters.getVideoSurfaceAdapter()
                )
                mp.videoSurface().set(surface)
                mp.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
                    override fun playing(mediaPlayer: MediaPlayer) {
                        isPlaying = true
                        isBuffering = false
                    }
                    override fun paused(mediaPlayer: MediaPlayer) {
                        isPlaying = false
                    }
                    override fun buffering(mediaPlayer: MediaPlayer, newCache: Float) {
                        isBuffering = newCache < 99f
                    }
                    override fun timeChanged(mediaPlayer: MediaPlayer, newTime: Long) {
                        positionMs = newTime
                    }
                    override fun lengthChanged(mediaPlayer: MediaPlayer, newLength: Long) {
                        if (newLength > 0L) durationMs = newLength
                    }
                    override fun error(mediaPlayer: MediaPlayer) {
                        isBuffering = false
                        errorMessage = "Falha ao reproduzir esta fonte no VLC integrado."
                    }
                    override fun finished(mediaPlayer: MediaPlayer) {
                        isPlaying = false
                        persistProgress(durationMs, durationMs)
                    }
                })
                factoryRef.set(factory)
                playerRef.set(mp)
                playStream(activeStream, session.startPositionMs)
            }
            if (initResult.isFailure) {
                vlcAvailable = false
                isBuffering = false
                errorMessage = initResult.exceptionOrNull()?.message
            }
            onDispose {
                persistProgress()
                runCatching { playerRef.getAndSet(null)?.let { it.controls().stop(); it.release() } }
                runCatching { factoryRef.getAndSet(null)?.release() }
            }
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
        while (true) {
            delay(10_000L)
            if (isPlaying && durationMs > 0L) persistProgress()
        }
    }

    LaunchedEffect(showControls, isPlaying, activeSheet) {
        if (showControls && isPlaying && activeSheet == DesktopPlayerSheet.NONE) {
            delay(3_500L)
            showControls = false
        }
    }

    fun switchToEpisode(ep: EpisodeItem) {
        persistProgress()
        val fetcher = session.fetchStreamsForEpisode ?: return
        activeEpisode = ep
        episodeId = ep.id
        episodeLabel = "T${ep.season} · E${ep.episode.toString().padStart(2, '0')} · ${ep.title}"
        isBuffering = true
        activeSheet = DesktopPlayerSheet.NONE
        scope.launch {
            val found = runCatching { fetcher(ep) }.getOrDefault(emptyList())
            if (found.isNotEmpty()) {
                availableStreams = found
                activeStream = found.first()
                playStream(activeStream, 0L)
            } else {
                isBuffering = false
                errorMessage = "Nenhuma fonte encontrada para ${ep.title}."
            }
        }
    }

    val nextEpisode: EpisodeItem? = remember(activeEpisode, session.episodes) {
        val cur = activeEpisode ?: return@remember null
        val idx = session.episodes.indexOfFirst { it.id == cur.id }
        if (idx >= 0 && idx + 1 < session.episodes.size) session.episodes[idx + 1] else null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val mp = playerRef.get()
                when (ev.key) {
                    Key.Spacebar -> {
                        if (mp != null) {
                            if (isPlaying) mp.controls().pause() else mp.controls().play()
                            showControls = true
                        }
                        true
                    }
                    Key.DirectionLeft -> {
                        mp?.controls()?.skipTime(-10_000L)
                        showControls = true
                        true
                    }
                    Key.DirectionRight -> {
                        mp?.controls()?.skipTime(10_000L)
                        showControls = true
                        true
                    }
                    Key.DirectionUp -> {
                        volume = (volume + 10).coerceAtMost(100)
                        mp?.audio()?.setVolume(volume)
                        showControls = true
                        true
                    }
                    Key.DirectionDown -> {
                        volume = (volume - 10).coerceAtLeast(0)
                        mp?.audio()?.setVolume(volume)
                        showControls = true
                        true
                    }
                    Key.M -> {
                        muted = !muted
                        mp?.audio()?.setMute(muted)
                        showControls = true
                        true
                    }
                    Key.Escape -> {
                        if (activeSheet != DesktopPlayerSheet.NONE) {
                            activeSheet = DesktopPlayerSheet.NONE
                        } else {
                            persistProgress()
                            onBack()
                        }
                        true
                    }
                    else -> false
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { showControls = !showControls },
                    onDoubleTap = {
                        playerRef.get()?.let { mp ->
                            if (isPlaying) mp.controls().pause() else mp.controls().play()
                        }
                    }
                )
            }
    ) {
        if (!vlcAvailable) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Player integrado (libvlc) não encontrado", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Instale o VLC (64-bit) neste PC para reprodução integrada no Tsumugi, ou abra este vídeo agora em um player externo (mpv / VLC / navegador).",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 14.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = {
                        platformOpenExternalVideo(context, activeStream.url, session.title, activeStream.headers)
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Abrir no player externo")
                    }
                    OutlinedButton(onClick = onBack) {
                        Text("Voltar", color = Color.White)
                    }
                }
            }
        } else {
            val bmp = frameBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (isBuffering) {
                CircularProgressIndicator(
                    color = palette.accent,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            if (errorMessage != null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black.copy(alpha = 0.85f))
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(errorMessage.orEmpty(), color = Color.White, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { playStream(activeStream, positionMs) }) { Text("Tentar novamente") }
                        OutlinedButton(onClick = {
                            platformOpenExternalVideo(context, activeStream.url, session.title, activeStream.headers)
                        }) { Text("Abrir externo", color = Color.White) }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showControls || !vlcAvailable,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(Modifier.fillMaxSize()) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.82f), Color.Transparent)))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { persistProgress(); onBack() }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Voltar", tint = Color.White)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(session.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        episodeLabel?.let {
                            Text(it, color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (availableStreams.size > 1) {
                        IconButton(onClick = { activeSheet = DesktopPlayerSheet.STREAMS }) {
                            Icon(Icons.Outlined.SwapHoriz, "Fontes", tint = Color.White)
                        }
                    }
                    if (session.episodes.size > 1) {
                        IconButton(onClick = { activeSheet = DesktopPlayerSheet.EPISODES }) {
                            Icon(Icons.AutoMirrored.Outlined.FormatListBulleted, "Episódios", tint = Color.White)
                        }
                    }
                    IconButton(onClick = { activeSheet = DesktopPlayerSheet.AUDIO }) {
                        Icon(Icons.Outlined.Audiotrack, "Áudio", tint = Color.White)
                    }
                    IconButton(onClick = { activeSheet = DesktopPlayerSheet.SUBTITLES }) {
                        Icon(Icons.Outlined.Subtitles, "Legendas", tint = Color.White)
                    }
                    IconButton(onClick = { activeSheet = DesktopPlayerSheet.SPEED }) {
                        Icon(Icons.Outlined.Speed, "Velocidade", tint = Color.White)
                    }
                    IconButton(onClick = {
                        platformOpenExternalVideo(context, activeStream.url, session.title, activeStream.headers)
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, "Abrir externo", tint = Color.White)
                    }
                }

                // Bottom controls
                if (vlcAvailable) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))))
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        val sliderMax = durationMs.coerceAtLeast(1L).toFloat()
                        Slider(
                            value = positionMs.coerceIn(0L, durationMs.coerceAtLeast(1L)).toFloat(),
                            onValueChange = { v ->
                                positionMs = v.toLong()
                                playerRef.get()?.controls()?.setTime(positionMs)
                            },
                            valueRange = 0f..sliderMax,
                            colors = SliderDefaults.colors(
                                thumbColor = palette.accent,
                                activeTrackColor = palette.accent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${formatDesktopTime(positionMs)} / ${formatDesktopTime(durationMs)}",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = { playerRef.get()?.controls()?.skipTime(-10_000L) }) {
                                Icon(Icons.Outlined.Replay10, "-10s", tint = Color.White)
                            }
                            IconButton(
                                onClick = {
                                    playerRef.get()?.let { mp ->
                                        if (isPlaying) mp.controls().pause() else mp.controls().play()
                                    }
                                },
                                modifier = Modifier.size(44.dp).clip(CircleShape).background(palette.accent)
                            ) {
                                Icon(
                                    if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                    "Play/Pause",
                                    tint = Color.Black
                                )
                            }
                            IconButton(onClick = { playerRef.get()?.controls()?.skipTime(10_000L) }) {
                                Icon(Icons.Outlined.Forward10, "+10s", tint = Color.White)
                            }
                            if (nextEpisode != null) {
                                IconButton(onClick = { switchToEpisode(nextEpisode) }) {
                                    Icon(Icons.Outlined.SkipNext, "Próximo episódio", tint = Color.White)
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = {
                                muted = !muted
                                playerRef.get()?.audio()?.setMute(muted)
                            }) {
                                Icon(
                                    if (muted || volume == 0) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                                    "Volume",
                                    tint = Color.White
                                )
                            }
                            Slider(
                                value = if (muted) 0f else volume.toFloat(),
                                onValueChange = {
                                    muted = false
                                    volume = it.toInt()
                                    playerRef.get()?.audio()?.setMute(false)
                                    playerRef.get()?.audio()?.setVolume(volume)
                                },
                                valueRange = 0f..100f,
                                modifier = Modifier.width(100.dp),
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White)
                            )
                        }
                    }
                }
            }
        }
    }

    if (activeSheet != DesktopPlayerSheet.NONE) {
        ModalBottomSheet(
            onDismissRequest = { activeSheet = DesktopPlayerSheet.NONE },
            containerColor = palette.surface
        ) {
            when (activeSheet) {
                DesktopPlayerSheet.STREAMS -> {
                    Column(Modifier.padding(16.dp)) {
                        Text("Fontes disponíveis", color = palette.label, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Spacer(Modifier.height(10.dp))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(availableStreams) { st ->
                                val selected = st.id == activeStream.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            activeStream = st
                                            activeSheet = DesktopPlayerSheet.NONE
                                            playStream(st, positionMs)
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(st.title, color = palette.label, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        st.description?.let { Text(it, color = palette.labelSecondary, fontSize = 12.sp) }
                                    }
                                    if (selected) Icon(Icons.Outlined.Check, null, tint = palette.accent)
                                }
                            }
                        }
                    }
                }
                DesktopPlayerSheet.EPISODES -> {
                    Column(Modifier.padding(16.dp)) {
                        Text("Episódios", color = palette.label, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Spacer(Modifier.height(10.dp))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(session.episodes) { ep ->
                                val selected = ep.id == activeEpisode?.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { switchToEpisode(ep) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "T${ep.season} · E${ep.episode.toString().padStart(2, '0')} · ${ep.title}",
                                        color = if (selected) palette.accent else palette.label,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (selected) Icon(Icons.Outlined.Check, null, tint = palette.accent)
                                }
                            }
                        }
                    }
                }
                DesktopPlayerSheet.AUDIO -> {
                    val tracks = remember(activeSheet) {
                        runCatching { playerRef.get()?.audio()?.trackDescriptions().orEmpty() }.getOrDefault(emptyList())
                    }
                    val currentId = remember(activeSheet) { runCatching { playerRef.get()?.audio()?.track() ?: -1 }.getOrDefault(-1) }
                    Column(Modifier.padding(16.dp)) {
                        Text("Faixas de áudio", color = palette.label, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Spacer(Modifier.height(10.dp))
                        tracks.forEach { t ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    playerRef.get()?.audio()?.setTrack(t.id())
                                    activeSheet = DesktopPlayerSheet.NONE
                                }.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(t.description() ?: "Faixa ${t.id()}", color = palette.label, modifier = Modifier.weight(1f))
                                if (t.id() == currentId) Icon(Icons.Outlined.Check, null, tint = palette.accent)
                            }
                        }
                    }
                }
                DesktopPlayerSheet.SUBTITLES -> {
                    val tracks = remember(activeSheet) {
                        runCatching { playerRef.get()?.subpictures()?.trackDescriptions().orEmpty() }.getOrDefault(emptyList())
                    }
                    val currentId = remember(activeSheet) { runCatching { playerRef.get()?.subpictures()?.track() ?: -1 }.getOrDefault(-1) }
                    Column(Modifier.padding(16.dp)) {
                        Text("Legendas", color = palette.label, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Spacer(Modifier.height(10.dp))
                        tracks.forEach { t ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    playerRef.get()?.subpictures()?.setTrack(t.id())
                                    activeSheet = DesktopPlayerSheet.NONE
                                }.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(t.description() ?: "Legenda ${t.id()}", color = palette.label, modifier = Modifier.weight(1f))
                                if (t.id() == currentId) Icon(Icons.Outlined.Check, null, tint = palette.accent)
                            }
                        }
                    }
                }
                DesktopPlayerSheet.SPEED -> {
                    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
                    Column(Modifier.padding(16.dp)) {
                        Text("Velocidade", color = palette.label, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Spacer(Modifier.height(10.dp))
                        speeds.forEach { sp ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    speed = sp
                                    playerRef.get()?.controls()?.setRate(sp)
                                    activeSheet = DesktopPlayerSheet.NONE
                                }.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${sp}x", color = palette.label, modifier = Modifier.weight(1f))
                                if (speed == sp) Icon(Icons.Outlined.Check, null, tint = palette.accent)
                            }
                        }
                    }
                }
                DesktopPlayerSheet.NONE -> {}
            }
        }
    }
}

private fun formatDesktopTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
