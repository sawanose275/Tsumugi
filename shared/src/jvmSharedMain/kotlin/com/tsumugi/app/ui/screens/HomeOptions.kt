package com.tsumugi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.tsumugi.app.data.model.AppSettings
import com.tsumugi.app.ui.components.TsumugiPrimaryButton
import com.tsumugi.app.ui.components.TsumugiSheetHeader
import com.tsumugi.app.ui.components.TsumugiSwitchRow
import com.tsumugi.app.ui.components.GroupedDivider
import com.tsumugi.app.ui.theme.*
import kotlinx.coroutines.delay

internal data class HomeLabels(
    val edit: String, val size: String, val motion: String, val goal: String,
    val streak: String, val remaining: String, val details: String, val dismiss: String,
    val restore: String, val week: String, val shortcuts: String, val next: String
)

internal fun homeLabels(code: String) = when (code) {
    "pt" -> HomeLabels("Personalizar início","Tamanho das capas","Animação","Meta de capítulos","Dias seguidos","restantes","Ver detalhes","Remover do início","Restaurar obras ocultas","Últimos 7 dias","Atalhos","Baixar próximo")
    "es" -> HomeLabels("Personalizar inicio","Tamaño de portada","Animación","Meta de capítulos","Días seguidos","restantes","Ver detalles","Quitar del inicio","Restaurar títulos","Últimos 7 días","Accesos","Descargar siguiente")
    "fr" -> HomeLabels("Personnaliser l’accueil","Taille des couvertures","Animation","Objectif de chapitres","Jours de suite","restantes","Détails","Masquer de l’accueil","Restaurer les titres","7 derniers jours","Raccourcis","Télécharger la suite")
    "de" -> HomeLabels("Startseite anpassen","Covergröße","Animation","Kapitelziel","Tage in Folge","übrig","Details","Ausblenden","Titel wiederherstellen","Letzte 7 Tage","Verknüpfungen","Nächste laden")
    "ja" -> HomeLabels("ホームを編集","表紙サイズ","アニメーション","目標話数","連続日数","残り","詳細","ホームから削除","非表示の作品を戻す","過去7日間","ショートカット","次をダウンロード")
    "zh" -> HomeLabels("自定义首页","封面大小","动画","章节目标","连续天数","剩余","详情","从首页移除","恢复隐藏作品","最近7天","快捷方式","下载下一集")
    else -> HomeLabels("Customize home","Cover size","Animation","Chapter goal","Day streak","left","Details","Remove from home","Restore hidden titles","Last 7 days","Shortcuts","Download next")
}

internal fun AppSettings.orderedHome() = (homeOrder + AppSettings().homeOrder).distinct().filter { it in AppSettings().homeOrder }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomePanel(title: String, close: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    val palette = LocalTsumugiPalette.current
    ModalBottomSheet(
        onDismissRequest = close,
        containerColor = palette.surface,
        contentColor = palette.label,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TsumugiSpacing.sheet)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TsumugiSheetHeader(title = title)
            body()
        }
    }
}

