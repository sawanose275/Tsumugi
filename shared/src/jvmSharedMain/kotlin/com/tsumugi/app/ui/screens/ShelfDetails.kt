package com.tsumugi.app.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.tsumugi.app.data.local.CoverFiles
import com.tsumugi.app.data.model.CatalogItem
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.ui.theme.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign

@Composable
internal fun ShelfBar(title: String?, saved: Boolean, back: () -> Unit, onBookmark: () -> Unit) {
    val p = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    Row(Modifier.fillMaxWidth().statusBarsPadding().height(58.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, s.back, tint = p.label) }
        Text(title ?: if (s.code == "pt") "Estante" else s.navLibrary.uppercase(),
            Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontSize = if (title == null) 12.sp else 17.sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp, color = if (title == null) p.shelfHeading else p.accent)
        IconButton(onBookmark) {
            Icon(if (saved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                if (saved) s.collectionsLabel else s.save, tint = p.label)
        }
    }
}

@Composable
internal fun ShelfHeader(
    title: String, poster: Any?, neighbors: List<CatalogItem>, metadata: String, status: String, rating: String?,
    action: String, video: Boolean, shortcut: String, viewCover: () -> Unit,
    open: (MediaType, String) -> Unit, start: () -> Unit, jump: () -> Unit
) {
    val p = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (poster != null) BoxWithConstraints(Modifier.fillMaxWidth().height(242.dp), contentAlignment = Alignment.Center) {
            val offset = minOf(104.dp, maxWidth / 2 - 74.dp)
            neighbors.filter { !it.coverUrl.isNullOrBlank() }.take(2).forEachIndexed { i, item ->
                val side = if (i == 0) -1 else 1
                val shape = RoundedCornerShape(5.dp)
                AsyncImage(CoverFiles.display(item.id, item.coverUrl), item.title, contentScale = ContentScale.Crop,
                    modifier = Modifier.offset(x = offset * side, y = 9.dp).rotate(side * 12f)
                        .size(113.dp, 163.dp).shadow(9.dp, shape).clip(shape).clickable { open(item.type, item.id) })
            }
            val shape = RoundedCornerShape(6.dp)
            AsyncImage(poster, title, contentScale = ContentScale.Crop,
                modifier = Modifier.size(159.dp, 228.dp).shadow(16.dp, shape).clip(shape)
                    .background(p.surface).clickable(onClickLabel = s.viewCover, onClick = viewCover))
        }
        Text(title, Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp), style = TsumugiType.display,
            color = p.label, textAlign = TextAlign.Center)
        if (metadata.isNotBlank()) Text(metadata, Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp),
            color = p.labelSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        Row(Modifier.padding(start = 25.dp, end = 25.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            com.tsumugi.app.ui.components.TsumugiPrimaryButton(
                label = action, onClick = start, modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                icon = if (video) Icons.Outlined.PlayArrow else Icons.AutoMirrored.Outlined.MenuBook
            )
            Spacer(Modifier.width(10.dp))
            IconButton(jump, Modifier.size(52.dp).border(1.dp, p.accent.copy(.42f), CircleShape)) {
                Icon(Icons.AutoMirrored.Outlined.List, shortcut, tint = p.accent)
            }
        }
        val statusModifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp)
        if (rating != null) {
            Row(statusModifier, verticalAlignment = Alignment.CenterVertically) {
                Text(status, Modifier.weight(1f), fontSize = 12.sp, color = p.labelSecondary, textAlign = TextAlign.End)
                Text("·", Modifier.padding(horizontal = 12.dp), fontSize = 12.sp, color = p.labelSecondary)
                Text("★ $rating", Modifier.weight(1f), fontSize = 12.sp, color = p.labelSecondary, textAlign = TextAlign.Start)
            }
        } else {
            Text(status, statusModifier, fontSize = 12.sp, color = p.labelSecondary, textAlign = TextAlign.Center)
        }
        Row(Modifier.padding(start = 21.dp, end = 21.dp, top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            HorizontalDivider(Modifier.weight(1f), color = p.separator)
            Text("✦", Modifier.padding(horizontal = 12.dp), color = p.accent, fontSize = 17.sp)
            HorizontalDivider(Modifier.weight(1f), color = p.separator)
        }
    }
}

@Composable
internal fun ShelfSummary(subtitle: String?, description: String?, expanded: Boolean, toggle: () -> Unit, onSimilar: (() -> Unit)?) {
    if (description.isNullOrBlank() && subtitle.isNullOrBlank() && onSimilar == null) return
    val p = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    Column(Modifier.fillMaxWidth().padding(start = 21.dp, end = 21.dp, top = 16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!description.isNullOrBlank()) {
                Text(s.synopsis, style = TsumugiType.section, color = p.label)
            }
            Spacer(Modifier.weight(1f))
            if (onSimilar != null) {
                TextButton(onClick = onSimilar, contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Text(s.similarTitles, color = p.accent, style = TsumugiType.subheadMedium)
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(18.dp), tint = p.accent)
                }
            }
        }
        if (!subtitle.isNullOrBlank()) Text(subtitle, style = TsumugiType.subhead, color = p.accent)
        if (!description.isNullOrBlank()) HorizontalDivider(color = p.labelSecondary.copy(alpha = .26f))
        if (!description.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Column(Modifier.clickable(onClick = toggle)) {
                Text(description, style = TsumugiType.body, lineHeight = 23.sp,
                    color = p.label, maxLines = if (expanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis)
                if (description.length > 110 || description.lines().size > 4)
                    Text(if (expanded) s.readLess else s.readMore, Modifier.padding(top = 6.dp),
                        style = TsumugiType.subheadMedium, color = p.accent)
            }
        }
    }
}

@Composable
internal fun CatalogTabs(catalogs: List<String>, active: String, select: (String) -> Unit) {
    if (catalogs.size < 2) return
    val p = LocalTsumugiPalette.current
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        catalogs.forEach { name ->
            val selected = name == active
            Column(Modifier.width(IntrinsicSize.Max).clickable { select(name) }.padding(vertical = 9.dp)) {
                Text(name, color = if (selected) p.accent else p.labelSecondary, fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(thickness = 2.dp, color = if (selected) p.accent else Color.Transparent)
            }
        }
    }
}

@Composable
internal fun OpenMal(url: String) {
    val context = com.tsumugi.app.platform.LocalAppContext.current
    TextButton(onClick = { com.tsumugi.app.platform.platformOpenExternalUrl(context, url) }) {
        Text("MyAnimeList ↗", color = LocalTsumugiPalette.current.accent)
    }
}
