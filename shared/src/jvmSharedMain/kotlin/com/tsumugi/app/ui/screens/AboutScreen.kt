package com.tsumugi.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tsumugi.app.platform.LocalAppContext
import com.tsumugi.app.platform.PlatformBackHandler
import com.tsumugi.app.platform.platformOpenExternalUrl
import com.tsumugi.app.platform.platformReadLegalAsset
import com.tsumugi.app.ui.components.TsumugiTopBar
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.LocalTsumugiStrings
import com.tsumugi.app.ui.theme.TsumugiType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun AboutScreen(onBack: () -> Unit) {
    val info = LocalAboutInfo.current
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val pt = s.code == "pt"
    val context = LocalAppContext.current
    var licenses by rememberSaveable { mutableStateOf(false) }
    var document by rememberSaveable { mutableStateOf<String?>(null) }
    var linkError by remember { mutableStateOf(false) }
    val documents = mapOf(
        "DISCLAIMER.md" to s.privacyDoc,
        "NOTICE.md" to s.creditsDoc,
        "LICENSE" to "GNU GPL v3",
        "dependencies.txt" to s.dependenciesDoc
    )
    fun back() {
        when {
            document != null -> document = null
            licenses -> licenses = false
            else -> onBack()
        }
    }
    fun open(path: String) {
        linkError = !platformOpenExternalUrl(context, info.projectUrl + path)
    }
    PlatformBackHandler(enabled = licenses || document != null, onBack = ::back)
    val file = document
    Column(Modifier.fillMaxSize().background(palette.bg)) {
        TsumugiTopBar(title = documents[file] ?: if (licenses) s.licenses else s.about, onBack = ::back)
        when {
            file != null -> key(file) {
                val chunks by produceState<List<String>?>(null, file) {
                    value = withContext(Dispatchers.IO) {
                        platformReadLegalAsset(context, file)?.lineSequence()?.chunked(24)
                            ?.map { it.joinToString("\n") }?.toList().orEmpty()
                    }
                }
                LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(20.dp)) {
                    when {
                        chunks == null -> item { CircularProgressIndicator(color = palette.accent) }
                        chunks.isNullOrEmpty() -> item { Text(s.loadError, color = palette.labelSecondary) }
                        else -> items(chunks.orEmpty()) { text ->
                            SelectionContainer { Text(text, style = TsumugiType.subhead, color = palette.label) }
                        }
                    }
                }
            }
            licenses -> LazyColumn(Modifier.fillMaxSize().navigationBarsPadding()) {
                item {
                    Text(s.sourceNotice, Modifier.padding(20.dp), style = TsumugiType.caption, color = palette.labelSecondary)
                }
                documents.forEach { (name, label) ->
                    if (name != "DISCLAIMER.md") item { AboutRow(label) { document = name } }
                }
            }
            else -> LazyColumn(Modifier.fillMaxSize().navigationBarsPadding()) {
                item {
                    Box(Modifier.fillMaxWidth().height(166.dp), contentAlignment = Alignment.Center) {
                        CompositionLocalProvider(LocalContentColor provides palette.label) { info.logo() }
                    }
                    HorizontalDivider(color = palette.labelSecondary.copy(alpha = 0.24f))
                }
                item {
                    val channel = if (info.debug) {
                        if (pt) "Teste" else "Debug"
                    } else if (pt) "Estável" else "Stable"
                    SelectionContainer {
                        AboutRow(if (pt) "Versão" else "Version", "Tsumugi · $channel v${info.version} (${info.code})")
                    }
                }
                item {
                    AboutRow(
                        if (pt) "Procurar por atualizações" else "Check for updates",
                        if (info.checking) (if (pt) "Verificando…" else "Checking…") else info.status,
                        if (info.checking) null else info.checkNow
                    )
                }
                item {
                    UpdateSwitch(if (pt) "Verificar ao abrir o app" else "Check on startup",
                        info.automatic, info.setAutomatic)
                    if (info.automatic) {
                        UpdateSwitch(if (pt) "Avisar também em segundo plano" else "Notify in the background",
                            info.background, info.setBackground)
                        Text(
                            if (pt) "O Tsumugi consulta o GitHub a cada 6 horas, quando possível. Você decide quando baixar e instalar."
                            else "Tsumugi checks GitHub every 6 hours when possible. You decide when to download and install.",
                            Modifier.padding(start = 18.dp, end = 18.dp, bottom = 14.dp),
                            style = TsumugiType.caption, color = palette.labelSecondary
                        )
                    }
                    HorizontalDivider(color = palette.labelSecondary.copy(alpha = 0.24f))
                }
                item { AboutRow(if (pt) "O que há de novo" else "What's new") { open("/releases/latest") } }
                item { AboutRow(if (pt) "Licenças de código aberto" else "Open source licenses") { licenses = true } }
                item { AboutRow(if (pt) "Uso e privacidade" else "Use and privacy") { document = "DISCLAIMER.md" } }
                item {
                    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        IconButton(onClick = { open("") }) {
                            Icon(Icons.Outlined.Code, if (pt) "Código no GitHub" else "GitHub source", tint = palette.accent)
                        }
                        IconButton(onClick = { open("/releases") }) {
                            Icon(Icons.Outlined.History, if (pt) "Histórico de versões" else "Release history", tint = palette.accent)
                        }
                        IconButton(onClick = { open("/issues") }) {
                            Icon(Icons.Outlined.BugReport, if (pt) "Relatar problema" else "Report an issue", tint = palette.accent)
                        }
                    }
                }
                if (linkError) item { Text(s.loadError, Modifier.padding(20.dp), color = palette.destructive) }
            }
        }
    }
}

@Composable
private fun UpdateSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val palette = LocalTsumugiPalette.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 18.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(label, Modifier.weight(1f), color = palette.label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun AboutRow(label: String, detail: String = "", onClick: (() -> Unit)? = null) {
    val palette = LocalTsumugiPalette.current
    Column(
        Modifier.fillMaxWidth().heightIn(min = 60.dp)
            .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        Text(label, color = palette.label, style = MaterialTheme.typography.bodyLarge)
        if (detail.isNotBlank()) Text(detail, color = palette.labelSecondary, style = TsumugiType.caption)
    }
}
