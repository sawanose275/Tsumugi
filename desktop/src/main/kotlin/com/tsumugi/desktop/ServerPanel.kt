package com.tsumugi.desktop

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.server.TsumugiServer
import com.tsumugi.server.environmentConfig
import kotlinx.coroutines.*
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI

@Composable
internal fun rememberServerPanel(container:TsumugiContainer): @Composable () -> Unit {
    val scope=rememberCoroutineScope()
    var running by remember { mutableStateOf<TsumugiServer?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Desligado · acesso local por padrão") }
    var link by remember { mutableStateOf("") }
    var allowCode by remember { mutableStateOf(System.getenv("TSUMUGI_TRUSTED_EXTENSIONS")=="1") }
    DisposableEffect(Unit) { onDispose { running?.close() } }
    return {
        Card(modifier=Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Tsumugi Server",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                    Switch(checked=running!=null,enabled=!busy,onCheckedChange={ enable ->
                        busy=true
                        scope.launch {
                            var pending:TsumugiServer?=null
                            try {
                                if(enable) {
                                    val config=environmentConfig().copy(trustedExtensions=allowCode)
                                    val port=withContext(Dispatchers.IO) {
                                        TsumugiServer(container,config).also { pending=it }.start()
                                    }
                                    link="http://${if(config.host=="0.0.0.0")"127.0.0.1" else config.host}:$port"
                                    running=pending
                                    pending=null
                                    message="Ativo · $link"
                                } else {
                                    val old=running
                                    running=null
                                    withContext(Dispatchers.IO){ old?.close() }
                                    message="Desligado"
                                }
                            }catch(e:CancellationException){ throw e }
                            catch(_:Exception){ message="Não foi possível iniciar. Confira a porta e a configuração." }
                            finally { pending?.close();busy=false }
                        }
                    })
                }
                Text(message,style=MaterialTheme.typography.bodySmall)
                if(running==null) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Checkbox(checked=allowCode,onCheckedChange={ allowCode=it },enabled=!busy)
                        Text("Usar extensões APK, JAR e JS habilitadas",style=MaterialTheme.typography.bodyMedium)
                    }
                    if(allowCode) Text("Ative apenas fontes confiáveis. O processo auxiliar tem as permissões da sua conta no computador.",
                        style=MaterialTheme.typography.bodySmall)
                }
                running?.let { server ->
                    Text("A chave permite consultar a biblioteca, adicionar títulos e salvar progresso.",style=MaterialTheme.typography.bodySmall)
                    Row {
                        TextButton(onClick={
                            runCatching {
                                Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(server.config.token),null)
                            }.onSuccess { message="Chave copiada · $link" }.onFailure { message="Falha ao copiar a chave" }
                        }) { Text("Copiar chave") }
                        TextButton(onClick={
                            runCatching { Desktop.getDesktop().browse(URI(link)) }.onFailure { message="Abra $link no navegador" }
                        }) { Text("Abrir no navegador") }
                    }
                }
            }
        }
    }
}
