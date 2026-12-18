package com.tsumugi.app.ui.screens

import com.tsumugi.app.ui.theme.tsumugiSwitchColors
import com.tsumugi.app.ui.theme.TsumugiSpacing
import androidx.core.net.toUri
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import com.tsumugi.app.platform.LocalAppContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.compose.SubcomposeAsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import com.tsumugi.app.platform.PlatformReaderWindowEffects
import com.tsumugi.app.platform.platformOpenInputStream
import com.tsumugi.app.platform.platformSaveImageBytesToGallery
import kotlinx.coroutines.ensureActive
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.local.ProgressEntity
import com.tsumugi.app.data.model.MangaChapter
import com.tsumugi.app.data.model.MangaOrientation
import com.tsumugi.app.data.model.MangaPage
import com.tsumugi.app.data.model.MangaReaderBg
import com.tsumugi.app.data.model.MangaReadingMode
import com.tsumugi.app.data.model.MangaScaleType
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.model.ReadingSubtype
import com.tsumugi.app.ui.components.QuietEmptyState
import com.tsumugi.app.ui.theme.TsumugiRadius
import com.tsumugi.app.ui.theme.TsumugiType
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.LocalTsumugiStrings

// A scrolling list has no height constraint. Bound decoding while keeping the original aspect ratio.
private fun readerImageRequest(
    platformContext: PlatformContext, page: MangaPage, attempt: Int = 0, stripWidth: Int? = null,
    lowMemory: Boolean = false
): ImageRequest = ImageRequest.Builder(platformContext)
    .data(page.url)
    .apply {
        if (page.headers.isNotEmpty()) {
            httpHeaders(NetworkHeaders.Builder().apply {
                page.headers.forEach { (k, v) -> set(k, v) }
            }.build())
        }
        if (stripWidth != null) {
            val pixelBudget = if (lowMemory) 6_000_000 else 10_000_000
            size(stripWidth, minOf(12_000, pixelBudget / stripWidth))
            scale(Scale.FIT)
            precision(Precision.EXACT)
            crossfade(false)
            extras[coil3.Extras.Key<Int>(0)] = stripWidth
        }
        if (attempt > 0) {
            diskCachePolicy(CachePolicy.WRITE_ONLY)
            memoryCacheKey("${page.url}#attempt=$attempt")
        }
    }
    .listener(onError = { _, result ->
        android.util.Log.w("TsumugiReader", "Page " + page.index + ": " + result.throwable.javaClass.simpleName)
    })
    .build()

/**
 * Groups pages into 1-page slides or 2-page spreads (optionally keeping page 1 solo as cover).
 */
private fun buildSpreads(
    pages: List<MangaPage>,
    doublePage: Boolean,
    shiftCover: Boolean
): List<List<MangaPage>> {
    if (pages.isEmpty()) return emptyList()
    if (!doublePage) return pages.map { listOf(it) }
    val out = mutableListOf<List<MangaPage>>()
    var i = 0
    if (shiftCover && pages.isNotEmpty()) {
        out.add(listOf(pages[0]))
        i = 1
    }
    while (i < pages.size) {
        if (i + 1 < pages.size) {
            out.add(listOf(pages[i], pages[i + 1]))
            i += 2
        } else {
            out.add(listOf(pages[i]))
            i += 1
        }
    }
    return out
}

private suspend fun loadPageBitmap(
    context: Context,
    container: TsumugiContainer,
    page: MangaPage
): Bitmap? = withContext(Dispatchers.IO) {
    val uri = page.url.toUri()
    when (uri.scheme?.lowercase()) {
        "file" -> uri.path?.let { BitmapFactory.decodeFile(it) }
        "content" -> platformOpenInputStream(context, page.url)?.use { BitmapFactory.decodeStream(it) }
        "http", "https" -> {
            val req = Request.Builder().url(page.url).apply {
                page.headers.forEach { (k, v) -> header(k, v) }
            }.build()
            container.externalRepoEngine.createImageCall(req, container.http).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                val bytes = res.body.bytes()
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        }
        else -> null
    }
}

