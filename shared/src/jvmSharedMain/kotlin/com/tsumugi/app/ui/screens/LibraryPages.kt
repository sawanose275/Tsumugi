package com.tsumugi.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import com.tsumugi.app.data.local.LibraryEntity
import com.tsumugi.app.ui.theme.*
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun mergeOrder(previous: List<String>, visible: List<String>, all: List<String>): List<String> {
    val existing = all.toHashSet()
    val slots = visible.toHashSet()
    val reordered = visible.filter { it in existing }.distinct().iterator()
    return (previous + all).distinct().filter { it in existing }.map {
        if (it in slots) reordered.next() else it
    }
}

internal fun shiftedSlot(index: Int, from: Int, to: Int): Int = when {
    index == from -> to
    index > from && index <= to -> index - 1
    index < from && index >= to -> index + 1
    else -> index
}

/**
 * Forma 3 smooth 2D horizontal paged reorder view (zero jarring 3D page-flip).
 * Drag handles only appear when `canMove` (Reorder mode) is active, keeping covers unobstructed.
 */
@Composable
internal fun LibraryPages(
    modifier: Modifier,
    entries: List<LibraryEntity>,
    columns: Int,
    rows: Int,
    canMove: Boolean,
    initialPage: Int = 0,
    onPageChanged: (Int) -> Unit = {},
    didSignatureChange: (String) -> Boolean = { false },
    onOrder: (List<String>) -> Unit,
    card: @Composable (LibraryEntity, Boolean) -> Unit
) {
    val capacity = (rows * columns).coerceAtLeast(1)
    val count = ((entries.size + capacity - 1) / capacity).coerceAtLeast(1)
    val pager = rememberPagerState(initialPage = initialPage.coerceIn(0, count - 1)) { count }
    val membership = remember(entries) { entries.mapTo(mutableSetOf()) { it.id } }
    val signature = remember(rows, columns, membership) { "$rows|$columns|${membership.sorted().joinToString(",")}" }
    LaunchedEffect(signature) {
        if (didSignatureChange(signature)) {
            pager.scrollToPage(0)
            onPageChanged(0)
        }
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect { page -> onPageChanged(page) }
    }
    val scope = rememberCoroutineScope()
    val palette = LocalTsumugiPalette.current
    val strings = LocalTsumugiStrings.current
    val ids = remember(entries) { entries.map { it.id } }
    fun turn(page: Int) {
        scope.launch {
            pager.animateScrollToPage(
                page.coerceIn(0, count - 1),
                animationSpec = tween(260, easing = FastOutSlowInEasing)
            )
        }
    }
    fun move(start: Int, end: Int) {
        if (start == end || end !in ids.indices) return
        onOrder(ids.toMutableList().apply { add(end, removeAt(start)) })
        if (end / capacity != start / capacity) turn(end / capacity)
    }
    Column(modifier) {
        HorizontalPager(
            state = pager,
            pageSpacing = 12.dp,
            modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds()
        ) { page ->
            val first = page * capacity
            val last = minOf(entries.size - first, capacity) - 1
            if (last < 0) return@HorizontalPager
            BoxWithConstraints(
                Modifier.fillMaxSize().graphicsLayer {
                    val delta = abs(pager.currentPage - page + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                    val s = 1f - 0.03f * delta
                    scaleX = s
                    scaleY = s
                    alpha = 1f - 0.25f * delta
                }
            ) {
                val gap = if (columns >= 3) 10.dp else 12.dp
                val w = ((maxWidth - gap * (columns - 1)) / columns).coerceAtLeast(1.dp)
                val h = ((maxHeight - gap * (rows - 1)) / rows).coerceAtLeast(1.dp)
                val dx = with(LocalDensity.current) { (w + gap).toPx() }
                val dy = with(LocalDensity.current) { (h + gap).toPx() }
                var from by remember(ids, capacity, canMove) { mutableIntStateOf(-1) }
                var to by remember { mutableIntStateOf(-1) }
                var drag by remember { mutableStateOf(IntOffset.Zero) }
                fun origin(index: Int) = IntOffset((index % columns * dx).roundToInt(), (index / columns * dy).roundToInt())
                for (i in 0..last) key(entries[first + i].id) {
                    val active = from == i
                    val slot = if (from < 0) i else shiftedSlot(i, from, to.coerceIn(0, last))
                    val scale by animateFloatAsState(
                        targetValue = if (active) 0.92f else 1f,
                        animationSpec = TsumugiMotion.FloatTween,
                        label = "lift"
                    )
                    val offset by animateIntOffsetAsState(
                        targetValue = if (active) origin(i) + drag else origin(slot),
                        animationSpec = if (active) snap() else TsumugiMotion.SnapOffsetSpring,
                        label = "slot"
                    )
                    Box(
                        Modifier
                            .offset { offset }
                            .size(w, h)
                            .zIndex(if (active) 1f else 0f)
                            .graphicsLayer { scaleX = scale; scaleY = scale }
                    ) {
                        card(entries[first + i], w > h)
                        if (canMove && ids.size > 1) {
                            var menu by remember { mutableStateOf(false) }
                            Box(Modifier.align(Alignment.TopEnd)) {
                                IconButton(
                                    onClick = { menu = true },
                                    modifier = Modifier.pointerInput(ids, i, dx, dy) {
                                        detectDragGestures(
                                            onDragStart = { from = i; to = i; drag = IntOffset.Zero },
                                            onDragCancel = { from = -1 },
                                            onDragEnd = {
                                                from = -1
                                                move(first + i, first + to)
                                            }
                                        ) { change, amount ->
                                            change.consume()
                                            drag += amount.round()
                                            val pos = origin(i) + drag
                                            val col = (pos.x / dx).roundToInt().coerceIn(0, columns - 1)
                                            val row = (pos.y / dy).roundToInt().coerceIn(0, rows - 1)
                                            to = (row * columns + col).coerceAtMost(last)
                                            if (pos.x < -dx * .55f && first > 0) to = -1
                                            if (pos.x > dx * (columns - .45f) && first + last < ids.lastIndex) to = last + 1
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Outlined.DragIndicator,
                                        strings.sort,
                                        tint = palette.onMedia,
                                        modifier = Modifier
                                            .size(30.dp)
                                            .background(palette.badgeBg, CircleShape)
                                            .padding(5.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = menu,
                                    onDismissRequest = { menu = false },
                                    containerColor = palette.surfaceElevated
                                ) {
                                    for (step in listOf(-1, 1)) {
                                        DropdownMenuItem(
                                            text = { Text(if (step < 0) strings.moveUp else strings.moveDown, color = palette.label) },
                                            enabled = first + i + step in ids.indices,
                                            onClick = { menu = false; move(first + i, first + i + step) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (count > 1) {
            Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                val current = pager.currentPage.coerceIn(0, count - 1)
                IconButton({ turn(current - 1) }, enabled = current > 0) {
                    Icon(
                        Icons.Outlined.ChevronLeft,
                        strings.page + " " + current,
                        tint = if (current > 0) palette.accent else palette.labelTertiary.copy(alpha = 0.45f)
                    )
                }
                Text("${current + 1} / $count", style = TsumugiType.caption, color = palette.labelSecondary)
                IconButton({ turn(current + 1) }, enabled = current < count - 1) {
                    Icon(
                        Icons.Outlined.ChevronRight,
                        strings.page + " " + (current + 2),
                        tint = if (current < count - 1) palette.accent else palette.labelTertiary.copy(alpha = 0.45f)
                    )
                }
            }
        }
    }
}
