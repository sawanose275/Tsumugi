package com.tsumugi.server

import com.tsumugi.app.TsumugiContainer
import io.netty.bootstrap.ServerBootstrap
import io.netty.channel.*
import io.netty.channel.group.DefaultChannelGroup
import io.netty.channel.nio.NioEventLoopGroup
import io.netty.channel.socket.SocketChannel
import io.netty.channel.socket.nio.NioServerSocketChannel
import io.netty.handler.codec.http.*
import io.netty.handler.codec.http.websocketx.*
import io.netty.handler.timeout.ReadTimeoutHandler
import io.netty.util.concurrent.GlobalEventExecutor
import io.netty.buffer.Unpooled
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import org.json.JSONObject
import org.json.JSONException
import java.net.InetSocketAddress
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

fun newKey(): String = Base64.getUrlEncoder().withoutPadding()
    .encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })

data class ServerConfig(
    val host: String = "127.0.0.1",
    val port: Int = 8080,
    val token: String = newKey(),
    val origins: Set<String> = emptySet(),
    val trustedExtensions: Boolean = false,
    val addons: List<String> = emptyList()
) {
    init {
        require(port in 0..65535 && token.matches(Regex("[a-zA-Z0-9_-]{32,128}")))
        require(origins.all { it.startsWith("https://") && URI(it).rawAuthority != null && URI(it).rawPath.isEmpty() && !it.contains('*') })
        require(addons.all { it.startsWith("https://") && URI(it).host != null })
    }
    internal fun accepts(origin: String?, localPort: Int) = origin == null ||
        origin in origins || origin == "http://localhost:$localPort" || origin == "http://127.0.0.1:$localPort" ||
        (host != "0.0.0.0" && origin == "http://$host:$localPort")

    internal fun authorized(value: String?) = value != null && MessageDigest.isEqual(
        token.toByteArray(), value.toByteArray()
    )
    override fun toString() = "ServerConfig($host:$port)"
}

