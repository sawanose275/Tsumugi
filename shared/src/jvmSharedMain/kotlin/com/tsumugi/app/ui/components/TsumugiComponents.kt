package com.tsumugi.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Switch
import androidx.compose.ui.graphics.Brush
import com.tsumugi.app.ui.theme.TsumugiMotion
import com.tsumugi.app.ui.theme.tsumugiPressScale
import com.tsumugi.app.ui.theme.tsumugiSwitchColors
import com.tsumugi.app.ui.theme.LocalTsumugiStrings
import com.tsumugi.app.ui.theme.TsumugiSpacing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import coil3.compose.AsyncImage
import com.tsumugi.app.data.local.ProgressEntity
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.ui.theme.TsumugiRadius
import com.tsumugi.app.ui.theme.TsumugiType
import com.tsumugi.app.ui.theme.LocalTsumugiPalette

fun mediaTypeIcon(type: MediaType): ImageVector = when (type) {
    MediaType.VIDEO -> Icons.Outlined.Movie
    MediaType.MANGA -> Icons.Outlined.AutoStories
}

fun mediaTypeSingular(type: MediaType): String = when (type) {
    MediaType.VIDEO -> "Vídeo"
    MediaType.MANGA -> "Mangá"
}

/**
 * Unified subtle atmospheric top wash shared across primary tabs (Forma 3).
 */
@Composable
fun Modifier.tsumugiAmbientBackdrop(tint: Color? = null): Modifier {
    val palette = LocalTsumugiPalette.current
    if (tint == null) return this
    val alpha = if (palette.isDark) 0.09f else 0.06f
    val heightPx = with(androidx.compose.ui.platform.LocalDensity.current) { 220.dp.toPx() }
    return this.background(
        Brush.verticalGradient(
            colors = listOf(tint.copy(alpha = alpha), Color.Transparent),
            endY = heightPx
        )
    )
}

/**
 * Borderless circular tonal action button (Forma 3 signature).
 */
@Composable
fun OrganicIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    accent: Boolean = false,
    onSurface: Boolean = false,
    size: Dp = TsumugiSpacing.iconButton
) {
    val palette = LocalTsumugiPalette.current
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = when {
            accent -> palette.accent
            highlighted -> palette.accentSoft
            onSurface -> palette.surfaceElevated
            else -> palette.surface
        },
        animationSpec = TsumugiMotion.ColorTween,
        label = "iconBtnBg"
    )
    val tint by animateColorAsState(
        targetValue = when {
            accent -> palette.accentText
            highlighted -> palette.accent
            else -> palette.label
        },
        animationSpec = TsumugiMotion.ColorTween,
        label = "iconBtnTint"
    )
    Box(
        modifier = modifier
            .size(size)
            .tsumugiPressScale(interaction, pressedScale = 0.94f)
            .clip(CircleShape)
            .background(bg)
            .clickable(interactionSource = interaction, indication = null) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(TsumugiSpacing.icon)
        )
    }
}

/**
 * Unified full-pill primary CTA button (Forma 3).
 */
