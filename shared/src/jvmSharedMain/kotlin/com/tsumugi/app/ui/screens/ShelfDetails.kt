package com.tsumugi.app.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign

@Composable
internal fun ShelfBar(title: String?, saved: Boolean, back: () -> Unit, save: () -> Unit) {
    val p = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    Row(Modifier.fillMaxWidth().statusBarsPadding().height(58.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconButton(back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, s.back, tint = p.label) }
        Text(title ?: if (s.code == "pt") "ESTANTE" else s.navLibrary.uppercase(),
            Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontSize = if (title == null) 12.sp else 17.sp, fontWeight = FontWeight.Bold,
            letterSpacing = if (title == null) 3.sp else 0.sp, color = if (title == null) p.shelfHeading else p.accent)
        IconButton(save) {
            Icon(if (saved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                if (saved) s.removeLibrary else s.save, tint = p.label)
        }
    }
}

@Composable
internal fun ShelfHeader(
    title: String, poster: Any?, neighbors: List<CatalogItem>, metadata: String, status: String,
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
        Text(title, Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp), fontFamily = FontFamily.Serif,
            fontSize = 34.sp, lineHeight = 39.sp, letterSpacing = (-1).sp, color = p.label,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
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
        if (status.isNotBlank()) Text(status, Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
            fontSize = 12.sp, color = p.labelSecondary, textAlign = TextAlign.Center)
        Row(Modifier.padding(start = 21.dp, end = 21.dp, top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            HorizontalDivider(Modifier.weight(1f), color = p.separator)
            Text("✦", Modifier.padding(horizontal = 12.dp), color = p.accent, fontSize = 17.sp)
            HorizontalDivider(Modifier.weight(1f), color = p.separator)
        }
    }
}

@Composable
internal fun ShelfSummary(subtitle: String?, description: String?, expanded: Boolean, toggle: () -> Unit, collect: () -> Unit) {
    val p = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    Column(Modifier.fillMaxWidth().padding(start = 21.dp, end = 21.dp, top = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (description.isNullOrBlank()) "" else s.synopsis, Modifier.weight(1f), fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = p.label)
            TextButton(collect) {
                Icon(Icons.AutoMirrored.Outlined.Label, null, Modifier.size(18.dp), tint = p.accent)
                Text(s.collectionsLabel, Modifier.padding(start = 6.dp), color = p.accent)
            }
        }
        if (!subtitle.isNullOrBlank()) Text(subtitle, style = TsumugiType.subhead, color = p.accent)
        HorizontalDivider(color = p.labelSecondary.copy(alpha = .26f))
        if (!description.isNullOrBlank()) {
            Column(Modifier.clickable(onClick = toggle)) {
                Text(description, style = TsumugiType.body, fontFamily = FontFamily.Serif, lineHeight = 23.sp,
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
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(thickness = 2.dp, color = if (selected) p.accent else Color.Transparent)
            }
        }
    }
}

@Composable
internal fun RelatedShelf(
    catalogs: List<String>, active: String, label: String, results: List<CatalogItem>,
    loading: Boolean, failed: Boolean, select: (String) -> Unit, expand: () -> Unit,
    retry: () -> Unit, open: (MediaType, String) -> Unit, malLink: String?
) {
    val p = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Column(Modifier.padding(horizontal = 21.dp)) {
            Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(s.similarTitles, Modifier.weight(1f), fontFamily = FontFamily.Serif, fontSize = 23.sp,
                    fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold, color = p.label)
                Row(Modifier.clickable(onClick = expand).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.seeAll, color = p.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.padding(start = 5.dp).size(16.dp), tint = p.accent)
                }
            }
            CatalogTabs(catalogs, active, select)
            if (active != "AniList") Text(label, style = TsumugiType.caption, color = p.labelSecondary)
            when {
                loading -> LinearProgressIndicator(Modifier.fillMaxWidth(), color = p.accent, trackColor = p.fill)
                failed -> Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = retry) { Text(s.loadError + " · " + s.refresh, color = p.accent) }
                    if (malLink != null) OpenMal(malLink)
                }
                results.isEmpty() -> Text(s.noResults, color = p.labelSecondary, style = TsumugiType.caption)
            }
        }
        if (results.isNotEmpty()) LazyRow(contentPadding = PaddingValues(horizontal = 21.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(results, key = { it.id }) { book ->
                Column(Modifier.width(111.dp).clickable { open(book.type, book.id) }) {
                    AsyncImage(CoverFiles.display(book.id, book.coverUrl), null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(155.dp).clip(RoundedCornerShape(6.dp)).background(p.surface))
                    Text(book.title, Modifier.padding(top = 6.dp), fontFamily = FontFamily.Serif, fontSize = 14.sp,
                        lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = p.label, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                }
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
