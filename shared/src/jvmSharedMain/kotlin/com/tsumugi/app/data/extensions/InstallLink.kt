package com.tsumugi.app.data.extensions

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URI
import java.net.URLDecoder

data class InstallLink(val url: String, val video: Boolean, val origin: String, val repository: Boolean, val allowProviders: Boolean)

fun parseInstallLink(raw: String): InstallLink? {
    if (raw.length !in 10..8192 || '\\' in raw) return null
    val link = runCatching { URI(raw) }.getOrNull() ?: return null
    val scheme = link.scheme?.lowercase() ?: return null
    val host = link.host?.lowercase() ?: return null
    if (link.rawFragment != null || link.rawUserInfo != null) return null
    val repo = scheme in setOf("mihon", "tachiyomi", "aniyomi")
    val target = when {
        repo && host in setOf("extension-store", "add-repo") -> {
            val value = link.rawQuery?.split('&')?.singleOrNull { it.startsWith("url=") }?.drop(4) ?: return null
            if (value.startsWith("https://", true)) value else URLDecoder.decode(value, "UTF-8")
        }
        scheme in setOf("stremio", "nuvio") && host.contains('.') ->
            "https://" + raw.substringAfter("://")
        else -> return null
    }
    if (!target.startsWith("https://", true) || target.any { it.isISOControl() || it == '\\' }) return null
    val url = target.toHttpUrlOrNull() ?: return null
    if (url.username.isNotEmpty() || url.password.isNotEmpty() || url.fragment != null) return null
    val name = url.pathSegments.last().lowercase()
    if (repo && name !in setOf("index.pb", "index.min.json", "index.json", "repo.json")) return null
    if (!repo && name != "manifest.json" && !(scheme == "nuvio" && name.endsWith(".json"))) return null
    return InstallLink(url.toString(), !repo || scheme == "aniyomi", url.host, repo, scheme == "nuvio")
}