@Composable
internal fun HomeOptions(p: AppSettings, close: () -> Unit, save: (AppSettings) -> Unit) {
    val s = LocalTsumugiStrings.current
    val l = homeLabels(s.code)
    val palette = LocalTsumugiPalette.current
    val sections = mapOf(
        "books" to s.readingShelf,
        "videos" to s.watchingShelf,
        "updates" to s.updates,
        "activity" to s.stats,
        "links" to l.shortcuts
    )
    val order = p.orderedHome()
    HomePanel(l.edit, close) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(TsumugiRadius.md))
                .background(palette.bg)
        ) {
            order.forEachIndexed { i, key ->
                val visible = key !in p.homeHidden
                fun move(index: Int) {
                    save(p.copy(homeOrder = order.toMutableList().apply { removeAt(i); add(index, key) }))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            save(p.copy(homeHidden = if (visible) p.homeHidden + key else p.homeHidden - key))
                        }
                        .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = visible,
                        onCheckedChange = { save(p.copy(homeHidden = if (visible) p.homeHidden + key else p.homeHidden - key)) },
                        colors = CheckboxDefaults.colors(
                            checkedColor = palette.accent,
                            uncheckedColor = palette.labelSecondary,
                            checkmarkColor = palette.accentText
                        )
                    )
                    Text(sections.getValue(key), modifier = Modifier.weight(1f), style = TsumugiType.bodyMedium, color = palette.label)
                    IconButton({ move(i - 1) }, enabled = i > 0) {
                        Icon(Icons.Outlined.ArrowUpward, s.moveUp, tint = if (i > 0) palette.labelSecondary else palette.labelTertiary.copy(0.35f))
                    }
                    IconButton({ move(i + 1) }, enabled = i < order.lastIndex) {
                        Icon(Icons.Outlined.ArrowDownward, s.moveDown, tint = if (i < order.lastIndex) palette.labelSecondary else palette.labelTertiary.copy(0.35f))
                    }
                }
                if (i < order.lastIndex) GroupedDivider()
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(TsumugiRadius.md))
                .background(palette.bg)
        ) {
            TsumugiSwitchRow("3D", p.homeDepth) { save(p.copy(homeDepth = it)) }
            GroupedDivider()
            @Composable fun step(label: String, value: Int, range: IntRange, change: (Int) -> Unit) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = TsumugiSpacing.screen, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, modifier = Modifier.weight(1f), style = TsumugiType.bodyMedium, color = palette.label)
                    IconButton({ change(value - 1) }, enabled = value > range.first) {
                        Icon(Icons.Outlined.Remove, "− $label", tint = if (value > range.first) palette.label else palette.labelTertiary.copy(0.35f))
                    }
                    Text(value.toString(), style = TsumugiType.subheadMedium, color = palette.accent)
                    IconButton({ change(value + 1) }, enabled = value < range.last) {
                        Icon(Icons.Outlined.Add, "+ $label", tint = if (value < range.last) palette.label else palette.labelTertiary.copy(0.35f))
                    }
                }
            }
            step(l.size, p.homeSize + 1, 1..3) { save(p.copy(homeSize = it - 1)) }
            GroupedDivider()
            step(l.motion, p.homeMotion, 0..2) { save(p.copy(homeMotion = it)) }
            GroupedDivider()

            var editing by remember { mutableStateOf(false) }
            var draft by remember { mutableStateOf(TextFieldValue()) }
            var goal by remember(p.homeGoal) { mutableIntStateOf(p.homeGoal) }
            fun commit() {
                if (goal != p.homeGoal) save(p.copy(homeGoal = goal))
            }
            @Composable fun adjust(delta: Int) {
                val source = remember { MutableInteractionSource() }
                val held by source.collectIsPressedAsState()
                var repeating by remember { mutableStateOf(false) }
                LaunchedEffect(held) {
                    if (!held) {
                        if (repeating) commit()
                        return@LaunchedEffect
                    }
                    repeating = false
                    delay(400)
                    repeating = true
                    var ticks = 0
                    while (true) {
                        goal = (goal + delta).coerceIn(0, 9999)
                        delay(if (++ticks < 10) 105L else 48L)
                    }
                }
                IconButton(onClick = {
                    if (!repeating) goal = (goal + delta).coerceIn(0, 9999)
                    repeating = false
                    commit()
                }, interactionSource = source) {
                    Icon(
                        if (delta < 0) Icons.Outlined.Remove else Icons.Outlined.Add,
                        (if (delta < 0) "− " else "+ ") + l.goal,
                        tint = palette.label
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = TsumugiSpacing.screen, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(l.goal, modifier = Modifier.weight(1f), style = TsumugiType.bodyMedium, color = palette.label)
                adjust(-1)
                Text(
                    text = goal.toString(),
                    style = TsumugiType.subheadMedium,
                    color = palette.accent,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            draft = TextFieldValue(goal.toString(), androidx.compose.ui.text.TextRange(0, goal.toString().length))
                            editing = true
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                )
                adjust(1)
            }
            if (editing) {
                val requester = remember { FocusRequester() }
                fun accept() {
                    goal = draft.text.toIntOrNull() ?: return
                    commit()
                    editing = false
                }
                AlertDialog(
                    onDismissRequest = { editing = false },
                    containerColor = palette.surface,
                    titleContentColor = palette.label,
                    textContentColor = palette.label,
                    title = { Text(l.goal, style = TsumugiType.headline, color = palette.label) },
                    text = {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { value ->
                                if (value.text.length <= 4 && value.text.all { it in '0'..'9' }) draft = value
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(TsumugiRadius.md),
                            modifier = Modifier.focusRequester(requester),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { accept() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = palette.label,
                                unfocusedTextColor = palette.label,
                                focusedBorderColor = palette.accent,
                                unfocusedBorderColor = palette.borderStrong,
                                cursorColor = palette.accent
                            )
                        )
                        LaunchedEffect(Unit) { requester.requestFocus() }
                    },
                    confirmButton = {
                        TsumugiPrimaryButton(label = s.saveAction, enabled = draft.text.isNotEmpty(), onClick = { accept() })
                    },
                    dismissButton = {
                        TextButton(onClick = { editing = false }) {
                            Text(s.cancel, style = TsumugiType.subheadMedium, color = palette.labelSecondary)
                        }
                    }
                )
            }
        }

        if (p.homeDismissed.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(TsumugiRadius.md))
                    .background(palette.accentSoft)
                    .clickable { save(p.copy(homeDismissed = emptyMap())) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(l.restore, style = TsumugiType.subheadMedium, color = palette.accent)
            }
        }
    }
}
