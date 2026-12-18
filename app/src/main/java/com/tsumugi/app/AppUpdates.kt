package com.tsumugi.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.tsumugi.app.ui.screens.LocalAppUpdates
import com.tsumugi.app.ui.screens.LocalAboutInfo
import com.tsumugi.app.ui.screens.AboutInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private const val REPO = "sawanose275/Tsumugi"
private const val APK = "Tsumugi.apk"

internal fun releaseUrl(code: Int) = "https://github.com/$REPO/releases/tag/android-$code"

internal fun shouldOffer(code: Int, installed: Int, ignored: Int, manual: Boolean = false) =
    code > installed && (manual || code != ignored)

internal suspend fun latestCode(): Int = withContext(Dispatchers.IO) {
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
    var background by remember { mutableStateOf(store.getBoolean("background", false)) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var pending by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    fun setBackground(enabled: Boolean) {
        background = enabled && automatic
        store.edit().putBoolean("background", background).apply()
        updateSchedule(context, background)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        setBackground(granted)
        if (!granted) status = "Ative as notificações do Tsumugi nas configurações do Android para receber avisos."
    }
    fun openUrl(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { status = "Não foi possível abrir o navegador." }
    }
    fun checkNow(manual: Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                val code = latestCode()
                store.edit().putLong("checked", System.currentTimeMillis()).apply()
                if (code > BuildConfig.VERSION_CODE) {
                    val offer = shouldOffer(code, BuildConfig.VERSION_CODE, store.getInt("ignored", 0), manual)
                    status = "Versão 1.0.${code - 1} " + if (offer) "disponível" else "ignorada"
                    if (offer && (manual || automatic)) {
                        pending = code
                        store.edit().putInt("notified", code).apply()
                        clearUpdateNotice(context)
                    }
                } else {
                    clearUpdateNotice(context)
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
                Text("Atualizações do Tsumugi", style = MaterialTheme.typography.titleMedium)
                Text("Versão instalada: " + BuildConfig.VERSION_NAME, style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Verificar ao abrir o app", Modifier.weight(1f))
                    Switch(checked = automatic, onCheckedChange = {
                        automatic = it
                        store.edit().putBoolean("automatic", it).apply()
                        if (!it) setBackground(false) else checkNow(false)
                    })
                }
                if (automatic) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Avisar também em segundo plano", Modifier.weight(1f))
                        Switch(checked = background, onCheckedChange = { enabled ->
                            when {
                                !enabled -> setBackground(false)
                                context.getSystemService(NotificationManager::class.java).areNotificationsEnabled() ->
                                    setBackground(true)
                                Build.VERSION.SDK_INT >= 33 -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                else -> status = "Ative as notificações do Tsumugi nas configurações do Android."
                            }
                        })
                    }
                    Text("Consulta o GitHub a cada 6 horas, quando possível. Você decide quando baixar e instalar.",
                        style = MaterialTheme.typography.bodySmall)
                }
                if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
                TextButton(enabled = !busy, onClick = { checkNow(true) }) {
                    Text(if (busy) "Verificando…" else "Verificar agora")
                }
            }
        }
    }
    val about = AboutInfo(
        version = BuildConfig.VERSION_NAME, code = BuildConfig.VERSION_CODE,
        debug = BuildConfig.DEBUG, projectUrl = "https://github.com/$REPO",
        checking = busy, status = status, checkNow = { checkNow(true) },
        logo = {
            Icon(painterResource(R.drawable.ic_launcher_monochrome), "Tsumugi", Modifier.size(144.dp))
        }
    )
    CompositionLocalProvider(LocalAppUpdates provides updateRow, LocalAboutInfo provides about) { content() }
    if (pending > 0) {
        AlertDialog(
            onDismissRequest = { pending = 0 },
            title = { Text("Atualizar para 1.0.${pending - 1}?") },
            text = {
                Column {
                    Text("Você usa a versão ${BuildConfig.VERSION_NAME}. Baixe o APK e abra o arquivo para confirmar a instalação no Android.")
                    TextButton(onClick = { openUrl(releaseUrl(pending)) }) { Text("Ver novidades no GitHub") }
                    TextButton(onClick = {
                        store.edit().putInt("ignored", pending).apply()
                        status = "Versão 1.0.${pending - 1} ignorada. Use Verificar agora para vê-la novamente."
                        clearUpdateNotice(context)
                        pending = 0
                    }) { Text("Ignorar esta versão") }
                }
            },
            dismissButton = { TextButton(onClick = { pending = 0 }) { Text("Depois") } },
            confirmButton = {
                TextButton(onClick = {
                    val url = "https://github.com/$REPO/releases/download/android-$pending/$APK"
                    openUrl(url)
                    pending = 0
                }) { Text("Baixar APK") }
            }
        )
    }
}
