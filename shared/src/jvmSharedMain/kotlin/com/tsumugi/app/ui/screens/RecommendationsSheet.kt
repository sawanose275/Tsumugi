package com.tsumugi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.local.CoverFiles
import com.tsumugi.app.data.model.*
import com.tsumugi.app.ui.components.TsumugiFilterPill
import com.tsumugi.app.ui.components.TsumugiSheetHeader
import com.tsumugi.app.ui.components.QuietEmptyState
import com.tsumugi.app.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecommendationsSheet(
    c: TsumugiContainer,
    title: String,
    provider: String,
    loading: Boolean,
    results: List<CatalogItem>,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    open: (MediaType, String) -> Unit,
    catalogs: List<String>,
    active: String,
    select: (String) -> Unit,
    failed: Boolean,
    malLink: String?
) {
    val s = LocalTsumugiStrings.current
    val p = LocalTsumugiPalette.current
    val library by remember(c) { c.database.libraryDao().observeAll() }.collectAsState(initial = emptyList())
    val known = remember(library) { library.map { it.id }.toSet() }
    var hide by remember { mutableStateOf(false) }
    val savedNames = remember(library) { library.map { it.type to folded(it.title) }.toSet() }
    fun saved(item: CatalogItem) = item.id in known || (item.type to folded(item.title)) in savedNames
    val visible = results.filter { c.catalogRepo.allowed(it) && (!hide || !saved(it)) }

    ModalBottomSheet(
        onDismissRequest = onClose,
        containerColor = p.surface,
        contentColor = p.label,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(108.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = TsumugiSpacing.sheet, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TsumugiSheetHeader(
                        title = "${s.similarTitles} · $title",
                        actionLabel = if (!loading) s.refresh else null,
                        onAction = onRetry
                    )
                    CatalogTabs(catalogs, active, select)
                    Text(provider, style = TsumugiType.caption, color = p.labelSecondary)
                    if (failed && malLink != null) OpenMal(malLink)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TsumugiFilterPill(
                            label = s.excludeLibrary,
                            selected = hide,
                            onSurface = true,
                            onClick = { hide = !hide }
                        )
                    }
                    if (loading) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            color = p.accent,
                            trackColor = p.surfaceElevated
                        )
                    } else if (visible.isEmpty()) {
                        QuietEmptyState(
                            icon = Icons.Outlined.Explore,
                            title = if (failed) s.loadError else if (results.isEmpty()) s.noResults else s.allSaved,
                            message = provider
                        )
                    }
                }
            }
            items(visible, key = { it.id }) { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(TsumugiRadius.md))
                        .clickable { onClose(); open(item.type, item.id) }
                        .padding(bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AsyncImage(
                        model = CoverFiles.display(item.id, item.coverUrl),
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth().aspectRatio(0.7f)
                            .clip(RoundedCornerShape(TsumugiRadius.sm))
                            .background(p.surfaceElevated)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = item.title,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                            style = TsumugiType.bodyMedium,
                            color = p.label,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = listOfNotNull(
                            item.year,
                            item.genres.take(2).joinToString(" · ").ifBlank { null },
                            if (saved(item)) s.saved else null
                        ).joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
                                style = TsumugiType.caption,
                                color = p.labelSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