class TsumugiServer(container: TsumugiContainer, val config: ServerConfig) : AutoCloseable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val group = NioEventLoopGroup(2)
    private val sockets = DefaultChannelGroup(GlobalEventExecutor.INSTANCE)
    private val clients = DefaultChannelGroup(GlobalEventExecutor.INSTANCE)
    private val slots = Semaphore(12)
    private val api = ServerApi(container, config)
    private val database = container.database
    private val assets = listOf("index.html","app.js","style.css","icon.svg","capas.jpg","vale.jpg","sw.js","server.js","sources.js","converter.js","extensions.js","repositories.js","native-sources.js","native-ui.js","LICENSE.txt")
        .associate { name -> "/$name" to checkNotNull(javaClass.getResourceAsStream("/web/$name")).use { it.readBytes() } }

    fun start(): Int {
        try {
            val listener = ServerBootstrap().group(group).channel(NioServerSocketChannel::class.java)
                .childHandler(object : ChannelInitializer<SocketChannel>() {
                    override fun initChannel(ch: SocketChannel) {
                        sockets.add(ch)
                        ch.pipeline().addLast(ReadTimeoutHandler(60), HttpServerCodec(),
                            HttpObjectAggregator(128 * 1024), Handler())
                    }
                }).bind(config.host, config.port).syncUninterruptibly().channel()
            sockets.add(listener)
            scope.launch {
                combine(database.libraryDao().observeAll(), database.progressDao().observeAll()) { _, _ -> Unit }
                    .drop(1).collect { clients.writeAndFlush(TextWebSocketFrame("changed")) }
            }
            return (listener.localAddress() as InetSocketAddress).port
        } catch (e: Throwable) {
            close()
            throw e
        }
    }

    override fun close() {
        scope.cancel()
        sockets.close().awaitUninterruptibly()
        api.close()
        group.shutdownGracefully(0, 2, TimeUnit.SECONDS)
    }

    internal inner class Handler : SimpleChannelInboundHandler<Any>() {
        private var upgraded = false
        private var busy = false
        override fun exceptionCaught(ctx: ChannelHandlerContext, cause: Throwable) { ctx.close() }
        override fun channelRead0(ctx: ChannelHandlerContext, msg: Any) {
            if (msg is WebSocketFrame && upgraded) {
                when {
                    msg is CloseWebSocketFrame -> ctx.close()
                    msg !is TextWebSocketFrame -> ctx.close()
                    clients.contains(ctx.channel()) -> ctx.writeAndFlush(TextWebSocketFrame("pong"))
                    config.authorized(msg.text()) -> {
                        clients.add(ctx.channel())
                        ctx.writeAndFlush(TextWebSocketFrame("ready"))
                    }
                    else -> ctx.close()
                }
                return
            }
            if (msg !is FullHttpRequest || busy || upgraded) { ctx.close(); return }
            busy = true
            val origin = msg.headers().get("Origin")
            val localPort = (ctx.channel().localAddress() as? InetSocketAddress)?.port ?: config.port
            val allowed = config.accepts(origin, localPort)
            fun send(code: Int, body: ByteArray = byteArrayOf(), mime: String = "application/json") {
                val reply = DefaultFullHttpResponse(HttpVersion.HTTP_1_1,HttpResponseStatus.valueOf(code),Unpooled.wrappedBuffer(body))
                reply.headers().apply {
                    set("Content-Type",mime)
                    set("Content-Length",body.size)
                    set("Connection","close")
                    set("Cache-Control","no-store")
                    set("X-Content-Type-Options","nosniff")
                    set("X-Frame-Options","DENY")
                    if (allowed && origin != null) {
                        set("Access-Control-Allow-Origin",origin)
                        set("Access-Control-Allow-Headers","Authorization, Content-Type")
                        set("Access-Control-Allow-Methods","POST, OPTIONS")
                        set("Vary","Origin")
                    }
                }
                ctx.writeAndFlush(reply).addListener(ChannelFutureListener.CLOSE)
            }
            if (!msg.decoderResult().isSuccess) return send(400)
            val path = msg.uri().substringBefore('?')
            if (path == "/api/events" && allowed && msg.method()==HttpMethod.GET && msg.headers().get("Upgrade").equals("websocket",true)) {
                val factory = WebSocketServerHandshakerFactory("ws://localhost/api/events",null,false,256)
                val handshake = factory.newHandshaker(msg) ?: return send(400)
                upgraded=true
                handshake.handshake(ctx.channel(),msg)
                return
            }
            if (!path.startsWith("/api/")) {
                if (msg.method()!=HttpMethod.GET) return send(405)
                val bytes = assets[if(path=="/") "/index.html" else path] ?: return send(404)
                val mime = when(path.substringAfterLast('.')) {
                    "js" -> "text/javascript; charset=utf-8"
                    "css" -> "text/css; charset=utf-8"
                    "jpg" -> "image/jpeg"
                    "svg" -> "image/svg+xml"
                    "txt" -> "text/plain; charset=utf-8"
                    else -> "text/html; charset=utf-8"
                }
                return send(200,bytes,mime)
            }
            if (!allowed) return send(403)
            if (msg.method()==HttpMethod.OPTIONS) return send(204)
            val auth = msg.headers().get("Authorization") ?: ""
            if (!auth.startsWith("Bearer ") || !config.authorized(auth.drop(7))) return send(401)
            if (msg.method()!=HttpMethod.POST) return send(405)
            val raw = msg.content().toString(Charsets.UTF_8)
            if (!slots.tryAcquire()) return send(429)
            scope.launch {
                try {
                    val response = withTimeout(45000) { api.call(path, JSONObject(raw)) }
                    send(200,response.toString().toByteArray())
                } catch (_: TimeoutCancellationException) { send(504) }
                catch (_: JSONException) { send(400) }
                catch (_: IllegalArgumentException) { send(400) }
                catch (_: NoSuchElementException) { send(404) }
                catch (_: Exception) { send(502) }
                finally { slots.release() }
            }
        }
    }
}