@Composable
fun TsumugiPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val palette = LocalTsumugiPalette.current
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (enabled) palette.accent else palette.surfaceElevated,
        animationSpec = TsumugiMotion.ColorTween,
        label = "primaryBtnBg"
    )
    val fg by animateColorAsState(
        targetValue = if (enabled) palette.accentText else palette.labelTertiary,
        animationSpec = TsumugiMotion.ColorTween,
        label = "primaryBtnFg"
    )
    Row(
        modifier = modifier
            .tsumugiPressScale(interaction, pressedScale = if (enabled) 0.97f else 1f)
            .clip(CircleShape)
            .background(bg)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null) { onClick() }
            .heightIn(min = 44.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
        }
        Text(
            text = label,
            style = TsumugiType.subheadMedium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Unified full-pill borderless filter / choice chip (Forma 3).
 */
@Composable
fun TsumugiFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    onSurface: Boolean = false,
    softActive: Boolean = false
) {
    val palette = LocalTsumugiPalette.current
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = when {
            selected && softActive -> palette.accentSoft
            selected -> palette.accent
            onSurface -> palette.surfaceElevated
            else -> palette.surface
        },
        animationSpec = TsumugiMotion.ColorTween,
        label = "pillBg"
    )
    val fg by animateColorAsState(
        targetValue = when {
            selected && softActive -> palette.accent
            selected -> palette.accentText
            else -> palette.label
        },
        animationSpec = TsumugiMotion.ColorTween,
        label = "pillFg"
    )
    Row(
        modifier = modifier
            .tsumugiPressScale(interaction, pressedScale = 0.96f)
            .clip(CircleShape)
            .background(bg)
            .clickable(interactionSource = interaction, indication = null) { onClick() }
            .heightIn(min = 36.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (selected) fg else palette.accent, modifier = Modifier.size(15.dp))
        }
        Text(
            text = label,
            style = TsumugiType.caption.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (trailingIcon != null) {
            Icon(trailingIcon, null, tint = if (selected) fg else palette.labelSecondary, modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * Unified ModalBottomSheet header row (Forma 3).
 */
@Composable
fun TsumugiSheetHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val palette = LocalTsumugiPalette.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = TsumugiType.headline,
            color = palette.label,
            modifier = Modifier.weight(1f)
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Text(
                text = actionLabel,
                style = TsumugiType.subheadMedium,
                color = palette.accent,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onAction() }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}

/**
 * Unified borderless pill progress bar (Forma 3).
 */
@Composable
fun TsumugiProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 3.5.dp,
    trackColor: Color? = null
) {
    val palette = LocalTsumugiPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(trackColor ?: palette.surfaceElevated)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(CircleShape)
                .background(palette.accent)
        )
    }
}

/**
 * Unified Switch row for sheets and grouped cards (Forma 3).
 */
@Composable
fun TsumugiSwitchRow(
    title: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalTsumugiPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .heightIn(min = 52.dp)
            .padding(horizontal = TsumugiSpacing.screen, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = TsumugiType.bodyMedium, color = palette.label)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = TsumugiType.caption, color = palette.labelSecondary)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = tsumugiSwitchColors()
        )
    }
}

/**
 * Clean native Forma 2 top header: large screen title + calm subtitle on the left,
 * borderless circular tonal icon buttons on the right. Zero web navbar or divider lines.
 */
@Composable
fun OrganicScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    verticalPadding: androidx.compose.ui.unit.Dp = 6.dp,
    titleStyle: androidx.compose.ui.text.TextStyle = TsumugiType.largeTitle,
    actionSpacing: androidx.compose.ui.unit.Dp = TsumugiSpacing.small,
    actions: @Composable () -> Unit = {}
) {
    val palette = LocalTsumugiPalette.current
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val titleWidth = measure.measure(title, titleStyle, softWrap = false).size.width
    androidx.compose.ui.layout.Layout(
        modifier = modifier.fillMaxWidth().padding(vertical = verticalPadding),
        content = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (leading != null) {
                    Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { leading() }
                    Spacer(Modifier.width(TsumugiSpacing.small))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = titleStyle, color = palette.label)
                    if (!subtitle.isNullOrBlank()) {
                        Text(subtitle, style = TsumugiType.subhead, color = palette.labelSecondary)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(actionSpacing),
                verticalAlignment = Alignment.CenterVertically) { actions() }
        }
    ) { children, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val buttons = children[1].measure(loose)
        val remaining = constraints.maxWidth - buttons.width - TsumugiSpacing.gap.roundToPx()
        val logoWidth = if (leading == null) 0 else 30.dp.roundToPx() + TsumugiSpacing.small.roundToPx()
        val stacked = remaining < titleWidth + logoWidth
        val heading = children[0].measure(if (stacked) loose else loose.copy(maxWidth = remaining))
        val buttonY = heading.height + TsumugiSpacing.small.roundToPx()
        val height = if (stacked) buttonY + buttons.height else maxOf(52.dp.roundToPx(), heading.height, buttons.height)
        layout(constraints.maxWidth, height) {
            heading.placeRelative(0, if (stacked) 0 else (height - heading.height) / 2)
            if (stacked) buttons.placeRelative(0, buttonY)
            else buttons.placeRelative(constraints.maxWidth - buttons.width, (height - buttons.height) / 2)
        }
    }
}

