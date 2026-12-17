package com.tsumugi.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tsumugi.app.data.model.LibraryViewMode
import com.tsumugi.app.ui.components.TsumugiFilterPill
import com.tsumugi.app.ui.components.SlidingSegmentedControl
import com.tsumugi.app.ui.theme.*

/**
 * Forma 3 borderless tonal quick-toggle tile used in Organize sheet (Filter quick toggles & View modes).
 * Zero 1dp borders — tonal elevation + soft accent tint + clean active dot.
 */
@Composable
internal fun LibraryQuickTile(
    title: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    role: Role = Role.Checkbox,
    onClick: () -> Unit
) {
    val p = LocalTsumugiPalette.current
    val shape = RoundedCornerShape(TsumugiRadius.md)
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (selected) p.accentSoft else p.surfaceElevated,
        animationSpec = TsumugiMotion.ColorTween,
        label = "quickTileBg"
    )
    val ink by animateColorAsState(
        targetValue = if (selected) p.accent else p.label,
        animationSpec = TsumugiMotion.ColorTween,
        label = "quickTileInk"
    )
    Row(
        modifier = modifier
            .tsumugiPressScale(interaction, pressedScale = 0.97f)
            .clip(shape)
            .background(bg)
            .selectable(
                selected = selected,
                role = role,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = ink, modifier = Modifier.size(18.dp))
        }
        Text(
            text = title,
            style = TsumugiType.subheadMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(p.accent)
            )
        }
    }
}

/**
 * Forma 3 wrapping borderless full-pill choices (Status, Source, etc.) inside Organize sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> LibraryPillChoices(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (value, title) ->
            TsumugiFilterPill(
                label = title,
                selected = value == selected,
                onSurface = true,
                onClick = { onSelect(value) }
            )
        }
    }
}

@Composable
internal fun LayoutChoices(mode: LibraryViewMode, onSelect: (LibraryViewMode) -> Unit) {
    val s = LocalTsumugiStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LibraryViewMode.entries.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { option ->
                    val icon = when (option) {
                        LibraryViewMode.GRID -> Icons.Outlined.GridView
                        LibraryViewMode.COMPACT -> Icons.Outlined.Apps
                        LibraryViewMode.LIST -> Icons.AutoMirrored.Outlined.ViewList
                        LibraryViewMode.STACK -> Icons.Outlined.Layers
                    }
                    LibraryQuickTile(
                        title = s.label(option),
                        selected = mode == option,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        icon = icon,
                        role = Role.RadioButton
                    ) { onSelect(option) }
                }
            }
        }
    }
}

@Composable
internal fun GridControls(
    columns: Int,
    rows: Int,
    reorderMode: Boolean,
    setColumns: (Int) -> Unit,
    setRows: (Int) -> Unit
) {
    val s = LocalTsumugiStrings.current
    val p = LocalTsumugiPalette.current
    val options = (1..4).map { it to it.toString() }
    if (!reorderMode) {
        Text(s.columns.uppercase(), style = TsumugiType.overline, color = p.labelSecondary)
        SlidingSegmentedControl(options = options, selected = columns, onSelect = setColumns, onSurface = true)
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TsumugiRadius.md))
            .background(p.bg)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(s.columns.uppercase(), style = TsumugiType.overline, color = p.labelSecondary)
            SlidingSegmentedControl(
                options = options,
                selected = columns,
                onSelect = setColumns,
                compact = true
            )
            Spacer(Modifier.height(2.dp))
            Text(s.rows.uppercase(), style = TsumugiType.overline, color = p.labelSecondary)
            SlidingSegmentedControl(
                options = options,
                selected = rows,
                onSelect = setRows,
                compact = true
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(
                modifier = Modifier
                    .size(68.dp, 98.dp)
                    .clip(RoundedCornerShape(TsumugiRadius.sm))
                    .background(p.surface)
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                repeat(rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        repeat(columns) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(p.accent.copy(alpha = 0.55f))
                            )
                        }
                    }
                }
            }
            Text("$columns × $rows", style = TsumugiType.caption, color = p.accent)
        }
    }
}
