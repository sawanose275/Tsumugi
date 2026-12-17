package com.tsumugi.app.data.extensions

import android.content.Context
import androidx.core.content.edit
import com.tsumugi.app.data.local.ExtensionEntity
import com.tsumugi.app.data.model.ExtensionKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

internal fun resolveIcon(base: String, path: String?): String? {
    val ref = path?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val url = base.toHttpUrlOrNull()?.resolve(ref) ?: return null
    return url.takeIf { it.isHttps && it.username.isEmpty() && it.password.isEmpty() }?.toString()
}

internal fun githubAvatar(base: String): String? {
    val url = base.toHttpUrlOrNull() ?: return null
    if (url.host !in setOf("github.com", "raw.githubusercontent.com")) return null
    val owner = url.pathSegments.firstOrNull()?.takeIf { it.matches(Regex("[a-zA-Z0-9-]{1,39}")) } ?: return null
    return "https://github.com/$owner.png?size=96"
}

internal class SourceIcons(context: Context, http: OkHttpClient) {
    private val cache = context.getSharedPreferences("source_icons", Context.MODE_PRIVATE)
    private val client by lazy { http.newBuilder().callTimeout(6, TimeUnit.SECONDS).build() }

    fun save(id: String, base: String, path: String?) {
        val icon = resolveIcon(base, path) ?: return
        cache.edit { putString(id, icon) }
    }

    suspend fun lookup(source: ExtensionEntity): String? = withContext(Dispatchers.IO) {
        val key = source.id
        cache.getString(key, null)?.let { return@withContext it }
        // Older installations predate logo caching. Read only enabled addon manifests.
        if (source.enabled && source.kind == ExtensionKind.STREMIO && source.url.startsWith("https://")) {
            val last = cache.getLong("checked:$key", 0)
            if (System.currentTimeMillis() - last > 86400000L) {
                cache.edit { putLong("checked:$key", System.currentTimeMillis()) }
                runCatching {
                    client.newCall(Request.Builder().url(source.url).build()).execute().use { response ->
                        if (response.isSuccessful) {
                            val json = JSONObject(response.peekBody(524288).string())
                            save(key, response.request.url.toString(), json.optString("logo").ifBlank { json.optString("icon") })
                        }
                    }
                }
            }
        }
        cache.getString(key, null) ?: githubAvatar(source.url)
    }
}
