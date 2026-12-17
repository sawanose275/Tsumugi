package eu.kanade.tachiyomi.animesource.model

/**
 * Compatibility interface for Aniyomi extensions-lib 17 local HTTP server hook.
 */
interface HttpServer {
    val host: String get() = "127.0.0.1"
    val port: Int get() = 0
    fun start() {}
    fun stop() {}
}