private suspend fun saveMangaPagesToGallery(
    context: Context,
    container: TsumugiContainer,
    mangaTitle: String,
    chapterLabel: String,
    pagesToSave: List<MangaPage>
): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        if (pagesToSave.isEmpty()) error("Nenhuma página selecionada.")
        val bitmaps = pagesToSave.mapNotNull { loadPageBitmap(context, container, it) }
        if (bitmaps.size != pagesToSave.size) error("Não foi possível baixar a imagem da página.")

        val toRecycle = mutableSetOf<Bitmap>()
        bitmaps.forEach { toRecycle.add(it) }
        val finalBitmap: Bitmap = if (bitmaps.size >= 2) {
            val leftRaw = bitmaps[0]
            val rightRaw = bitmaps[1]
            val targetH = maxOf(leftRaw.height, rightRaw.height)
            val leftW = (leftRaw.width * (targetH.toFloat() / leftRaw.height.coerceAtLeast(1))).roundToInt()
            val rightW = (rightRaw.width * (targetH.toFloat() / rightRaw.height.coerceAtLeast(1))).roundToInt()
            val leftScaled = if (leftRaw.height == targetH) leftRaw else Bitmap.createScaledBitmap(leftRaw, leftW, targetH, true).also { toRecycle.add(it) }
            val rightScaled = if (rightRaw.height == targetH) rightRaw else Bitmap.createScaledBitmap(rightRaw, rightW, targetH, true).also { toRecycle.add(it) }
            val combined = Bitmap.createBitmap(leftScaled.width + rightScaled.width, targetH, Bitmap.Config.ARGB_8888).also { toRecycle.add(it) }
            val canvas = Canvas(combined)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(leftScaled, 0f, 0f, paint)
            canvas.drawBitmap(rightScaled, leftScaled.width.toFloat(), 0f, paint)
            combined
        } else {
            bitmaps.first()
        }

        val safeFolder = mangaTitle.replace(Regex("[^a-zA-Z0-9._\\- ]"), "").trim().ifBlank { "Tsumugi" }.take(40)
        val safeChap = chapterLabel.replace(Regex("[^a-zA-Z0-9._\\-]"), "_").take(24)
        val pagePart = pagesToSave.joinToString("-") { "p${it.index + 1}" }
        val fileName = "${safeFolder}_${safeChap}_${pagePart}_${System.currentTimeMillis() % 10000}.png"

        try {
            val out = ByteArrayOutputStream()
            check(finalBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "Falha ao salvar imagem." }
            check(platformSaveImageBytesToGallery(context, "Tsumugi/$safeFolder", fileName, out.toByteArray())) {
                "Não foi possível gravar na galeria."
            }
        } finally {
            toRecycle.forEach { if (!it.isRecycled) it.recycle() }
        }

        if (pagesToSave.size >= 2) "Página dupla salva na galeria!" else "Página salva na galeria!"
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MangaReaderScreen(
    container: TsumugiContainer,
    onBack: () -> Unit
) {
    val context = LocalAppContext.current
    val platformContext = LocalPlatformContext.current
    val s = LocalTsumugiStrings.current
    val scope = rememberCoroutineScope()
    val settings by container.settingsStore.settings.collectAsState()
    val session = container.mangaSession

    if (session == null) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color(0xFF050506)),
            contentAlignment = Alignment.Center
        ) {
            QuietEmptyState(
                icon = Icons.Outlined.AutoStories,
                title = s.readerNoChapter,
                message = "Escolha um capítulo nos detalhes ou importe um arquivo .cbz.",
                actionLabel = s.back,
                onAction = onBack
            )
        }
        return
    }

    var chapter by remember { mutableStateOf(session.chapter) }
    var openChapterAtEnd by remember { mutableStateOf(false) }
    var initialResumeApplied by remember { mutableStateOf(false) }
    var pages by remember(chapter.id) { mutableStateOf<List<MangaPage>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    TrackActiveTime("reading", !loading && pages.isNotEmpty())
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var pageIndex by remember { mutableIntStateOf(session.startPageIndex) }
    var hudVisible by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showChaptersSheet by remember { mutableStateOf(false) }
    var saveTargets by remember { mutableStateOf<List<MangaPage>?>(null) }
    var savingImage by remember { mutableStateOf(false) }
    var toastMsg by remember { mutableStateOf<String?>(null) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    fun flashToast(msg: String) {
        toastMsg = msg
        scope.launch {
            delay(2000)
            if (toastMsg == msg) toastMsg = null
        }
    }

    fun triggerSavePages(targets: List<MangaPage>) {
        if (savingImage || targets.isEmpty()) return
        savingImage = true
        saveTargets = null
        val chLabel = chapter.chapterNumber?.let { "Cap_$it" } ?: chapter.title
        scope.launch {
            val res = saveMangaPagesToGallery(context, container, session.title, chLabel, targets)
            savingImage = false
            res.onSuccess { flashToast(it) }
                .onFailure { flashToast("Erro ao salvar: ${it.message ?: "falha"}") }
        }
    }

    val safeBars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val topBars = safeBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
    val bottomBars = safeBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
    val windowSize = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val windowHeightDp = with(density) { windowSize.height.toDp() }
    val windowWidthDp = with(density) { windowSize.width.toDp() }
    // Limit only the content so the sheet keeps its bottom anchor. Reserve the drag handle and top gap.
    val sheetLimit = windowHeightDp - with(density) { safeBars.getTop(density).toDp() } - 64.dp
    val readerSheet = Modifier.heightIn(max = sheetLimit.coerceAtLeast(1.dp))
    val mode = settings.defaultMangaMode
    val scaleType = settings.mangaScaleType
    val isPagedMode = mode == MangaReadingMode.RTL || mode == MangaReadingMode.LTR
    val doublePageActive = isPagedMode && settings.mangaDoublePage
    val sideMarginDp = windowWidthDp * (settings.mangaSidePadding.coerceIn(0, 30) / 100f)
    val stripWidth = with(density) { (windowWidthDp - sideMarginDp * 2).roundToPx() }.coerceIn(1, 1600)
    val grayscaleFilter = remember(settings.mangaGrayscale) {
        if (settings.mangaGrayscale) {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
        } else null
    }

    val readerBg = when (settings.mangaReaderBg) {
        MangaReaderBg.BLACK -> Color(0xFF050506)
        MangaReaderBg.DARK_GRAY -> Color(0xFF1A1817)
        MangaReaderBg.WHITE -> Color(0xFFF6F3EE)
    }
    val isLightCanvas = settings.mangaReaderBg == MangaReaderBg.WHITE

    val spreads = remember(pages, doublePageActive, settings.mangaDoublePageShift) {
        buildSpreads(pages, doublePageActive, settings.mangaDoublePageShift)
    }

    val currentChIdx = session.chapters.indexOfFirst { it.id == chapter.id }
    val hasPrev = currentChIdx > 0
    val hasNext = currentChIdx >= 0 && currentChIdx < session.chapters.lastIndex
    val prevChapter = if (hasPrev) session.chapters[currentChIdx - 1] else null
    val nextChapter = if (hasNext) session.chapters[currentChIdx + 1] else null

    val showSystemBars = hudVisible || showSettingsSheet || showChaptersSheet || saveTargets != null
    PlatformReaderWindowEffects(
        keepScreenOn = settings.mangaKeepScreenOn,
        orientation = settings.mangaOrientation,
        customBrightness = settings.mangaCustomBrightness,
        brightnessLevel = settings.mangaBrightnessLevel,
        immersive = !showSystemBars
    )

    // Load chapter pages
    LaunchedEffect(chapter.id, reloadNonce) {
        loading = true
        errorMsg = null
        pages = emptyList()
        val requested = chapter
        runCatching { session.loadPages(requested) }
            .also { kotlinx.coroutines.currentCoroutineContext().ensureActive() }
            .onSuccess { loaded ->
                if (loaded.isEmpty()) errorMsg = s.noPages
                // Some sources skip unavailable URLs or number pages starting at one.
                pages = loaded.mapIndexed { i, p -> if (p.index == i) p else p.copy(index = i) }
                pageIndex = when {
                    openChapterAtEnd -> (loaded.size - 1).coerceAtLeast(0)
                    !initialResumeApplied && chapter.id == session.chapter.id -> {
                        initialResumeApplied = true
                        session.startPageIndex.coerceIn(0, (loaded.size - 1).coerceAtLeast(0))
                    }
                    else -> 0
                }
                openChapterAtEnd = false
            }
            .onFailure { failure ->
                errorMsg = when {
                    failure.cause is LinkageError -> s.incompatibleExtension
                    failure is com.tsumugi.app.data.extensions.ExternalRepoEngine.PageLoadFailure -> s.pageSourceFailure
                    else -> failure.message ?: s.loadError
                }
            }
        loading = false
    }

    // The pager already composes one spread on either side.
    val lowMemory = remember {
        Runtime.getRuntime().maxMemory() <= 256L * 1024L * 1024L
    }
    if (isPagedMode && !lowMemory && !doublePageActive && windowSize.width > 0 && windowSize.height > 0) {
        for (nextIdx in (pageIndex + 2)..(pageIndex + 3)) {
            val p = pages.getOrNull(nextIdx) ?: continue
            androidx.compose.runtime.key(chapter.id, nextIdx) {
                LaunchedEffect(p, reloadNonce, windowSize) {
                    delay(90)
                    val req = readerImageRequest(platformContext, p).newBuilder()
                        .size(windowSize.width, windowSize.height)
                        .scale(Scale.FIT)
                        .build()
                    SingletonImageLoader.get(platformContext).execute(req)
                }
            }
        }
    }

    // Prefetch can decode the last page before the reader actually reaches it.
    val decoded = remember(chapter.id, pages) { androidx.compose.runtime.mutableStateMapOf<Int, Boolean>() }
    val visiblePages = remember(spreads, pageIndex, isPagedMode) {
        if (isPagedMode) spreads.firstOrNull { group -> group.any { it.index == pageIndex } }
            ?.map { it.index }.orEmpty() else listOf(pageIndex)
    }
    val ready = visiblePages.isNotEmpty() && visiblePages.all { decoded[it] == true }
    LaunchedEffect(chapter.id, pageIndex, pages.size, ready, visiblePages) {
        if (!ready) return@LaunchedEffect
        if (pages.isEmpty()) return@LaunchedEffect
        val total = pages.size
        val clamped = visiblePages.last().coerceIn(0, total - 1)
        val pct = (((clamped + 1) * 100) / total).coerceIn(0, 100)
        val chLabel = chapter.chapterNumber?.let { "Cap. $it" } ?: chapter.title
        container.saveProgress(
            ProgressEntity(
                mediaId = session.mediaId,
                mediaType = MediaType.MANGA,
                title = session.title,
                subtitle = session.subtitle,
                coverUrl = session.coverUrl,
                chapterId = chapter.id,
                unitLabel = "$chLabel · Pág. ${clamped + 1}/$total",
                position = clamped.toLong(),
                duration = total.toLong(),
                percent = pct,
                updatedAt = System.currentTimeMillis()
            ),
            unitId = chapter.id,
            completed = clamped >= total - 1
        )
    }

    val listState = rememberLazyListState()

    // Mihon / Komikku continuous swipe slots:
    // [prevAutoTrigger (0), prevTransition (1)] (when hasPrev) + spreads + [nextTransition, nextAutoTrigger (when hasNext)]
    val prevOffset = if (hasPrev) 2 else 0
    val nextTransitionSlot = prevOffset + spreads.size
    val nextAutoTriggerSlot = if (hasNext) nextTransitionSlot + 1 else -1
    val totalPagerSlots = if (spreads.isEmpty()) 0 else prevOffset + spreads.size + (if (hasNext) 2 else 1)

    fun spreadIndexForPage(pIdx: Int): Int {
        val found = spreads.indexOfFirst { group -> group.any { it.index == pIdx } }
        return if (found >= 0) found else 0
    }

    val pagerState = rememberPagerState(
        initialPage = (prevOffset + spreadIndexForPage(pageIndex)).coerceIn(0, (totalPagerSlots - 1).coerceAtLeast(0)),
        pageCount = { totalPagerSlots }
    )

    fun markCurrentChapterFinished() {
        if (pages.isEmpty() || decoded[pages.lastIndex] != true) return
        val total = pages.size
        val lastIdx = (total - 1).coerceAtLeast(0)
        val chLabel = chapter.chapterNumber?.let { "Cap. $it" } ?: chapter.title
        container.saveProgress(
            ProgressEntity(
                mediaId = session.mediaId,
                mediaType = MediaType.MANGA,
                title = session.title,
                subtitle = session.subtitle,
                coverUrl = session.coverUrl,
                chapterId = chapter.id,
                unitLabel = "$chLabel · Pág. $total/$total",
                position = lastIdx.toLong(),
                duration = total.toLong(),
                percent = 100,
                updatedAt = System.currentTimeMillis()
            ),
            unitId = chapter.id,
            completed = true,
            allowAutoCleanup = true
        )
    }

    // Bind page events only after restoring the correct spread. The previous
    // chapter may have left the pager on a chapter transition slot.
    // Sync initial page when pages or spread mode changes
    LaunchedEffect(chapter.id, spreads, isPagedMode, prevOffset) {
        if (pages.isNotEmpty()) {
            val clamped = pageIndex.coerceIn(0, pages.lastIndex)
            if (isPagedMode) {
                val targetSlot = (prevOffset + spreadIndexForPage(clamped))
                    .coerceIn(0, (totalPagerSlots - 1).coerceAtLeast(0))
                pagerState.scrollToPage(targetSlot)
                androidx.compose.runtime.snapshotFlow {
                    pagerState.currentPage to pagerState.settledPage
                }.collect { (current, settled) ->
                    when {
                        hasPrev && settled == 0 && current == 0 && prevChapter != null -> {
                            openChapterAtEnd = true
                            chapter = prevChapter
                        }
                        hasNext && settled == nextAutoTriggerSlot && current == settled && nextChapter != null -> {
                            markCurrentChapterFinished()
                            openChapterAtEnd = false
                            chapter = nextChapter
                        }
                        current in prevOffset until nextTransitionSlot -> {
                            val spread = spreads[current - prevOffset]
                            pageIndex = spread.first().index
                        }
                    }
                }
            } else {
                listState.scrollToItem(clamped)
                androidx.compose.runtime.snapshotFlow {
                    val info = listState.layoutInfo
                    val reachedEnd = !listState.canScrollForward &&
                        info.totalItemsCount > pages.size &&
                        (listState.firstVisibleItemIndex > 0 || listState.isScrollInProgress)
                    listState.firstVisibleItemIndex to reachedEnd
                }.collect { (firstIdx, reachedEnd) ->
                    if (pages.isNotEmpty()) {
                        pageIndex = when {
                            reachedEnd -> pages.lastIndex
                            else -> firstIdx.coerceIn(0, pages.lastIndex)
                        }
                    }
                }
            }
        }
    }

    fun jumpToPage(target: Int) {
        if (pages.isEmpty()) return
        val clamped = target.coerceIn(0, pages.lastIndex)
        pageIndex = clamped
        scope.launch {
            if (isPagedMode) {
                val targetSlot = (prevOffset + spreadIndexForPage(clamped))
                    .coerceIn(0, (totalPagerSlots - 1).coerceAtLeast(0))
                if (settings.mangaPageTransitions) pagerState.animateScrollToPage(targetSlot)
                else pagerState.scrollToPage(targetSlot)
            } else {
                listState.scrollToItem(clamped)
            }
        }
    }

    fun stepSlide(delta: Int) {
        if (pages.isEmpty()) return
        if (isPagedMode) {
            val next = pagerState.currentPage + delta
            when {
                next in 0 until totalPagerSlots -> scope.launch {
                    if (settings.mangaPageTransitions) pagerState.animateScrollToPage(next)
                    else pagerState.scrollToPage(next)
                }
                next >= totalPagerSlots && nextChapter != null -> {
                    markCurrentChapterFinished()
                    openChapterAtEnd = false
                    chapter = nextChapter
                }
                next < 0 && prevChapter != null -> {
                    openChapterAtEnd = true
                    chapter = prevChapter
                }
            }
        } else {
            val next = pageIndex + delta
            when {
                next in pages.indices -> scope.launch {
                    if (settings.mangaPageTransitions) listState.animateScrollToItem(next)
                    else listState.scrollToItem(next)
                }
                next >= pages.size && nextChapter != null -> {
                    markCurrentChapterFinished()
                    openChapterAtEnd = false
                    chapter = nextChapter
                }
                next < 0 && prevChapter != null -> {
                    openChapterAtEnd = true
                    chapter = prevChapter
                }
            }
        }
    }

    val imageContentScale = when (scaleType) {
        MangaScaleType.FIT_SCREEN -> ContentScale.Fit
        MangaScaleType.FIT_WIDTH -> ContentScale.FillWidth
        MangaScaleType.FIT_HEIGHT -> ContentScale.FillHeight
        MangaScaleType.ORIGINAL -> ContentScale.Inside
    }

    val readerFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { readerFocus.requestFocus() } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(readerBg)
            .focusRequester(readerFocus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val isRtl = mode == MangaReadingMode.RTL
                when (ev.key) {
                    Key.DirectionLeft -> { stepSlide(if (isRtl) 1 else -1); true }
                    Key.DirectionRight -> { stepSlide(if (isRtl) -1 else 1); true }
                    Key.DirectionDown, Key.PageDown, Key.Spacebar -> { stepSlide(1); true }
                    Key.DirectionUp, Key.PageUp -> { stepSlide(-1); true }
                    Key.Escape -> {
                        when {
                            showSettingsSheet -> showSettingsSheet = false
                            showChaptersSheet -> showChaptersSheet = false
                            saveTargets != null -> saveTargets = null
                            else -> onBack()
                        }
                        true
                    }
                    else -> false
                }
            }
    ) {
        when {
            loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { hudVisible = !hudVisible },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            color = if (isLightCanvas) LocalTsumugiPalette.current.accent else LocalTsumugiPalette.current.accentOnDark,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            s.loadingPages,
                            style = TsumugiType.caption,
                            color = if (isLightCanvas) Color(0xFF555956) else Color(0xFF8C948B)
                        )
                    }
                }
            }

            errorMsg != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { hudVisible = !hudVisible },
                    contentAlignment = Alignment.Center
                ) {
                    QuietEmptyState(
                        icon = Icons.Outlined.AutoStories,
                        title = s.loadError,
                        message = errorMsg!!,
                        actionLabel = s.retry,
                        onAction = { reloadNonce++ }
                    )
                }
            }

            pages.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { hudVisible = !hudVisible },
                    contentAlignment = Alignment.Center
                ) {
                    QuietEmptyState(
                        icon = Icons.Outlined.AutoStories,
                        title = s.noPages,
                        message = s.noPages,
                        actionLabel = s.back,
                        onAction = onBack
                    )
                }
            }

            isPagedMode -> {
                var currentZoom by remember(pagerState.currentPage) { mutableFloatStateOf(1f) }
                HorizontalPager(
                    state = pagerState,
                    reverseLayout = mode == MangaReadingMode.RTL,
                    userScrollEnabled = currentZoom <= 1.05f,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                ) { slotIdx ->
                    when {
                        hasPrev && slotIdx == 0 -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    color = if (isLightCanvas) LocalTsumugiPalette.current.accent else LocalTsumugiPalette.current.accentOnDark,
                                    strokeWidth = 2.dp
                                )
                            }
                        }
                        hasPrev && slotIdx == 1 -> {
                            ChapterTransitionSlide(
                                currentChapter = chapter,
                                nextChapter = nextChapter,
                                prevChapter = prevChapter,
                                isPreviousPrompt = true,
                                isLightBg = isLightCanvas,
                                onToggleHud = { hudVisible = !hudVisible },
                                onSelectChapter = {
                                    openChapterAtEnd = (it.id == prevChapter?.id)
                                    chapter = it
                                },
                                onBack = onBack
                            )
                        }
                        slotIdx == nextTransitionSlot -> {
                            ChapterTransitionSlide(
                                currentChapter = chapter,
                                nextChapter = nextChapter,
                                prevChapter = prevChapter,
                                isPreviousPrompt = false,
                                isLightBg = isLightCanvas,
                                onToggleHud = { hudVisible = !hudVisible },
                                onSelectChapter = {
                                    if (it.id == nextChapter?.id) markCurrentChapterFinished()
                                    openChapterAtEnd = (it.id == prevChapter?.id)
                                    chapter = it
                                },
                                onBack = onBack
                            )
                        }
                        hasNext && slotIdx == nextAutoTriggerSlot -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    color = if (isLightCanvas) LocalTsumugiPalette.current.accent else LocalTsumugiPalette.current.accentOnDark,
                                    strokeWidth = 2.dp
                                )
                            }
                        }
                        else -> {
                            val spreadIdx = (slotIdx - prevOffset).coerceIn(0, spreads.lastIndex)
                            val spread = spreads[spreadIdx]
                            ZoomableMangaSpread(
                                spread = spread,
                                onDecoded = { decoded[it] = true },
                                contentScale = imageContentScale,
                                sideMargin = sideMarginDp,
                                colorFilter = grayscaleFilter,
                                tapNavigationEnabled = settings.mangaTapNavigation,
                                isRtl = mode == MangaReadingMode.RTL,
                                invertTapZones = settings.mangaInvertTapZones,
                                onZoomChanged = { z ->
                                    if (slotIdx == pagerState.currentPage) currentZoom = z
                                },
                                onTapToggleHud = { hudVisible = !hudVisible },
                                onTapNext = { stepSlide(1) },
                                onTapPrev = { stepSlide(-1) },
                                onLongPress = { visualPages -> saveTargets = visualPages }
                            )
                        }
                    }
                }
            }

            else -> {
                val isWebtoon = mode == MangaReadingMode.WEBTOON
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = sideMarginDp),
                    verticalArrangement = Arrangement.spacedBy(if (isWebtoon) 0.dp else 12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(pages, key = { "${chapter.id}-${it.index}" }) { page ->
                        var retryKey by remember(page) { mutableIntStateOf(0) }
                        val req = remember(page, retryKey, stripWidth, lowMemory) {
                            readerImageRequest(platformContext, page, retryKey, stripWidth, lowMemory)
                        }
                        SubcomposeAsyncImage(
                            model = req,
                            onSuccess = { decoded[page.index] = true },
                            contentDescription = "${s.page} ${page.index + 1}",
                            contentScale = ContentScale.FillWidth,
                            colorFilter = grayscaleFilter,
                            loading = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(320.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            color = Color(0xFF8C948B),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text("${page.index + 1}", style = TsumugiType.caption, color = Color(0xFF8C948B))
                                    }
                                }
                            },
                            error = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp)
                                        .clickable { retryKey++ },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(Icons.Outlined.Refresh, null, tint = Color(0xFF8C948B))
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            "${s.loadError} · ${s.retry}",
                                            style = TsumugiType.caption,
                                            color = Color(0xFF8C948B)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { hudVisible = !hudVisible },
                                    onLongClick = { saveTargets = listOf(page) }
                                )
                        )
                    }
                    item {
                        ChapterTransitionSlide(
                            currentChapter = chapter,
                            nextChapter = nextChapter,
                            prevChapter = prevChapter,
                            isLightBg = isLightCanvas,
                            onToggleHud = { hudVisible = !hudVisible },
                            onSelectChapter = {
                                if (it.id == nextChapter?.id) markCurrentChapterFinished()
                                openChapterAtEnd = (it.id == prevChapter?.id)
                                chapter = it
                            },
                            onBack = onBack,
                            compact = true
                        )
                    }
                }
            }
        }

        // Warm night comfort filter overlay
        if (settings.mangaWarmFilter) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x28FF9800))
            )
        }

        // Persistent discreet page indicator pill when HUD is hidden
        if (!hudVisible && settings.mangaShowPageIndicator && pages.isNotEmpty() && !loading) {
            val activeSpread = if (isPagedMode && pagerState.currentPage in prevOffset until nextTransitionSlot) {
                spreads[pagerState.currentPage - prevOffset]
            } else null
            val pageText = if (activeSpread != null && activeSpread.size == 2) {
                "${activeSpread[0].index + 1}-${activeSpread[1].index + 1} / ${pages.size}"
            } else {
                "${(pageIndex + 1).coerceAtMost(pages.size)} / ${pages.size}"
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(bottomBars)
                    .padding(bottom = 10.dp)
                    .clip(CircleShape)
                    .background(Color(0xB3111211))
                    .border(0.5.dp, Color(0x22ECEEEB), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = pageText,
                    style = TsumugiType.micro,
                    color = Color(0xFFECEEEB)
                )
            }
        }

        // Top Floating HUD
        AnimatedVisibility(
            visible = hudVisible,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xF0111211), Color(0xB8111211), Color.Transparent)
                        )
                    )
                    .windowInsetsPadding(topBars)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReaderCircleButton(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = s.back,
                    onClick = onBack
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session.title,
                        style = TsumugiType.caption,
                        color = Color(0xFF8C948B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = chapter.title,
                        style = TsumugiType.bodyMedium,
                        color = Color(0xFFECEEEB),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Transient save feedback toast
        AnimatedVisibility(
            visible = toastMsg != null || savingImage,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(topBars)
                .padding(top = 64.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xE61B1E1B))
                    .border(1.dp, LocalTsumugiPalette.current.accent.copy(alpha = 0.28f), CircleShape)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = if (savingImage) "Salvando na galeria..." else toastMsg.orEmpty(),
                    style = TsumugiType.caption,
                    color = Color(0xFFECEEEB)
                )
            }
        }

        // Clean Bottom Floating HUD (Scrubber + Capítulos & Ajustes only)
        AnimatedVisibility(
            visible = hudVisible,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xD8111211), Color(0xF5111211))
                        )
                    )
                    .windowInsetsPadding(bottomBars)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Scrubber pill with Prev / Page Slider / Next
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(TsumugiRadius.md))
                        .background(Color(0xEB1B1E1B))
                        .border(1.dp, Color(0x18ECEEEB), RoundedCornerShape(TsumugiRadius.md))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isRtl = mode == MangaReadingMode.RTL
                    val leftChapter = if (isRtl) nextChapter else prevChapter
                    val rightChapter = if (isRtl) prevChapter else nextChapter

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0x16ECEEEB))
                            .clickable(enabled = leftChapter != null) { leftChapter?.let { chapter = it } },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SkipPrevious,
                            contentDescription = s.chapter,
                            tint = if (leftChapter != null) Color(0xFFECEEEB) else Color(0xFF666059),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (pages.isNotEmpty()) {
                        val sliderLayoutDir = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                        CompositionLocalProvider(LocalLayoutDirection provides sliderLayoutDir) {
                            Slider(
                                value = if (pages.size > 1) {
                                    pageIndex.coerceIn(0, pages.lastIndex).toFloat() / (pages.size - 1)
                                } else 0f,
                                onValueChange = { frac ->
                                    val idx = (frac * (pages.size - 1)).toInt().coerceIn(0, pages.lastIndex)
                                    jumpToPage(idx)
                                },
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = LocalTsumugiPalette.current.accent,
                                    activeTrackColor = LocalTsumugiPalette.current.accent,
                                    inactiveTrackColor = Color(0x2AECEEEB)
                                )
                            )
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }

                    Text(
                        text = if (pages.isEmpty()) "0/0" else "${(pageIndex + 1).coerceAtMost(pages.size)}/${pages.size}",
                        style = TsumugiType.caption,
                        color = Color(0xFFECEEEB)
                    )

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0x16ECEEEB))
                            .clickable(enabled = rightChapter != null) { rightChapter?.let { chapter = it } },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SkipNext,
                            contentDescription = s.chapter,
                            tint = if (rightChapter != null) Color(0xFFECEEEB) else Color(0xFF666059),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Clean Bottom Action Row: Capítulos + Ajustes
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickReaderPill(
                        label = s.chapters,
                        icon = Icons.AutoMirrored.Outlined.FormatListBulleted,
                        modifier = Modifier.weight(1f),
                        onClick = { showChaptersSheet = true }
                    )
                    QuickReaderPill(
                        label = s.navSettings,
                        icon = Icons.Outlined.Tune,
                        modifier = Modifier.weight(1f),
                        onClick = { showSettingsSheet = true }
                    )
                }
            }
        }
    }

    // Complete Kotatsu-Redo / Komikku Reader Settings Sheet
    if (showSettingsSheet) {
        ModalBottomSheet(
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
            onDismissRequest = { showSettingsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = LocalTsumugiPalette.current.surface,
            contentColor = LocalTsumugiPalette.current.label
        ) {
            LazyColumn(
                modifier = readerSheet
                    .fillMaxWidth()
                    .windowInsetsPadding(bottomBars),
                contentPadding = PaddingValues(horizontal = TsumugiSpacing.sheet, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Text(s.readerSettings, style = TsumugiType.headline, color = LocalTsumugiPalette.current.label)
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.readingMode, style = TsumugiType.micro, color = LocalTsumugiPalette.current.labelSecondary)
                        SettingsChoices(
                            options = MangaReadingMode.entries.map { it to s.label(it) },
                            selected = mode,
                            onSelect = { next ->
                                container.settingsStore.update { it.copy(defaultMangaMode = next) }
                            }
                        )
                        Text(
                            text = when (mode) {
                                MangaReadingMode.RTL -> s.rtlHint
                                MangaReadingMode.LTR -> s.ltrHint
                                MangaReadingMode.VERTICAL -> s.verticalHint
                                MangaReadingMode.WEBTOON -> s.webtoonHint
                            },
                            style = TsumugiType.caption,
                            color = LocalTsumugiPalette.current.labelSecondary
                        )
                    }
                }

                // Double Page & Layout Section
                if (isPagedMode) item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(TsumugiRadius.md))
                            .background(LocalTsumugiPalette.current.surfaceElevated)
                            .border(1.dp, LocalTsumugiPalette.current.border, RoundedCornerShape(TsumugiRadius.md))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        ReaderSettingToggle(
                            title = s.readerDoublePage,
                            checked = settings.mangaDoublePage,
                            onCheckedChange = { v -> container.settingsStore.update { it.copy(mangaDoublePage = v) } }
                        )
                        if (settings.mangaDoublePage) {
                            ReaderSettingToggle(
                                title = s.isolate,

                                checked = settings.mangaDoublePageShift,
                                onCheckedChange = { v -> container.settingsStore.update { it.copy(mangaDoublePageShift = v) } }
                            )
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.orientation, style = TsumugiType.micro, color = LocalTsumugiPalette.current.labelSecondary)
                        SettingsChoices(
                            options = MangaOrientation.entries.map { it to s.label(it) },
                            selected = settings.mangaOrientation,
                            onSelect = { next ->
                                container.settingsStore.update { it.copy(mangaOrientation = next) }
                            }
                        )
                    }
                }

                if (isPagedMode) item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.pageScale, style = TsumugiType.micro, color = LocalTsumugiPalette.current.labelSecondary)
                        SettingsChoices(
                            options = MangaScaleType.entries.map { it to s.label(it) },
                            selected = scaleType,
                            onSelect = { next ->
                                container.settingsStore.update { it.copy(mangaScaleType = next) }
                            }
                        )
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.margin, style = TsumugiType.micro, color = LocalTsumugiPalette.current.labelSecondary)
                        SettingsChoices(
                            options = listOf(0 to "0%", 5 to "5%", 10 to "10%", 15 to "15%"),
                            selected = settings.mangaSidePadding,
                            onSelect = { next ->
                                container.settingsStore.update { it.copy(mangaSidePadding = next) }
                            }
                        )
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.background, style = TsumugiType.micro, color = LocalTsumugiPalette.current.labelSecondary)
                        SettingsChoices(
                            options = MangaReaderBg.entries.map { it to s.label(it) },
                            selected = settings.mangaReaderBg,
                            onSelect = { next ->
                                container.settingsStore.update { it.copy(mangaReaderBg = next) }
                            }
                        )
                    }
                }

                // Navigation & Controls toggles
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.navigation, style = TsumugiType.micro, color = LocalTsumugiPalette.current.labelSecondary)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TsumugiRadius.md))
                                .background(LocalTsumugiPalette.current.surfaceElevated)
                                .border(1.dp, LocalTsumugiPalette.current.border, RoundedCornerShape(TsumugiRadius.md))
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            ReaderSettingToggle(
                                title = s.touch,

                                checked = settings.mangaTapNavigation,
                                onCheckedChange = { v -> container.settingsStore.update { it.copy(mangaTapNavigation = v) } }
                            )
                            if (settings.mangaTapNavigation) {
                                ReaderSettingToggle(
                                    title = s.invertTouch,

                                    checked = settings.mangaInvertTapZones,
                                    onCheckedChange = { v -> container.settingsStore.update { it.copy(mangaInvertTapZones = v) } }
                                )
                            }
                            ReaderSettingToggle(
                                title = s.animatePages,

                                checked = settings.mangaPageTransitions,
                                onCheckedChange = { v -> container.settingsStore.update { it.copy(mangaPageTransitions = v) } }
                            )
                            ReaderSettingToggle(
                                title = s.pageNumber,

                                checked = settings.mangaShowPageIndicator,
                                onCheckedChange = { v -> container.settingsStore.update { it.copy(mangaShowPageIndicator = v) } }
                            )
                            ReaderSettingToggle(
                                title = s.keepAwake,

                                checked = settings.mangaKeepScreenOn,
                                onCheckedChange = { v -> container.settingsStore.update { it.copy(mangaKeepScreenOn = v) } }
                            )
                        }
                    }
                }

                // Visual Filters & Brightness
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.readerDisplay, style = TsumugiType.micro, color = LocalTsumugiPalette.current.labelSecondary)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TsumugiRadius.md))
                                .background(LocalTsumugiPalette.current.surfaceElevated)
                                .border(1.dp, LocalTsumugiPalette.current.border, RoundedCornerShape(TsumugiRadius.md))
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            ReaderSettingToggle(
                                title = s.gray,

                                checked = settings.mangaGrayscale,
                                onCheckedChange = { v -> container.settingsStore.update { it.copy(mangaGrayscale = v) } }
                            )
                            ReaderSettingToggle(
                                title = s.warm,

                                checked = settings.mangaWarmFilter,
                                onCheckedChange = { v -> container.settingsStore.update { it.copy(mangaWarmFilter = v) } }
                            )
                            ReaderSettingToggle(
                                title = s.brightness,

                                checked = settings.mangaCustomBrightness,
                                onCheckedChange = { v -> container.settingsStore.update { it.copy(mangaCustomBrightness = v) } }
                            )
                            if (settings.mangaCustomBrightness) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(bottom = 8.dp)
                                ) {
                                    Icon(Icons.Outlined.Brightness6, null, tint = LocalTsumugiPalette.current.labelSecondary, modifier = Modifier.size(18.dp))
                                    Slider(
                                        value = settings.mangaBrightnessLevel,
                                        onValueChange = { v ->
                                            container.settingsStore.update { it.copy(mangaBrightnessLevel = v) }
                                        },
                                        valueRange = 0.05f..1f,
                                        modifier = Modifier.weight(1f),
                                        colors = SliderDefaults.colors(
                                            thumbColor = LocalTsumugiPalette.current.accent,
                                            activeTrackColor = LocalTsumugiPalette.current.accent,
                                            inactiveTrackColor = LocalTsumugiPalette.current.borderStrong
                                        )
                                    )
                                    Text(
                                        text = "${(settings.mangaBrightnessLevel * 100).toInt()}%",
                                        style = TsumugiType.caption,
                                        color = LocalTsumugiPalette.current.label
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }

    // In-Reader Chapter List Sheet
    if (showChaptersSheet) {
        ModalBottomSheet(
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
            onDismissRequest = { showChaptersSheet = false },
            containerColor = LocalTsumugiPalette.current.surface,
            contentColor = LocalTsumugiPalette.current.label
        ) {
            Column(
                modifier = readerSheet
                    .fillMaxWidth()
                    .windowInsetsPadding(bottomBars)
                    .padding(horizontal = TsumugiSpacing.sheet, vertical = 12.dp)
            ) {
                Text(
                    text = "${s.chapters} (${session.chapters.size})",
                    style = TsumugiType.headline,
                    color = LocalTsumugiPalette.current.label,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(session.chapters.reversed(), key = { it.id }) { ch ->
                        val isCurrent = ch.id == chapter.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TsumugiRadius.md))
                                .background(if (isCurrent) LocalTsumugiPalette.current.accentSoft else LocalTsumugiPalette.current.surfaceElevated)
                                .border(
                                    1.dp,
                                    if (isCurrent) LocalTsumugiPalette.current.accent.copy(alpha = 0.40f) else LocalTsumugiPalette.current.border,
                                    RoundedCornerShape(TsumugiRadius.md)
                                )
                                .clickable {
                                    chapter = ch
                                    showChaptersSheet = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ch.title,
                                    style = TsumugiType.bodyMedium,
                                    color = if (isCurrent) LocalTsumugiPalette.current.accent else LocalTsumugiPalette.current.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val meta = listOfNotNull(ch.sourceName, ch.scanlator).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(meta, style = TsumugiType.caption, color = LocalTsumugiPalette.current.labelSecondary, maxLines = 1)
                                }
                            }
                            if (isCurrent) {
                                Icon(Icons.Outlined.Check, null, tint = LocalTsumugiPalette.current.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Save Page(s) to Gallery Sheet (single page or stitched/split double-page spread)
    val targetsToSave = saveTargets
    if (targetsToSave != null) {
        ModalBottomSheet(
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
            onDismissRequest = { saveTargets = null },
            containerColor = LocalTsumugiPalette.current.surface,
            contentColor = LocalTsumugiPalette.current.label
        ) {
            Column(
                modifier = readerSheet
                    .fillMaxWidth()
                    .windowInsetsPadding(bottomBars)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = TsumugiSpacing.sheet, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (targetsToSave.size >= 2) s.readerSaveDouble else s.readerSaveGallery,
                    style = TsumugiType.headline,
                    color = LocalTsumugiPalette.current.label,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                Text(
                    text = "Pictures/Tsumugi/${session.title.take(32)}",
                    style = TsumugiType.caption,
                    color = LocalTsumugiPalette.current.labelSecondary,
                    modifier = Modifier.padding(bottom = 6.dp)
                )

                if (targetsToSave.size >= 2) {
                    val leftPage = targetsToSave[0]
                    val rightPage = targetsToSave[1]
                    SaveOptionRow(
                        icon = Icons.Outlined.PhotoLibrary,
                        title = s.readerSaveDouble,
                        subtitle = "${leftPage.index + 1} + ${rightPage.index + 1} (PNG)",
                        highlight = true,
                        onClick = { triggerSavePages(targetsToSave) }
                    )
                    SaveOptionRow(
                        icon = Icons.Outlined.SaveAlt,
                        title = "${s.readerSaveLeft} (#${leftPage.index + 1})",
                        subtitle = "PNG",
                        highlight = false,
                        onClick = { triggerSavePages(listOf(leftPage)) }
                    )
                    SaveOptionRow(
                        icon = Icons.Outlined.SaveAlt,
                        title = "${s.readerSaveRight} (#${rightPage.index + 1})",
                        subtitle = "PNG",
                        highlight = false,
                        onClick = { triggerSavePages(listOf(rightPage)) }
                    )
                } else if (targetsToSave.size == 1) {
                    val onlyPage = targetsToSave.first()
                    SaveOptionRow(
                        icon = Icons.Outlined.SaveAlt,
                        title = "${s.readerSaveSingle} (#${onlyPage.index + 1})",
                        subtitle = "PNG",
                        highlight = true,
                        onClick = { triggerSavePages(targetsToSave) }
                    )
                }

                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun SaveOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    highlight: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TsumugiRadius.md))
            .background(if (highlight) LocalTsumugiPalette.current.accentSoft else LocalTsumugiPalette.current.surfaceElevated)
            .border(
                1.dp,
                if (highlight) LocalTsumugiPalette.current.accent.copy(alpha = 0.40f) else LocalTsumugiPalette.current.border,
                RoundedCornerShape(TsumugiRadius.md)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlight) LocalTsumugiPalette.current.accent else LocalTsumugiPalette.current.label,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = TsumugiType.bodyMedium,
                color = if (highlight) LocalTsumugiPalette.current.accent else LocalTsumugiPalette.current.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = TsumugiType.caption,
                color = LocalTsumugiPalette.current.labelSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ZoomableMangaSpread(
    spread: List<MangaPage>,
    onDecoded: (Int) -> Unit,
    contentScale: ContentScale,
    sideMargin: Dp,
    colorFilter: ColorFilter?,
    tapNavigationEnabled: Boolean,
    isRtl: Boolean,
    invertTapZones: Boolean,
    onZoomChanged: (Float) -> Unit,
    onTapToggleHud: () -> Unit,
    onTapNext: () -> Unit,
    onTapPrev: () -> Unit,
    onLongPress: (List<MangaPage>) -> Unit
) {
    val s = com.tsumugi.app.ui.theme.LocalTsumugiStrings.current
    val platformContext = LocalPlatformContext.current
    val spreadKey = spread.joinToString("|") { it.url }
    var scale by remember(spreadKey) { mutableFloatStateOf(1f) }
    var offset by remember(spreadKey) { mutableStateOf(Offset.Zero) }

    // In RTL double-page spread, the newer page goes on the LEFT and older page on the RIGHT (traditional Japanese book!)
    val orderedPages = if (spread.size == 2 && isRtl) listOf(spread[1], spread[0]) else spread
    val effectiveRtl = if (invertTapZones) !isRtl else isRtl

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = sideMargin)
            .pointerInput(spreadKey, tapNavigationEnabled, effectiveRtl) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.4f
                        }
                        onZoomChanged(scale)
                    },
                    onLongPress = {
                        onLongPress(orderedPages)
                    },
                    onTap = { tapOffset ->
                        if (!tapNavigationEnabled || scale > 1.1f) {
                            onTapToggleHud()
                            return@detectTapGestures
                        }
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val frac = tapOffset.x / width
                        when {
                            frac < 0.30f -> if (effectiveRtl) onTapNext() else onTapPrev()
                            frac > 0.70f -> if (effectiveRtl) onTapPrev() else onTapNext()
                            else -> onTapToggleHud()
                        }
                    }
                )
            }
            // Pinch-to-zoom & zoomed-pan ONLY — NEVER consumes 1-finger swipe at 1x so HorizontalPager swipes smoothly!
            .pointerInput(spreadKey) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()

                        if (pressedCount >= 2) {
                            val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                            scale = nextScale
                            onZoomChanged(scale)
                            if (scale > 1.05f) {
                                val maxX = (size.width * (scale - 1f)) / 2f
                                val maxY = (size.height * (scale - 1f)) / 2f
                                offset = Offset(
                                    x = (offset.x + panChange.x).coerceIn(-maxX, maxX),
                                    y = (offset.y + panChange.y).coerceIn(-maxY, maxY)
                                )
                            } else {
                                offset = Offset.Zero
                            }
                            event.changes.forEach { it.consume() }
                        } else if (scale > 1.05f && (abs(panChange.x) > 0.5f || abs(panChange.y) > 0.5f)) {
                            val maxX = (size.width * (scale - 1f)) / 2f
                            val maxY = (size.height * (scale - 1f)) / 2f
                            val nextX = (offset.x + panChange.x).coerceIn(-maxX, maxX)
                            val nextY = (offset.y + panChange.y).coerceIn(-maxY, maxY)
                            offset = Offset(nextX, nextY)
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp, Alignment.CenterHorizontally)
        ) {
            orderedPages.forEachIndexed { visualIdx, page ->
                var retryKey by remember(page) { mutableIntStateOf(0) }
                val req = remember(page, retryKey) {
                    readerImageRequest(platformContext, page, retryKey)
                }
                // Seamless double-page alignment: snap left page to right edge & right page to left edge (0px center seam!)
                val pageAlignment = when {
                    orderedPages.size == 2 && visualIdx == 0 -> Alignment.CenterEnd
                    orderedPages.size == 2 && visualIdx == 1 -> Alignment.CenterStart
                    else -> Alignment.Center
                }
                SubcomposeAsyncImage(
                    model = req,
                    onSuccess = { onDecoded(page.index) },
                    contentDescription = "${s.page} ${page.index + 1}",
                    alignment = pageAlignment,
                    contentScale = if (orderedPages.size == 2) ContentScale.Fit else contentScale,
                    colorFilter = colorFilter,
                    loading = {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = Color(0xFF8C948B),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.height(6.dp))
                                Text("${page.index + 1}", style = TsumugiType.caption, color = Color(0xFF8C948B))
                            }
                        }
                    },
                    error = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable { retryKey++ },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Outlined.Refresh, null, tint = Color(0xFF8C948B), modifier = Modifier.size(26.dp))
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "${s.loadError}\n${s.retry}",
                                    style = TsumugiType.caption,
                                    color = Color(0xFF8C948B),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(
                            if (orderedPages.size == 2 && visualIdx == 0) {
                                Modifier.graphicsLayer { translationX = 0.75f }
                            } else Modifier
                        )
                )
            }
        }
    }
}

