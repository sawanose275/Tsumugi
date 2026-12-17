package com.tsumugi.app.ui.screens

import com.tsumugi.app.ui.theme.tsumugiSwitchColors
import androidx.core.content.edit
import android.content.Context
import android.os.SystemClock
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import com.tsumugi.app.ui.components.GroupedCard
import com.tsumugi.app.ui.components.GroupedRow
import com.tsumugi.app.ui.components.GroupedDivider
import com.tsumugi.app.ui.components.SectionHeader
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.tsumugi.app.platform.LocalAppContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.local.ExtensionEntity
import com.tsumugi.app.data.model.*
import com.tsumugi.app.data.workers.LocalSnapshots
import com.tsumugi.app.platform.platformClearImageCache
import com.tsumugi.app.ui.theme.*
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import okhttp3.Request

@Composable
internal fun TrackActiveTime(kind: String, active: Boolean) {
    val context = LocalAppContext.current
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(kind, active, owner) {
        val store = context.getSharedPreferences("usage", 0)
        var start: Long? = null
        fun update(visible: Boolean) {
            val now = SystemClock.elapsedRealtime()
            if (active && visible) {
                if (start == null) start = now
            } else {
                start?.let { store.edit { putLong(kind, store.getLong(kind, 0) + now - it) } }
                start = null
            }
        }
        val listener = LifecycleEventObserver { _, _ ->
            update(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        }
        owner.lifecycle.addObserver(listener)
        onDispose { owner.lifecycle.removeObserver(listener); update(false) }
    }
}

private suspend fun checkExtension(context: Context, c: TsumugiContainer, ext: ExtensionEntity): String =
    withContext(Dispatchers.IO) {
        if (!ext.enabled) return@withContext "Desativada"
        if (ext.kind == ExtensionKind.PARSER_JAR) {
            val id = ext.id.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            return@withContext if (File(context.filesDir, "parser_jars/$id.jar").length() > 0)
                "Pacote local presente" else "Pacote ausente · reinstale"
        }
        val url = ext.url.trim()
        if (!url.startsWith("https://") && !url.startsWith("http://")) return@withContext "Endereço não HTTP"
        val client = c.http.newBuilder().callTimeout(8, TimeUnit.SECONDS).cache(null).build()
        try {
            if (ext.kind == ExtensionKind.MIHON_REPO || ext.kind == ExtensionKind.ANIKKU_REPO) {
                val repo = c.externalRepoEngine.fetchAndParseIndex(url, ext.id, ext.name, ext.kind == ExtensionKind.ANIKKU_REPO)
                return@withContext if (repo.items.isEmpty()) "Índice sem extensões" else "Índice válido · ${repo.items.size} extensões"
            }
            val endpoint = if (ext.kind == ExtensionKind.STREMIO && !url.contains("manifest.json"))
                url.trimEnd('/') + "/manifest.json" else url
            client.newCall(Request.Builder().url(endpoint).build()).execute().use {
                when {
                    it.code == 401 || it.code == 403 -> "Acesso recusado · confira a autorização"
                    it.code == 429 -> "Limite de consultas · tente mais tarde"
                    !it.isSuccessful -> "HTTP ${it.code} · confira a URL"
                    ext.kind == ExtensionKind.STREMIO -> {
                        val manifest = org.json.JSONObject(it.peekBody(1048576).string())
                        if (manifest.has("id") && manifest.has("resources")) "Manifesto válido" else "Manifesto incompleto"
                    }
                    it.peekBody(256).string().trimStart().startsWith("<") -> "Retornou HTML · confira o endereço"
                    else -> "Endereço acessível · HTTP ${it.code}"
                }
            }
        } catch (_: java.net.UnknownHostException) { "Domínio não encontrado" }
        catch (_: java.io.InterruptedIOException) { "Tempo esgotado" }
        catch (e: CancellationException) { throw e }
        catch (_: org.json.JSONException) { "Manifesto inválido" }
        catch (_: Exception) { "Falha de conexão ou endereço inválido" }
    }

@Composable
internal fun LibraryTools(c: TsumugiContainer, extensions: List<ExtensionEntity>) {
    val s = com.tsumugi.app.ui.theme.LocalTsumugiStrings.current
    val ctx = LocalAppContext.current
    val palette = LocalTsumugiPalette.current
    val options = listOf(
        s.autoBackup to Icons.Outlined.Backup,
        s.storage to Icons.Outlined.Storage,
        s.stats to Icons.Outlined.BarChart,
        s.diagnostics to Icons.Outlined.Troubleshoot
    )
    var selected by remember { mutableIntStateOf(-1) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(title = s.tools, grouped = true)
        GroupedCard {
            options.forEachIndexed { index, (title, icon) ->
                if (index > 0) GroupedDivider()
                GroupedRow(title = title, icon = icon, showChevron = true, onClick = { selected = index })
            }
        }
    }
    if (selected < 0) return
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    fun runAction(block: suspend () -> String) {
        if (busy) return
        busy = true
        status = "Aguarde…"
        scope.launch {
            try { status = block(); refresh++ }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { status = "Não foi possível concluir. Verifique o espaço disponível e tente novamente." }
            finally { busy = false }
        }
    }
    AlertDialog(onDismissRequest = { if (!busy) selected = -1 },
        containerColor = palette.surface, titleContentColor = palette.label, textContentColor = palette.labelSecondary,
        title = { Text(options[selected].first) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (selected) {
                    0 -> {
                        var enabled by remember { mutableStateOf(LocalSnapshots.enabled(ctx)) }
                        val files by produceState(emptyList<File>(), refresh) {
                            value = withContext(Dispatchers.IO) { LocalSnapshots.list(ctx) }
                        }
                        var confirm by remember { mutableStateOf<File?>(null) }
                        Text(s.backupInfo)
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(s.daily, Modifier.weight(1f))
                            Switch(enabled, { enabled = it; LocalSnapshots.schedule(ctx, it) }, colors = tsumugiSwitchColors())
                        }
                        Button(enabled = !busy, onClick = { runAction { LocalSnapshots.create(ctx, c); s.backupSaved } }) { Text(s.backupNow) }
                        files.forEach { file ->
                            TextButton(enabled = !busy, onClick = { confirm = file }) {
                                Text("${s.restore} · " + DateFormat.getDateTimeInstance().format(Date(file.lastModified())))
                            }
                        }
                        confirm?.let { file ->
                            AlertDialog(onDismissRequest = { confirm = null }, title = { Text(s.restoreBackup) },
                                text = { Text(s.mergeInfo) },
                                confirmButton = { TextButton(onClick = { confirm = null; runAction { LocalSnapshots.restore(file, c); s.backupRestored } }) { Text(s.restore) } },
                                dismissButton = { TextButton(onClick = { confirm = null }) { Text(s.cancel) } })
                        }
                    }
                    1 -> {
                        val sizes by produceState<List<Long>>(emptyList(), refresh) {
                            value = withContext(Dispatchers.IO) {
                                val imgDir = File(ctx.cacheDir, "coil_images")
                                val imgBytes = imgDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                                listOf(imgBytes, c.http.cache?.size() ?: 0L, c.downloadManager.computeTotalStorageBytes())
                            }
                        }
                        Text("${s.downloadsTitle} · " + formatToolsByteSize(sizes.getOrNull(2) ?: 0))
                        listOf(s.images, s.httpCache, s.catalogCache).forEachIndexed { i, name ->
                            var checked by remember { mutableStateOf(false) }
                            val size = sizes.getOrNull(i)?.takeIf { i < 2 }?.let { " · " + formatToolsByteSize(it) }.orEmpty()
                            TextButton(enabled = !busy, onClick = {
                                if (!checked) checked = true else {
                                    checked = false
                                    runAction {
                                        withContext(Dispatchers.IO) {
                                            when (i) {
                                                0 -> platformClearImageCache(ctx)
                                                1 -> c.http.cache?.evictAll()
                                                else -> c.catalogRepo.clearShelfCache()
                                            }
                                        }
                                        "Cache limpo · $name"
                                    }
                                }
                            }) { Text((if (checked) "Confirmar limpeza · " else s.clear + " · ") + name + size) }
                        }
                    }
                    2 -> {
                        val stats by produceState("Calculando…") {
                            val usage = ctx.getSharedPreferences("usage", 0)
                            value = withContext(Dispatchers.IO) {
                                val all = c.database.unitStateDao().getAll().filter { it.completed }
                                val types = c.database.progressDao().getAll().associate { it.mediaId to it.mediaType } +
                                    c.database.libraryDao().getAll().associate { it.id to it.type }
                                val chapters = all.count { types[it.mediaId] == MediaType.MANGA }
                                val videos = all.count { types[it.mediaId] == MediaType.VIDEO }
                                "${s.readTab} · " + activeTime(usage.getLong("reading", 0)) + "\n${s.chapters} · $chapters\n\n${s.playback} · " +
                                    activeTime(usage.getLong("watching", 0)) + "\n${s.videoTab} · $videos"
                            }
                        }
                        Text(stats)
                        Text(s.statsInfo, style = MaterialTheme.typography.bodySmall)
                    }
                    3 -> {
                        Text(s.diagnosticInfo)
                        var results by remember { mutableStateOf<List<String>>(emptyList()) }
                        Button(enabled = !busy && extensions.isNotEmpty(), onClick = {
                            runAction {
                                results = emptyList()
                                extensions.forEach { results = results + (it.name + " · " + checkExtension(ctx, c, it)) }
                                s.finishedCheck
                            }
                        }) { Text("${s.checkingSources} (${extensions.size})") }
                        results.forEach { Text(it) }
                    }
                }
                if (status.isNotBlank()) Text(status)
            }
        }, confirmButton = { TextButton(onClick = { selected = -1 }) { Text(if (busy) "Interromper" else s.close) } })
}

private fun formatToolsByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var v = bytes.toDouble()
    var idx = 0
    while (v >= 1024.0 && idx < units.lastIndex) {
        v /= 1024.0
        idx++
    }
    return if (idx == 0) "${bytes} B" else "%.1f %s".format(v, units[idx])
}
