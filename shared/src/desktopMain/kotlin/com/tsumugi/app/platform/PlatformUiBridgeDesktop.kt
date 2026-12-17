package com.tsumugi.app.platform

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import coil3.SingletonImageLoader
import coil3.PlatformContext
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.model.MangaOrientation
import com.tsumugi.app.ui.screens.DesktopVideoPlayerScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.FilenameFilter
import java.io.OutputStream
import java.net.URI
import javax.imageio.ImageIO

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Desktop handles navigation via UI back buttons and keyboard Escape shortcuts.
}

@Composable
actual fun rememberPlatformFileOpener(
    mimeTypes: Array<String>,
    extensions: List<String>,
    onResult: (String?) -> Unit
): () -> Unit {
    val scope = rememberCoroutineScope()
    return {
        scope.launch {
            val picked = withContext(Dispatchers.IO) {
                val dialog = FileDialog(null as Frame?, "Selecionar arquivo", FileDialog.LOAD)
                if (extensions.isNotEmpty()) {
                    val lower = extensions.map { it.lowercase().removePrefix(".") }.toSet()
                    dialog.filenameFilter = FilenameFilter { _, name ->
                        name.substringAfterLast('.', "").lowercase() in lower
                    }
                    dialog.file = lower.joinToString(";") { "*.$it" }
                }
                dialog.isVisible = true
                val dir = dialog.directory
                val file = dialog.file
                if (dir != null && file != null) File(dir, file).absolutePath else null
            }
            onResult(picked)
        }
    }
}

@Composable
actual fun rememberPlatformFileSaver(
    defaultFileName: String,
    mimeType: String,
    onResult: (String?) -> Unit
): () -> Unit {
    val scope = rememberCoroutineScope()
    return {
        scope.launch {
            val picked = withContext(Dispatchers.IO) {
                val dialog = FileDialog(null as Frame?, "Salvar arquivo", FileDialog.SAVE)
                dialog.file = defaultFileName
                dialog.isVisible = true
                val dir = dialog.directory
                val file = dialog.file
                if (dir != null && file != null) File(dir, file).absolutePath else null
            }
            onResult(picked)
        }
    }
}

@Composable
actual fun rememberPlatformImagePicker(onResult: (String?) -> Unit): () -> Unit =
    rememberPlatformFileOpener(
        mimeTypes = arrayOf("image/*"),
        extensions = listOf("png", "jpg", "jpeg", "webp"),
        onResult = onResult
    )

@Composable
actual fun rememberPlatformStorageAction(onGranted: () -> Unit): () -> Unit = onGranted

@Composable
actual fun rememberPlatformNotificationAction(onDone: () -> Unit): () -> Unit = onDone

@Composable
actual fun PlatformReaderWindowEffects(
    keepScreenOn: Boolean,
    orientation: MangaOrientation,
    customBrightness: Boolean,
    brightnessLevel: Float,
    immersive: Boolean
) {
    // Desktop does not override screen orientation or hardware brightness.
}

@Composable
actual fun PlatformVideoPlayerScreen(
    container: TsumugiContainer,
    onBack: () -> Unit
) {
    DesktopVideoPlayerScreen(container = container, onBack = onBack)
}

actual fun platformWriteOutputStream(context: Context, uriOrPath: String): OutputStream? = runCatching {
    val file = if (uriOrPath.startsWith("file://")) File(URI(uriOrPath)) else File(uriOrPath)
    file.parentFile?.mkdirs()
    file.outputStream()
}.getOrNull()

actual suspend fun platformSampleBackdropColor(context: Context, imageUrl: String): Long? =
    withContext(Dispatchers.IO) {
        runCatching {
            val bytes: ByteArray = when {
                imageUrl.startsWith("http://") || imageUrl.startsWith("https://") -> {
                    val client = activeDesktopContainer?.http ?: okhttp3.OkHttpClient()
                    client.newCall(Request.Builder().url(imageUrl).build()).execute().use { res ->
                        if (!res.isSuccessful) return@runCatching null
                        res.body.bytes()
                    }
                }
                imageUrl.startsWith("file://") -> File(URI(imageUrl)).readBytes()
                else -> File(imageUrl).takeIf { it.isFile }?.readBytes() ?: return@runCatching null
            }
            val img = ImageIO.read(bytes.inputStream()) ?: return@runCatching null
            var rSum = 0L; var gSum = 0L; var bSum = 0L; var count = 0L
            val stepY = (img.height / 24).coerceAtLeast(1)
            val stepX = (img.width / 24).coerceAtLeast(1)
            var y = 0
            while (y < img.height) {
                var x = 0
                while (x < img.width) {
                    val rgb = img.getRGB(x, y)
                    val r = (rgb ushr 16) and 0xFF
                    val g = (rgb ushr 8) and 0xFF
                    val b = rgb and 0xFF
                    if (r + g + b in 45..690) {
                        rSum += r; gSum += g; bSum += b; count++
                    }
                    x += stepX
                }
                y += stepY
            }
            if (count == 0L) null else {
                val r = (rSum / count).toInt()
                val g = (gSum / count).toInt()
                val b = (bSum / count).toInt()
                (0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong())
            }
        }.getOrNull()
    }

actual fun platformClearImageCache(context: Context) {
    runCatching {
        val loader = SingletonImageLoader.get(PlatformContext.INSTANCE)
        loader.memoryCache?.clear()
        loader.diskCache?.clear()
    }
}

actual suspend fun platformSaveImageBytesToGallery(
    context: Context,
    folder: String,
    fileName: String,
    pngBytes: ByteArray
): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val pictures = File(System.getProperty("user.home"), "Pictures/$folder").apply { mkdirs() }
        File(pictures, fileName).writeBytes(pngBytes)
        true
    }.getOrDefault(false)
}
