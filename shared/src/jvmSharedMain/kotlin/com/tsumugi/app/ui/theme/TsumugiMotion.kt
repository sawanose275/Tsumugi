package com.tsumugi.app.ui.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Tsumugi Forma 3 — Unified 2D Organic Motion System.
 * Single physics grammar shared across bottom dock, segmented tabs, cards, sheets, and routes.
 */
object TsumugiMotion {
    const val PressDurationMs = 110
    const val ColorDurationMs = 160
    const val TabEnterMs = 190
    const val TabExitMs = 130
    const val PushEnterMs = 220
    const val PushExitMs = 160

    val SnapDpSpring = spring<Dp>(
        dampingRatio = 0.9f,
        stiffness = 500f
    )

    val SnapFloatSpring = spring<Float>(
        dampingRatio = 0.9f,
        stiffness = 500f
    )

    val SnapOffsetSpring = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 520f
    )

    val SizeSpring = spring<IntSize>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 460f
    )

    val ColorTween = tween<Color>(
        durationMillis = ColorDurationMs,
        easing = FastOutSlowInEasing
    )

    val FloatTween = tween<Float>(
        durationMillis = PressDurationMs,
        easing = FastOutSlowInEasing
    )

    fun tabSwapSpec(forward: Boolean): ContentTransform {
        val dir = if (forward) 1 else -1
        val enter = fadeIn(tween(TabEnterMs, easing = FastOutSlowInEasing)) +
            slideInHorizontally(tween(TabEnterMs + 10, easing = FastOutSlowInEasing)) { (it * 0.04f * dir).toInt() }
        val exit = fadeOut(tween(TabExitMs, easing = FastOutSlowInEasing)) +
            slideOutHorizontally(tween(TabExitMs + 20, easing = FastOutSlowInEasing)) { (-it * 0.03f * dir).toInt() }
        return enter togetherWith exit
    }

    fun navTabEnter(forward: Boolean): EnterTransition {
        val dir = if (forward) 1 else -1
        return fadeIn(tween(TabEnterMs, easing = FastOutSlowInEasing)) +
            slideInHorizontally(tween(TabEnterMs + 10, easing = FastOutSlowInEasing)) { (it * 0.04f * dir).toInt() }
    }

    fun navTabExit(forward: Boolean): ExitTransition {
        val dir = if (forward) -1 else 1
        return fadeOut(tween(TabExitMs, easing = FastOutSlowInEasing)) +
            slideOutHorizontally(tween(TabExitMs + 20, easing = FastOutSlowInEasing)) { (it * 0.03f * dir).toInt() }
    }

    fun navPushEnter(): EnterTransition =
        fadeIn(tween(PushEnterMs, easing = FastOutSlowInEasing)) +
            slideInHorizontally(tween(PushEnterMs, easing = FastOutSlowInEasing)) { (it * 0.06f).toInt() }

    fun navPushExit(): ExitTransition =
        fadeOut(tween(PushExitMs, easing = FastOutSlowInEasing)) +
            slideOutHorizontally(tween(PushExitMs, easing = FastOutSlowInEasing)) { -(it * 0.04f).toInt() }

    fun navPopEnter(): EnterTransition =
        fadeIn(tween(TabEnterMs, easing = FastOutSlowInEasing)) +
            slideInHorizontally(tween(TabEnterMs, easing = FastOutSlowInEasing)) { -(it * 0.04f).toInt() }

    fun navPopExit(): ExitTransition =
        fadeOut(tween(PushExitMs, easing = FastOutSlowInEasing)) +
            slideOutHorizontally(tween(PushExitMs, easing = FastOutSlowInEasing)) { (it * 0.06f).toInt() }

    val DockEnter: EnterTransition =
        fadeIn(tween(TabEnterMs, easing = FastOutSlowInEasing)) +
            slideInVertically(tween(TabEnterMs + 10, easing = FastOutSlowInEasing)) { it / 2 }

    val DockExit: ExitTransition =
        fadeOut(tween(TabExitMs, easing = FastOutSlowInEasing)) +
            slideOutVertically(tween(TabExitMs + 10, easing = FastOutSlowInEasing)) { it / 2 }

    val PanelEnter: EnterTransition =
        fadeIn(tween(TabEnterMs, easing = FastOutSlowInEasing)) +
            expandVertically(tween(TabEnterMs, easing = FastOutSlowInEasing))

    val PanelExit: ExitTransition =
        fadeOut(tween(TabExitMs, easing = FastOutSlowInEasing)) +
            shrinkVertically(tween(TabExitMs, easing = FastOutSlowInEasing))
}

/**
 * Tactile Forma 3 press scale applied consistently to posters, hero cards, and bento tiles.
 */
@Composable
fun Modifier.tsumugiPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.97f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = TsumugiMotion.FloatTween,
        label = "tsumugiPressScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
