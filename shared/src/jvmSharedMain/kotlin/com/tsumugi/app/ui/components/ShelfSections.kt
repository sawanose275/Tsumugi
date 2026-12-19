package com.tsumugi.app.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.TsumugiType

@Composable
internal fun ShelfSection(label: String, count: Int?, modifier: Modifier = Modifier) {
    val p = LocalTsumugiPalette.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, style = TsumugiType.section.copy(fontSize = 19.sp, lineHeight = 24.sp),
            color = p.label)
        if (count != null) Text(count.toString(), style = TsumugiType.caption, color = p.accent)
        HorizontalDivider(Modifier.weight(1f), color = p.borderStrong)
        Text("✦", color = p.accent, fontSize = 15.sp)
    }
}

@Composable
internal fun <T> ShelfFilters(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val p = LocalTsumugiPalette.current
    Box(Modifier.fillMaxWidth()) {
        HorizontalDivider(Modifier.align(Alignment.BottomCenter), color = p.separator)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            options.forEach { (key, label) ->
                val active = selected == key
                Column(Modifier.width(IntrinsicSize.Max).selectable(active, role = Role.Tab) { onSelect(key) }) {
                    Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                        Text(label, style = TsumugiType.subheadMedium, color = if (active) p.accent else p.labelSecondary)
                    }
                    HorizontalDivider(thickness = 2.dp, color = if (active) p.accent else Color.Transparent)
                }
            }
        }
    }
}

@Composable
internal fun ShelfEmptyState(
    icon: ImageVector, title: String, message: String, actionLabel: String, onAction: () -> Unit
) {
    val p = LocalTsumugiPalette.current
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(150.dp, 104.dp), contentAlignment = Alignment.Center) {
            for (side in listOf(-1, 1)) {
                Box(Modifier.offset((side * 30).dp, 6.dp).rotate(side * 16f).size(56.dp, 74.dp)
                    .clip(shape).background(p.accentSoft).border(1.dp, p.accent.copy(.24f), shape))
            }
            Box(Modifier.size(68.dp, 90.dp).clip(shape).background(p.surface).border(1.dp, p.accent.copy(.55f), shape),
                contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = p.accent, modifier = Modifier.size(30.dp))
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = TsumugiType.section,
            color = p.label, textAlign = TextAlign.Center)
        if (message.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(message, Modifier.widthIn(max = 300.dp), style = TsumugiType.subhead,
                color = p.labelSecondary, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(22.dp))
        TsumugiPrimaryButton(label = actionLabel, onClick = onAction)
    }
}
