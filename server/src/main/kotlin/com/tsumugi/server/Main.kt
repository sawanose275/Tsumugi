package com.tsumugi.server

import android.app.Application
import com.tsumugi.app.TsumugiContainer
import java.io.File
import java.util.concurrent.CountDownLatch

fun environmentConfig(): ServerConfig {
    val host = System.getenv("TSUMUGI_HOST") ?: "127.0.0.1"
    val key = System.getenv("TSUMUGI_TOKEN")
    require(host == "127.0.0.1" || !key.isNullOrBlank()) { "Defina TSUMUGI_TOKEN para acesso de rede." }
    fun list(name: String) = System.getenv(name).orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
    return ServerConfig(host, System.getenv("TSUMUGI_PORT")?.toInt() ?: 8080, key ?: newKey(),
        list("TSUMUGI_ORIGINS").toSet(), System.getenv("TSUMUGI_TRUSTED_EXTENSIONS") == "1",
        list("TSUMUGI_STREMIO"))
}

fun main(args: Array<String>) {
    if (args.firstOrNull()=="--worker") return runWorker(File(args[1]))
    val config = environmentConfig()
    val dir = System.getenv("TSUMUGI_DATA")?.let(::File) ?: File(System.getProperty("user.home"),".tsumugi-server")
    val manifests=File(dir,"addons.txt").takeIf { it.isFile }?.readLines().orEmpty()
        .map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
    val container = TsumugiContainer(Application(dir))
    val server = TsumugiServer(container,config.copy(addons=(config.addons+manifests).distinct()))
    val port = server.start()
    Runtime.getRuntime().addShutdownHook(Thread { server.close(); container.database.close() })
    println("Tsumugi Server • http://${config.host}:$port")
    if (System.getenv("TSUMUGI_TOKEN")==null) println("Chave temporária: ${config.token}")
    CountDownLatch(1).await()
}