/**
 * Overlapping tilted cover stack visual for personal collections (Forma 2).
 */
@Composable
fun CollectionCoverStack(
    coverUrls: List<String?>,
    modifier: Modifier = Modifier
) {
    val palette = LocalTsumugiPalette.current
    val safeCovers = coverUrls.filterNotNull().filter { it.isNotBlank() }.take(3)
    val thumbShape = RoundedCornerShape(TsumugiRadius.xs)

    Box(
        modifier = modifier.size(width = 68.dp, height = 54.dp),
        contentAlignment = Alignment.Center
    ) {
        if (safeCovers.isEmpty()) {
            Box(
                modifier = Modifier
                    .offset(x = (-10).dp)
                    .rotate(-7f)
                    .size(width = 34.dp, height = 46.dp)
                    .clip(thumbShape)
                    .background(palette.fillElevated)
            )
            Box(
                modifier = Modifier
                    .offset(x = 10.dp)
                    .rotate(7f)
                    .size(width = 34.dp, height = 46.dp)
                    .clip(thumbShape)
                    .background(palette.accentSoft)
            )
        } else {
            val leftUrl = safeCovers.getOrNull(1) ?: safeCovers.first()
            val rightUrl = safeCovers.getOrNull(2) ?: safeCovers.first()
            val centerUrl = safeCovers.first()

            Box(
                modifier = Modifier
                    .offset(x = (-13).dp, y = 2.dp)
                    .rotate(-8f)
                    .size(width = 34.dp, height = 46.dp)
                    .clip(thumbShape)
                    .background(palette.fillElevated)
            ) {
                AsyncImage(
                    model = leftUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .offset(x = 13.dp, y = 2.dp)
                    .rotate(8f)
                    .size(width = 34.dp, height = 46.dp)
                    .clip(thumbShape)
                    .background(palette.fillElevated)
            ) {
                AsyncImage(
                    model = rightUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .zIndex(2f)
                    .size(width = 36.dp, height = 50.dp)
                    .clip(thumbShape)
                    .background(palette.surfaceElevated)
            ) {
                AsyncImage(
                    model = centerUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

/**
 * Unified edge-to-edge TopBar matching Forma 2's borderless tonal craft.
 */
@Composable
fun TsumugiTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    val palette = LocalTsumugiPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.bg)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TsumugiSpacing.screen, vertical = TsumugiSpacing.small),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                OrganicIconButton(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = LocalTsumugiStrings.current.back,
                    onClick = onBack,
                    size = TsumugiSpacing.iconButton
                )
                Spacer(Modifier.width(TsumugiSpacing.gap))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = TsumugiType.headline,
                    color = palette.label
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = TsumugiType.caption,
                        color = palette.labelSecondary
                    )
                }
            }
            actions()
        }
    }
}

/**
 * Borderless tonal text field (Forma 3).
 */