@Composable
private fun ChapterTransitionSlide(
    currentChapter: MangaChapter,
    nextChapter: MangaChapter?,
    prevChapter: MangaChapter?,
    onSelectChapter: (MangaChapter) -> Unit,
    onBack: () -> Unit,
    compact: Boolean = false,
    isPreviousPrompt: Boolean = false,
    isLightBg: Boolean = false,
    onToggleHud: () -> Unit = {}
) {
    val s = com.tsumugi.app.ui.theme.LocalTsumugiStrings.current
    val palette = LocalTsumugiPalette.current
    val primaryInk = if (isLightBg) Color(0xFF1A1B1A) else Color(0xFFECEEEB)
    val secondaryInk = if (isLightBg) Color(0xFF555956) else Color(0xFF8C948B)
    val accentColor = if (isLightBg) palette.accent else palette.accentOnDark
    val onAccentColor = if (isLightBg) palette.accentText else Color(0xFF111211)
    val subtleBg = if (isLightBg) Color(0xFFE7E4DE) else Color(0xFF282421)
    val subtleBorder = if (isLightBg) Color(0x221A1B1A) else Color(0x22ECEEEB)
    Column(
        modifier = Modifier
            .then(if (compact) Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp) else Modifier.fillMaxSize().padding(32.dp))
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null
            ) { onToggleHud() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (isPreviousPrompt && prevChapter != null) {
            Text(s.readerPrevChapter, style = TsumugiType.micro, color = accentColor)
            Spacer(Modifier.height(6.dp))
            Text(
                text = prevChapter.title,
                style = TsumugiType.headline,
                color = primaryInk,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = s.readerPrevChapter,
                style = TsumugiType.caption,
                color = secondaryInk,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accentColor)
                    .clickable { onSelectChapter(prevChapter) }
                    .padding(horizontal = 22.dp, vertical = 11.dp)
            ) {
                Text(
                    text = "Abrir ${prevChapter.title}",
                    style = TsumugiType.subheadMedium,
                    color = onAccentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Text(s.completed, style = TsumugiType.micro, color = secondaryInk)
            Spacer(Modifier.height(6.dp))
            Text(
                text = currentChapter.title,
                style = TsumugiType.headline,
                color = primaryInk,
                textAlign = TextAlign.Center
            )
            if (nextChapter != null && !compact) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = s.readerNextChapter,
                    style = TsumugiType.caption,
                    color = accentColor,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(20.dp))
            if (nextChapter != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accentColor)
                        .clickable { onSelectChapter(nextChapter) }
                        .padding(horizontal = 22.dp, vertical = 11.dp)
                ) {
                    Text(
                        text = "${s.readerNextChapter} · ${nextChapter.title}",
                        style = TsumugiType.subheadMedium,
                        color = onAccentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Text(
                    text = s.latestChapter,
                    style = TsumugiType.subhead,
                    color = secondaryInk
                )
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(subtleBg)
                        .border(1.dp, subtleBorder, CircleShape)
                        .clickable { onBack() }
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text(s.back, style = TsumugiType.subheadMedium, color = primaryInk)
                }
            }
            if (prevChapter != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Voltar para ${prevChapter.title}",
                    style = TsumugiType.caption,
                    color = secondaryInk,
                    modifier = Modifier
                        .clickable { onSelectChapter(prevChapter) }
                        .padding(8.dp)
                )
            }
        }
    }
}

@Composable
private fun ReaderCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color(0x24ECEEEB))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription, tint = Color(0xFFECEEEB), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun QuickReaderPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xEB1B1E1B))
            .border(1.dp, Color(0x1AECEEEB), CircleShape)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = LocalTsumugiPalette.current.accent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = TsumugiType.subheadMedium, color = Color(0xFFECEEEB), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ReaderSettingToggle(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = TsumugiType.subheadMedium, color = LocalTsumugiPalette.current.label)
            if (subtitle != null) Text(subtitle, style = TsumugiType.caption, color = LocalTsumugiPalette.current.labelSecondary)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = tsumugiSwitchColors()
        )
    }
}
