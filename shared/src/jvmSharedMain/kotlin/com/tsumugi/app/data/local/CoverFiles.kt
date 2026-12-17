package com.tsumugi.app.data.local

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import androidx.core.net.toUri
import com.tsumugi.app.platform.platformDecodeImageToPng
import com.tsumugi.app.platform.platformSaveCoverToPublicGallery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.UUID

// Keep the source URL intact. A private, versioned file overrides only the displayed poster.
object CoverFiles {
    private val paths = mutableStateMapOf<String, String>()
    private val lock = Mutex()
    private fun directory(ctx: Context) = File(ctx.filesDir, "custom_covers")
    private fun key(id: String) = android.util.Base64.encodeToString(
        MessageDigest.getInstance("SHA-256").digest(id.toByteArray()),
        android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
    )

    fun custom(id: String): String? = if (paths.isEmpty()) null else paths[key(id)]
    fun display(id: String, original: String?) = custom(id) ?: original

    suspend fun load(ctx: Context) = withContext(Dispatchers.IO) {
        lock.withLock {
            val files = directory(ctx).listFiles().orEmpty().filter { it.extension == "png" && it.length() > 0 }
                .sortedBy { it.lastModified() }.associate { it.name.substringBefore('.') to it.toUri().toString() }
            withContext(Dispatchers.Main.immediate) { paths.putAll(files) }
        }
    }

    suspend fun replace(ctx: Context, id: String, photo: Uri?) = withContext(Dispatchers.IO) {
        replacePath(ctx, id, photo?.toString())
    }

    suspend fun replacePath(ctx: Context, id: String, photoRef: String?) = withContext(Dispatchers.IO) {
        lock.withLock {
            val dir = directory(ctx).apply { mkdirs() }
            val prefix = key(id)
            val old = dir.listFiles().orEmpty().filter { it.name.startsWith("$prefix.") && it.extension == "png" }
            val file = photoRef?.let {
                val pngBytes = platformDecodeImageToPng(ctx, it, 2400)
                val temp = File.createTempFile("cover", ".tmp", dir)
                val target = File(dir, "$prefix.${UUID.randomUUID()}.png")
                try {
                    temp.writeBytes(pngBytes)
                    check(temp.renameTo(target))
                    target
                } finally { temp.delete() }
            }
            old.forEach { check(!it.exists() || it.delete()) }
            withContext(Dispatchers.Main.immediate) {
                if (file == null) paths.remove(prefix) else paths[prefix] = file.toUri().toString()
            }
        }
    }

    suspend fun save(ctx: Context, title: String, url: String) = withContext(Dispatchers.IO) {
        val pngBytes = platformDecodeImageToPng(ctx, url, 2400)
        platformSaveCoverToPublicGallery(ctx, title, pngBytes)
    }
}