@Composable
fun TsumugiTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    singleLine: Boolean = true,
    minHeight: Dp = 48.dp,
    onSurface: Boolean = false
) {
    val palette = LocalTsumugiPalette.current
    val shape = RoundedCornerShape(TsumugiRadius.md)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label.uppercase(),
                style = TsumugiType.overline,
                color = palette.labelSecondary,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(minHeight)
                .clip(shape)
                .background(if (onSurface) palette.surfaceElevated else palette.surface)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = TsumugiType.body,
                    color = palette.labelSecondary,
                    maxLines = if (singleLine) 1 else 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                textStyle = TsumugiType.body.copy(color = palette.label),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Spring-gliding borderless pill Segmented Control (Forma 2).
 */
@Composable
fun <T> SlidingSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    inverted: Boolean = false,
    compact: Boolean = false,
    onSurface: Boolean = false
) {
    val palette = LocalTsumugiPalette.current
    if (options.isEmpty()) return
    val style = if (compact) TsumugiType.caption else TsumugiType.subheadMedium
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val widest = remember(options, style, density, measure) {
        with(density) { options.maxOf { measure.measure(it.second, style, softWrap = false).size.width }.toDp() }
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val scrollable = widest + 8.dp > (maxWidth - 8.dp) / options.size
        val scroll = androidx.compose.foundation.rememberScrollState()
        val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
        val w = if (scrollable) (widest + 24.dp).coerceAtMost(maxWidth - 8.dp) else (maxWidth - 8.dp) / options.size
        val offset by animateDpAsState(
            targetValue = w * selectedIndex,
            animationSpec = TsumugiMotion.SnapDpSpring,
            label = "segmentOffset"
        )
        var positioned by remember { mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(selectedIndex, w, maxWidth, scrollable) {
            if (scrollable) {
                val x = with(density) { (w * selectedIndex + (w - maxWidth) / 2).roundToPx() }.coerceAtLeast(0)
                if (!positioned) {
                    scroll.scrollTo(x)
                    positioned = true
                } else {
                    scroll.animateScrollTo(x)
                }
            }
        }
        val minHeight = with(density) { maxOf(if (compact) 34.dp else 40.dp, style.lineHeight.toDp() + 12.dp) }
        Box(Modifier.fillMaxWidth().clip(CircleShape).background(if (onSurface) palette.bg else palette.surface)
            .then(if (scrollable) Modifier.horizontalScroll(scroll) else Modifier).padding(4.dp)) {
            Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(offset.roundToPx(), 0) }
                .width(w).height(minHeight).clip(CircleShape)
                .background(if (inverted) palette.accent else palette.surfaceElevated))
            Row(Modifier.selectableGroup()) {
                options.forEach { (value, label) ->
                    val active = selected == value
                    val labelColor by animateColorAsState(
                        targetValue = when {
                            active && inverted -> palette.accentText
                            active -> palette.accent
                            else -> palette.labelSecondary
                        },
                        animationSpec = TsumugiMotion.ColorTween,
                        label = "segmentLabelColor"
                    )
                    val interaction = remember { MutableInteractionSource() }
                    Box(Modifier.width(w).height(minHeight).clip(CircleShape)
                        .selectable(
                            selected = active,
                            role = androidx.compose.ui.semantics.Role.Tab,
                            interactionSource = interaction,
                            indication = null
                        ) { onSelect(value) },
                        contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = style.copy(fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = labelColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SearchBarField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSurface: Boolean = false
) {
    val palette = LocalTsumugiPalette.current
    val shape = CircleShape

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = TsumugiSpacing.field)
            .clip(shape)
            .background(if (onSurface) palette.surfaceElevated else palette.surface)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = null,
            tint = palette.labelTertiary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = TsumugiType.body,
                    color = palette.labelSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TsumugiType.body.copy(color = palette.label),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = LocalTsumugiStrings.current.clear,
                tint = palette.labelTertiary,
                modifier = Modifier
                    .clip(CircleShape).clickable { onValueChange("") }.padding(8.dp).size(18.dp)
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    count: Int? = null,
    grouped: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val palette = LocalTsumugiPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (grouped) 6.dp else 0.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (grouped) {
            Text(
                text = buildString {
                    append(title.uppercase())
                    if (count != null) append(" · $count")
                },
                style = TsumugiType.overline,
                color = palette.labelSecondary,
                modifier = Modifier.weight(1f)
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    style = TsumugiType.headline,
                    color = palette.label,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (count != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = count.toString(),
                        style = TsumugiType.subhead,
                        color = palette.labelSecondary,
                        maxLines = 1
                    )
                }
            }
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.width(TsumugiSpacing.gap))
            Text(
                text = actionLabel,
                style = TsumugiType.subheadMedium,
                color = palette.accent,
                maxLines = 1,
                modifier = Modifier.clickable { onAction() }
            )
        }
    }
}

/**
 * Borderless tonal container with organic 24dp corners (Forma 2).
 */
@Composable
fun GroupedCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val shape = RoundedCornerShape(TsumugiRadius.lg)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.surface)
    ) {
        content()
    }
}

