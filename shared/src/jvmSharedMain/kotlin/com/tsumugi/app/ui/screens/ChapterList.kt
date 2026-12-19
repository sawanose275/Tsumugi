package com.tsumugi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tsumugi.app.data.local.ProgressEntity
import com.tsumugi.app.data.local.UnitStateEntity
import com.tsumugi.app.ui.theme.*

private val sourceCredit = Regex("""(?is)\s*\(\s*(?:source|fonte)\s*:\s*[^()]+\)\s*$""")

internal fun synopsisText(text: String?) = text?.replace(sourceCredit, "")?.trimEnd()

internal fun completedUnits(states: List<UnitStateEntity>, progress: ProgressEntity?): Set<String> {
    val ids = states.filter { it.completed }.mapTo(mutableSetOf()) { it.unitId }
    val id = progress?.chapterId ?: return ids
    val saved = states.firstOrNull { it.unitId == id }
    // Older backups may have the final page without a matching unit record.
    if (progress.percent == 100 && progress.duration > 0 && progress.position == progress.duration - 1 &&
        (saved == null || saved.updatedAt < progress.updatedAt)) ids.add(id)
    return ids
}

internal fun currentReadingPage(id: String, saved: UnitStateEntity?, progress: ProgressEntity?): Long? {
    if (progress == null || progress.chapterId != id || saved?.completed == true) return null
    if (saved != null && saved.updatedAt > progress.updatedAt) return null
    return progress.position + 1
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChapterToolbar(
    count: Int?, sources: List<Pair<String, String>>, selected: String?, sourceCount: (String) -> Int,
    select: (String) -> Unit, ascending: Boolean, sort: () -> Unit, checking: Boolean,
    downloads: @Composable () -> Unit
) {
    val p = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    var expanded by remember { mutableStateOf(false) }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(Modifier.align(Alignment.CenterVertically).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(s.chapters, style = TsumugiType.section, color = p.label)
            if (count != null) Text(count.toString(), Modifier.padding(start = 8.dp), style = TsumugiType.caption, color = p.labelSecondary)
            if (checking) CircularProgressIndicator(Modifier.padding(start = 6.dp).size(14.dp), strokeWidth = 1.5.dp, color = p.accent)
        }
        Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically) {
            if (sources.isNotEmpty()) {
                Box(Modifier.widthIn(max = 200.dp)) {
                    Row(Modifier.clip(CircleShape).background(p.accentSoft).clickable { expanded = true }
                        .padding(start = 12.dp, end = 7.dp, top = 9.dp, bottom = 9.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(sources.firstOrNull { it.first == selected }?.second ?: s.sources, Modifier.weight(1f, fill = false),
                            style = TsumugiType.caption, color = p.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Outlined.ExpandMore, s.sources, tint = p.accent, modifier = Modifier.size(17.dp))
                    }
                    DropdownMenu(expanded, { expanded = false }, containerColor = p.surfaceElevated, shape = RoundedCornerShape(18.dp)) {
                        sources.forEach { (id, name) ->
                            DropdownMenuItem(
                                text = { Text(name, color = if (id == selected) p.accent else p.label) },
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(sourceCount(id).toString(), style = TsumugiType.caption, color = p.labelSecondary)
                                        if (id == selected) Icon(Icons.Outlined.Check, null, Modifier.padding(start = 6.dp).size(16.dp), tint = p.accent)
                                    }
                                },
                                onClick = { expanded = false; select(id) }
                            )
                        }
                    }
                }
            }
            if (count != null && count > 1) {
                IconButton(sort, Modifier.size(42.dp)) {
                    Icon(if (ascending) Icons.Outlined.ArrowUpward else Icons.Outlined.ArrowDownward,
                        s.sortOrder, Modifier.size(20.dp), tint = p.labelSecondary)
                }
            }
            downloads()
        }
    }
}

@Composable
internal fun ChapterLine(
    title: String, edition: String?, read: Boolean, page: Long?,
    toggle: () -> Unit, open: () -> Unit, download: @Composable () -> Unit
) {
    val p = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val pt = s.code == "pt"
    val action = if (read) {
        if (pt) "Marcar como não lido" else "Mark unread"
    } else if (pt) "Marcar como lido" else "Mark read"
    val status = when {
        read -> if (pt) "Lido" else "Read"
        page != null -> "${s.page} $page"
        else -> if (pt) "Não lido" else "Unread"
    }
    Row(Modifier.fillMaxWidth().then(if (page != null) Modifier.background(p.activeRow) else Modifier)
        .clickable(onClick = open).semantics { stateDescription = status }
        .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(toggle, Modifier.size(48.dp)) {
            when {
                read -> Icon(Icons.Outlined.Check, action, Modifier.size(18.dp), tint = p.completed)
                page != null -> Icon(Icons.Outlined.Bookmark, action, Modifier.size(16.dp), tint = p.accent)
                else -> Icon(Icons.Outlined.RadioButtonUnchecked, action, Modifier.size(13.dp), tint = p.labelTertiary)
            }
        }
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(title, style = TsumugiType.coverTitle, color = if (read) p.completed else p.label,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!edition.isNullOrBlank()) Text(edition, style = TsumugiType.caption, color = p.labelSecondary)
        }
        if (page != null) Text(if (pt) "Pág. $page" else status, Modifier.padding(start = 6.dp, end = 4.dp),
            style = TsumugiType.caption, color = p.accent)
        Box(Modifier.widthIn(min = 48.dp), contentAlignment = Alignment.Center) { download() }
    }
}
