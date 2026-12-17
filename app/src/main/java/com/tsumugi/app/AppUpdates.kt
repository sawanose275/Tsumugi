package com.tsumugi.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tsumugi.app.ui.screens.LocalAppUpdates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private const val REPO = "sawanose275/Tsumugi"
private const val APK = "Tsumugi.apk"

private suspend fun latestCode(): Int = withContext(Dispatchers.IO) {
    val connection = URL("https://api.github.com/repos/$REPO/releases/latest")
        .openConnection() as HttpsURLConnection
    try {
        connection.connectTimeout = 10000
        connection.readTimeout = 10000
        connection.setRequestProperty("User-Agent", "Tsumugi/" + BuildConfig.VERSION_NAME)
        connection.instanceFollowRedirects = false
        if (connection.responseCode == 404) return@withContext 0
        check(connection.responseCode == 200)
        val release = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        val tag = release.getString("tag_name")
        val code = Regex("android-([0-9]+)").matchEntire(tag)?.groupValues?.get(1)?.toIntOrNull()
            ?: return@withContext 0
        val assets = release.getJSONArray("assets")
        check((0 until assets.length()).any {
            val asset = assets.getJSONObject(it)
            asset.optString("name") == APK && asset.optLong("size") > 0
        })
        code
    } finally {
        connection.disconnect()
    }
}

@Composable
internal fun AppUpdates(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val store = remember { context.getSharedPreferences("app_updates", Context.MODE_PRIVATE) }
    var automatic by remember { mutableStateOf(store.getBoolean("automatic", true)) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var pending by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    fun checkNow(manual: Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val code = latestCode()
                store.edit().putLong("checked", System.currentTimeMillis()).apply()
                if (code > BuildConfig.VERSION_CODE) {
                    status = "Atualização disponível"
                    if (manual || automatic) pending = code
                } else {
                    status = if (code == 0) "Nenhuma versão Android publicada." else "Você já tem a versão mais recente."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                status = "Não foi possível consultar o GitHub. Tente novamente."
            } finally {
                busy = false
            }
        }
    }
    LaunchedEffect(Unit) {
        val elapsed = System.currentTimeMillis() - store.getLong("checked", 0L)
        if (automatic && elapsed !in 0L until 21600000L) checkNow(false)
    }
    val updateRow: @Composable () -> Unit = {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Tsumugi " + BuildConfig.VERSION_NAME, style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Verificar atualizações no GitHub ao abrir", Modifier.weight(1f))
                    Switch(checked = automatic, onCheckedChange = {
                        automatic = it
                        store.edit().putBoolean("automatic", it).apply()
                    })
                }
                if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
                TextButton(enabled = !busy, onClick = { checkNow(true) }) {
                    Text(if (busy) "Verificando…" else "Verificar agora")
                }
            }
        }
    }
    CompositionLocalProvider(LocalAppUpdates provides updateRow) { content() }
    if (pending > 0) {
        AlertDialog(
            onDismissRequest = { pending = 0 },
            title = { Text("Atualizar para 1.0.${pending - 1}?") },
            text = { Text("Baixe o APK no GitHub e abra o arquivo para confirmar a atualização no Android.") },
            dismissButton = { TextButton(onClick = { pending = 0 }) { Text("Depois") } },
            confirmButton = {
                TextButton(onClick = {
                    val url = "https://github.com/$REPO/releases/download/android-$pending/$APK"
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    runCatching { context.startActivity(intent) }
                        .onFailure { status = "Não foi possível abrir o navegador." }
                    pending = 0
                }) { Text("Baixar APK") }
            }
        )
    }
}