@Composable
fun GroupedDivider() {
    val palette = LocalTsumugiPalette.current
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = TsumugiSpacing.screen),
        thickness = 0.5.dp,
        color = palette.separator
    )
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
fun GroupedRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    value: String? = null,
    showChevron: Boolean = false,
    destructive: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    muted: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val palette = LocalTsumugiPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .heightIn(min = 52.dp).padding(horizontal = TsumugiSpacing.screen, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(TsumugiSpacing.gap))
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (destructive) palette.destructive else palette.labelSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(TsumugiSpacing.gap))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            androidx.compose.foundation.layout.FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title,
                    modifier = Modifier.align(Alignment.CenterVertically).padding(end = 8.dp),
                    style = TsumugiType.bodyMedium,
                    color = if (destructive) palette.destructive else if (muted) palette.completed else palette.label
                )
                if (!value.isNullOrBlank()) {
                    Text(value, modifier = Modifier.align(Alignment.CenterVertically),
                        style = TsumugiType.subhead, color = palette.labelSecondary)
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = TsumugiType.caption, color = palette.labelSecondary)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
        if (showChevron) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = palette.labelTertiary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * 2:3 cover tile — borderless organic surface with 16dp concentric cover radius & tactile press scale (Forma 3).
 */
@Composable
fun PosterTile(
    title: String,
    categoryTag: String,
    metaRight: String? = null,
    coverUrl: String? = null,
    mediaType: MediaType = MediaType.VIDEO,
    width: Dp = 124.dp,
    onClick: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val shape = RoundedCornerShape(TsumugiRadius.md)
    val interaction = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .width(width)
            .tsumugiPressScale(interaction)
            .clickable(interactionSource = interaction, indication = null) { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(palette.surface),
            contentAlignment = Alignment.Center
        ) {
            if (!coverUrl.isNullOrBlank()) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = mediaTypeIcon(mediaType),
                        contentDescription = null,
                        tint = palette.labelTertiary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = categoryTag.uppercase(),
                        style = TsumugiType.overline,
                        color = palette.labelSecondary
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        // Keep the shelf stable while scrolling, with spare space below the metadata.
        val captionHeight = with(androidx.compose.ui.platform.LocalDensity.current) {
            TsumugiType.subheadMedium.lineHeight.toDp() * 2 + 2.dp + TsumugiType.caption.lineHeight.toDp()
        }
        Column(Modifier.fillMaxWidth().heightIn(min = captionHeight)) {
            Text(
                text = title,
                style = TsumugiType.subheadMedium,
                color = palette.label,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = listOfNotNull(categoryTag.takeIf { it.isNotBlank() }, metaRight?.takeIf { it.isNotBlank() }).joinToString(" · "),
                style = TsumugiType.caption,
                color = palette.labelSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Clean list row with concentric rounded thumbnail.
 */
@Composable
fun EditorialListRow(
    title: String,
    categoryTag: String,
    rightMeta: String? = null,
    coverUrl: String? = null,
    mediaType: MediaType,
    onClick: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val thumbShape = RoundedCornerShape(TsumugiRadius.xs)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() }
                .padding(vertical = 10.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(thumbShape)
                    .background(palette.surface),
                contentAlignment = Alignment.Center
            ) {
                if (!coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = coverUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = mediaTypeIcon(mediaType),
                        contentDescription = null,
                        tint = palette.labelTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.width(TsumugiSpacing.gap))
            Text(
                text = title,
                style = TsumugiType.bodyMedium,
                color = palette.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = categoryTag.uppercase(),
                style = TsumugiType.micro,
                color = palette.labelSecondary
            )
            if (!rightMeta.isNullOrBlank()) {
                Spacer(Modifier.width(TsumugiSpacing.gap))
                Text(
                    text = rightMeta,
                    style = TsumugiType.caption,
                    color = palette.labelSecondary
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = palette.separator)
    }
}

/**
 * Concentric borderless Bento Continue card (24dp outer / 10dp padding / 14dp inner image).
 */
@Composable
fun ContinueTile(
    entry: ProgressEntity,
    onClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val outerShape = RoundedCornerShape(TsumugiRadius.lg)
    val innerShape = RoundedCornerShape(TsumugiRadius.md)

    Column(
        modifier = Modifier
            .width(244.dp)
            .clip(outerShape)
            .background(palette.surface)
            .clickable { onClick() }
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(innerShape)
                .background(palette.fill)
        ) {
            val img = entry.backdropUrl ?: entry.coverUrl
            if (!img.isNullOrBlank()) {
                AsyncImage(
                    model = img,
                    contentDescription = entry.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = mediaTypeIcon(entry.mediaType),
                    contentDescription = null,
                    tint = palette.labelTertiary,
                    modifier = Modifier
                        .size(26.dp)
                        .align(Alignment.Center)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(palette.badgeBg)
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Remover",
                    tint = palette.onMedia,
                    modifier = Modifier.size(14.dp)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .background(palette.onMedia.copy(.2f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction = (entry.percent / 100f).coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(palette.accent)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
            Text(
                text = entry.title,
                style = TsumugiType.bodyMedium,
                color = palette.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = entry.unitLabel,
                style = TsumugiType.caption,
                color = palette.labelSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Spring Collapsible Stacked Card Deck — borderless tonal cards.
 */
data class StackCardData(
    val id: String,
    val title: String,
    val metaLabel: String,
    val coverUrl: String? = null,
    val mediaType: MediaType = MediaType.VIDEO,
    val progressPercent: Int? = null,
    val onClick: () -> Unit,
    val onRemove: (() -> Unit)? = null
)

@Composable
fun CollapsibleCardStack(
    title: String?,
    items: List<StackCardData>,
    defaultExpanded: Boolean = true,
    expandedState: Boolean? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null
) {
    val palette = LocalTsumugiPalette.current
    var internalExpanded by androidx.compose.runtime.saveable.rememberSaveable(title) { mutableStateOf(defaultExpanded) }
    val expanded = expandedState ?: internalExpanded
    fun toggleExpanded(next: Boolean) {
        if (onExpandedChange != null) onExpandedChange(next) else internalExpanded = next
    }
    val expansion by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = TsumugiMotion.SnapFloatSpring,
        label = "stackExpansion"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { toggleExpanded(!expanded) }
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = title, style = TsumugiType.headline, color = palette.label)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = items.size.toString(),
                        style = TsumugiType.subhead,
                        color = palette.labelSecondary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (expanded) "Recolher" else "Expandir",
                        style = TsumugiType.caption,
                        color = palette.labelSecondary
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = palette.labelTertiary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        androidx.compose.ui.layout.Layout(modifier = Modifier.fillMaxWidth(), content = {
            items.forEachIndexed { index, item ->
                val isTop = index == 0
                val targetScale = if (expanded) 1f else when (index) {
                    0 -> 1f
                    1 -> 0.96f
                    2 -> 0.92f
                    else -> 0.88f
                }
                val targetAlpha = if (expanded) 1f else when (index) {
                    0 -> 1f
                    1 -> 0.65f
                    2 -> 0.35f
                    else -> 0f
                }

                val scale by animateFloatAsState(
                    targetValue = targetScale,
                    animationSpec = TsumugiMotion.SnapFloatSpring,
                    label = "cardScale_$index"
                )
                val cardAlpha by animateFloatAsState(
                    targetValue = targetAlpha,
                    animationSpec = TsumugiMotion.SnapFloatSpring,
                    label = "cardAlpha_$index"
                )

                val cardShape = RoundedCornerShape(TsumugiRadius.lg)
                val thumbShape = RoundedCornerShape(TsumugiRadius.sm)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            alpha = cardAlpha
                        }
                        .zIndex((items.size - index).toFloat())
                        .clip(cardShape)
                        .background(palette.surface)
                        .clickable(enabled = expanded || isTop) {
                            if (!expanded) toggleExpanded(true) else item.onClick()
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(thumbShape)
                            .background(palette.fill),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!item.coverUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = item.coverUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = mediaTypeIcon(item.mediaType),
                                contentDescription = null,
                                tint = palette.labelTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(Modifier.width(TsumugiSpacing.gap))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.metaLabel,
                            style = TsumugiType.caption,
                            color = palette.labelSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.title,
                            style = TsumugiType.bodyMedium,
                            color = palette.label
                        )
                        if (item.progressPercent != null) {
                            Spacer(Modifier.height(5.dp))
                            TsumugiProgressBar(
                                progress = item.progressPercent / 100f,
                                height = 3.dp,
                                trackColor = palette.surfaceElevated
                            )
                        }
                    }

                    if (item.onRemove != null && expanded) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Remover",
                            tint = palette.labelTertiary,
                            modifier = Modifier
                                .padding(horizontal = 6.dp)
                                .size(17.dp)
                                .clickable { item.onRemove.invoke() }
                        )
                    }

                    Icon(
                        imageVector = when {
                            isTop && items.size > 1 && expanded -> Icons.Outlined.ExpandLess
                            isTop && items.size > 1 -> Icons.Outlined.ExpandMore
                            else -> Icons.Outlined.ChevronRight
                        },
                        contentDescription = null,
                        tint = palette.labelSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable(enabled = isTop && items.size > 1) {
                                toggleExpanded(!expanded)
                            }
                    )
                }
            }
        }) { children, constraints ->
            val cards = children.map { it.measure(constraints.copy(minHeight = 0)) }
            val gap = 10.dp.roundToPx()
            val fullHeight = cards.sumOf { it.height } + gap * (cards.size - 1).coerceAtLeast(0)
            val foldedHeight = (cards.firstOrNull()?.height ?: 0) +
                (if (cards.size > 2) 18.dp else if (cards.size == 2) 10.dp else 0.dp).roundToPx()
            val height = foldedHeight + ((fullHeight - foldedHeight) * expansion).toInt()
            layout(constraints.maxWidth, height.coerceIn(constraints.minHeight, constraints.maxHeight)) {
                var y = 0
                cards.forEachIndexed { index, card ->
                    val foldedY = 7.dp.roundToPx() * index.coerceAtMost(2)
                    card.placeRelative(0, foldedY + ((y - foldedY) * expansion).toInt())
                    y += card.height + gap
                }
            }
        }
    }
}

@Composable
fun QuietEmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val palette = LocalTsumugiPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TsumugiRadius.lg))
            .background(palette.surface)
            .padding(vertical = 36.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(palette.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = TsumugiType.headline,
            color = palette.label,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = message,
            style = TsumugiType.subhead,
            color = palette.labelSecondary,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(palette.accent)
                    .clickable { onAction() }
                    .padding(horizontal = 22.dp, vertical = 11.dp)
            ) {
                Text(
                    text = actionLabel,
                    style = TsumugiType.subheadMedium,
                    color = palette.accentText
                )
            }
        }
    }
}

