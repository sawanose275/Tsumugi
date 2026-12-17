package com.tsumugi.app.data.extensions

import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.net.InetAddress

/** Rejects loopback, link-local, and private LAN hosts to mitigate SSRF from untrusted URLs. */
internal fun isPublicNetworkHost(host: String): Boolean {
    val clean = host.trim().lowercase().removePrefix("[").removeSuffix("]")
    if (clean.isBlank() || clean == "localhost" || clean.endsWith(".localhost") || clean.endsWith(".local")) {
        return false
    }
    return runCatching {
        val addresses = InetAddress.getAllByName(clean)
        addresses.isNotEmpty() && addresses.none { addr ->
            addr.isAnyLocalAddress ||
                addr.isLoopbackAddress ||
                addr.isLinkLocalAddress ||
                addr.isSiteLocalAddress ||
                addr.isMulticastAddress
        }
    }.getOrDefault(false)
}

/** Separate from playback. A repository can supply executable code. */
internal fun requireSecureSource(raw: String) {
    val url = raw.toHttpUrl()
    require(url.isHttps && url.username.isEmpty() && url.password.isEmpty()) {
        "Use HTTPS sem usuário ou senha no endereço da fonte."
    }
    val host = url.host.lowercase()
    require(host != "localhost" && !host.endsWith(".localhost") && !host.startsWith("127.") && host != "::1") {
        "Endereço local não permitido para fontes externas."
    }
}

internal fun OkHttpClient.forSourceDownloads(): OkHttpClient = newBuilder()
    .followSslRedirects(false)
    .addNetworkInterceptor { chain ->
        requireSecureSource(chain.request().url.toString())
        chain.proceed(chain.request())
    }.build()
