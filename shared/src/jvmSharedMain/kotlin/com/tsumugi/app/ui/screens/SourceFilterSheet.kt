package com.tsumugi.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.tsumugi.app.data.extensions.*
import com.tsumugi.app.ui.components.TsumugiPrimaryButton
import com.tsumugi.app.ui.components.TsumugiSheetHeader
import com.tsumugi.app.ui.components.TsumugiTextField
import com.tsumugi.app.ui.components.SearchBarField
import com.tsumugi.app.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SourceFilterSheet(
    fields: List<FilterField>, current: Picks, onClose: () -> Unit,
    valid: (Picks) -> Boolean, onApply: (Picks) -> Unit
) {
    val s = LocalTsumugiStrings.current
    val p = LocalTsumugiPalette.current
    var draft by remember { mutableStateOf(current) }
    var search by remember { mutableStateOf("") }
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.surface,
        contentColor = p.label,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = TsumugiSpacing.sheet)
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TsumugiSheetHeader(
                title = s.filter,
                actionLabel = if (draft.isNotEmpty() || search.isNotEmpty()) s.clear else null,
                onAction = { draft = emptyMap(); search = ""; expanded.clear() }
            )
            SearchBarField(search, { search = it }, s.search, onSurface = true)
            val term = search.trim()
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().animateContentSize(TsumugiMotion.SizeSpring),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                fun LazyListScope.render(field: FilterField, depth: Int, matchParent: Boolean) {
                    val value = draft[field.key] ?: field.initial
                    val matches = matchParent || field.name.contains(term, true)
                    val open = expanded[field.key] == true || term.isNotEmpty()
                    val indent = Modifier.padding(start = (depth.coerceAtMost(3) * 12).dp)
                    fun change(next: String) {
                        draft = if (next == field.initial) draft - field.key else draft + (field.key to next)
                    }
                    when (field.kind) {
                        FieldKind.LINE, FieldKind.HEADER -> if (matches) item {
                            if (field.kind == FieldKind.LINE) {
                                HorizontalDivider(color = p.separator, thickness = 0.5.dp, modifier = Modifier.padding(vertical = 4.dp))
                            }
                            if (field.name.isNotBlank()) {
                                Text(
                                    text = field.name.uppercase(),
                                    modifier = indent.padding(top = 6.dp, bottom = 2.dp),
                                    style = TsumugiType.overline,
                                    color = p.labelSecondary
                                )
                            }
                        }
                        FieldKind.GROUP, FieldKind.SELECT, FieldKind.SORT -> {
                            val group = field.kind == FieldKind.GROUP
                            if (!matches && !field.matches(term)) return
                            val sorting = field.kind == FieldKind.SORT
                            val index = value.substringBefore(':').toIntOrNull()
                            val count = draft.keys.count { it.startsWith(field.key + "/") }
                            val summary = if (group) count.takeIf { it > 0 }?.toString().orEmpty()
                            else index?.let { field.choices.getOrNull(it) }?.let {
                                it + if (!sorting) "" else if (value.endsWith(":true")) " ↑" else " ↓"
                            } ?: s.sortDefault
                            item {
                                Row(
                                    modifier = indent
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(TsumugiRadius.md))
                                        .background(p.bg)
                                        .clickable { expanded[field.key] = !open }
                                        .padding(horizontal = 14.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(field.name.ifBlank { s.sortOrder }, style = TsumugiType.bodyMedium, color = p.label)
                                        if (summary.isNotEmpty()) {
                                            Text(summary, style = TsumugiType.caption, color = p.accent)
                                        }
                                    }
                                    Icon(
                                        imageVector = if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                        contentDescription = null,
                                        tint = p.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (open && group) field.children.forEach { render(it, depth + 1, matches) }
                            if (open && !group) {
                                if (field.initial.isEmpty()) item {
                                    Row(
                                        modifier = indent
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(TsumugiRadius.sm))
                                            .clickable { change("") }
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(s.sortDefault, style = TsumugiType.subhead, color = p.labelSecondary)
                                    }
                                }
                                itemsIndexed(field.choices) { i, label ->
                                    if (matches || label.contains(term, true)) {
                                        val selected = index == i
                                        val sortAsc = value.endsWith(":true")
                                        Row(
                                            modifier = indent
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(TsumugiRadius.sm))
                                                .background(if (selected) p.accentSoft else p.surfaceElevated.copy(alpha = 0.45f))
                                                .clickable {
                                                    if (sorting) change("$i:${selected && !sortAsc}")
                                                    else {
                                                        change(i.toString())
                                                        expanded[field.key] = false
                                                    }
                                                }
                                                .padding(horizontal = 14.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                modifier = Modifier.weight(1f),
                                                style = TsumugiType.subheadMedium,
                                                color = if (selected) p.accent else p.label
                                            )
                                            if (selected) {
                                                Icon(
                                                    imageVector = when {
                                                        !sorting -> Icons.Outlined.Check
                                                        sortAsc -> Icons.Outlined.ArrowUpward
                                                        else -> Icons.Outlined.ArrowDownward
                                                    },
                                                    contentDescription = null,
                                                    tint = p.accent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        FieldKind.CHECK, FieldKind.TRI -> if (matches) item {
                            val tri = field.kind == FieldKind.TRI
                            val mark = if (tri) value.toInt() else if (value.toBoolean()) 1 else 0
                            Row(
                                modifier = indent
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(TsumugiRadius.sm))
                                    .background(
                                        when (mark) {
                                            1 -> p.accentSoft
                                            2 -> p.destructive.copy(alpha = 0.14f)
                                            else -> p.bg
                                        }
                                    )
                                    .clickable {
                                        change(if (tri) ((mark + 1) % 3).toString() else (!value.toBoolean()).toString())
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = field.name,
                                    modifier = Modifier.weight(1f),
                                    style = TsumugiType.bodyMedium,
                                    color = when (mark) {
                                        1 -> p.accent
                                        2 -> p.destructive
                                        else -> p.label
                                    }
                                )
                                Icon(
                                    imageVector = when (mark) {
                                        1 -> Icons.Outlined.CheckCircle
                                        2 -> Icons.Outlined.Cancel
                                        else -> Icons.Outlined.RadioButtonUnchecked
                                    },
                                    contentDescription = null,
                                    tint = when (mark) {
                                        1 -> p.accent
                                        2 -> p.destructive
                                        else -> p.labelTertiary
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        FieldKind.TEXT, FieldKind.YEAR -> if (matches) item(key = field.key) {
                            TsumugiTextField(
                                value = value,
                                onValueChange = { next ->
                                    if (field.kind != FieldKind.YEAR || (next.length <= 4 && next.all(Char::isDigit))) change(next)
                                },
                                label = field.name,
                                placeholder = field.name,
                                onSurface = true,
                                modifier = indent.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
                fields.forEach { render(it, 0, false) }
                if (term.isNotEmpty() && fields.none { it.matches(term) }) {
                    item {
                        Text(s.noResults, style = TsumugiType.subhead, color = p.labelSecondary, modifier = Modifier.padding(12.dp))
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = p.separator)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(p.surfaceElevated)
                        .clickable { onClose() }
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(s.cancel, style = TsumugiType.subheadMedium, color = p.labelSecondary)
                }
                TsumugiPrimaryButton(
                    label = if (draft.isEmpty()) s.apply else "${s.apply} (${draft.size})",
                    enabled = valid(draft),
                    modifier = Modifier.weight(1f),
                    onClick = { onApply(draft) }
                )
            }
        }
    }
}

private fun FilterField.matches(term: String): Boolean =
    name.contains(term, true) || choices.any { it.contains(term, true) } || children.any { it.matches(term) }