/**
 * Subtle tonal breathing pulse for Forma 2 skeleton loaders (zero harsh glare).
 */
@Composable
private fun rememberTonalPulseAlpha(): androidx.compose.runtime.State<Float> {
    val transition = rememberInfiniteTransition(label = "tonalPulse")
    val alpha = transition.animateFloat(
        initialValue = 0.52f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    return alpha
}

/**
 * Forma 2 Concentric Bento Skeleton for Garimpo loading state.
 */
@Composable
fun DiscoverBentoSkeleton(modifier: Modifier = Modifier) {
    val palette = LocalTsumugiPalette.current
    val pulse = rememberTonalPulseAlpha()
    val outerShape = RoundedCornerShape(TsumugiRadius.lg)
    val innerShape = RoundedCornerShape(TsumugiRadius.md)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .graphicsLayer { alpha = pulse.value },
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Spotlight Bento skeleton
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(outerShape)
                .background(palette.surface)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9.5f)
                    .clip(innerShape)
                    .background(palette.surfaceElevated)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(CircleShape)
                        .background(palette.surfaceElevated)
                )
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(38.dp)
                        .clip(CircleShape)
                        .background(palette.surfaceElevated)
                )
            }
        }

        // Two poster shelf skeletons
        repeat(2) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .width(136.dp)
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(palette.surface)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    repeat(3) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(2f / 3f)
                                    .clip(innerShape)
                                    .background(palette.surface)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.8f)
                                    .height(12.dp)
                                    .clip(CircleShape)
                                    .background(palette.surface)
                            )
                        }
                    }
                }
            }
        }
    }
}
