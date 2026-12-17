package com.tsumugi.app.platform

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.model.MangaOrientation
import java.io.OutputStream

val LocalAppContext = staticCompositionLocalOf<Context> {
    error("LocalAppContext not provided")
}

@Composable
expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)

@Composable
expect fun rememberPlatformFileOpener(
    mimeTypes: Array<String>,
    extensions: List<String>,
    onResult: (String?) -> Unit
): () -> Unit

@Composable
expect fun rememberPlatformFileSaver(
    defaultFileName: String,
    mimeType: String,
    onResult: (String?) -> Unit
): () -> Unit

@Composable
expect fun rememberPlatformImagePicker(onResult: (String?) -> Unit): () -> Unit

@Composable
expect fun rememberPlatformStorageAction(onGranted: () -> Unit): () -> Unit

@Composable
expect fun rememberPlatformNotificationAction(onDone: () -> Unit): () -> Unit

@Composable
expect fun PlatformReaderWindowEffects(
    keepScreenOn: Boolean,
    orientation: MangaOrientation,
    customBrightness: Boolean,
    brightnessLevel: Float,
    immersive: Boolean
)

@Composable
expect fun PlatformVideoPlayerScreen(
    container: TsumugiContainer,
    onBack: () -> Unit
)

expect fun platformWriteOutputStream(context: Context, uriOrPath: String): OutputStream?
expect suspend fun platformSampleBackdropColor(context: Context, imageUrl: String): Long?
expect fun platformClearImageCache(context: Context)
expect suspend fun platformSaveImageBytesToGallery(
    context: Context,
    folder: String,
    fileName: String,
    pngBytes: ByteArray
): Boolean
