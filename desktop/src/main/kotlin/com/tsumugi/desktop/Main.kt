package com.tsumugi.desktop

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.extensions.parseInstallLink
import com.tsumugi.app.platform.LocalAppContext
import com.tsumugi.app.ui.TsumugiAppShell
import com.tsumugi.app.ui.screens.LocalServerSettings
import com.tsumugi.app.ui.theme.TsumugiTheme
import kotlinx.coroutines.channels.Channel
import okio.Path.Companion.toOkioPath
import java.awt.Dimension
import java.io.File

fun main(args: Array<String>) {
    val desktopApp = Application()
    val container = TsumugiContainer(desktopApp)

    SingletonImageLoader.setSafe { platformContext ->
        ImageLoader.Builder(platformContext)
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = {
                            okhttp3.Call.Factory { request ->
                                container.externalRepoEngine.createImageCall(request, container.http)
                            }
                        }
                    )
                )
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(platformContext, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(desktopApp.cacheDir, "coil_images").toOkioPath())
                    .maxSizeBytes(200L * 1024L * 1024L)
                    .build()
            }
            .crossfade(120)
            .build()
    }

    container.startBackgroundWarmup()

    val installs = Channel<String>(Channel.CONFLATED)
    args.firstOrNull { parseInstallLink(it) != null }?.let { installs.trySend(it) }

    application {
        val serverPanel = rememberServerPanel(container)
        val windowState = rememberWindowState(
            size = DpSize(1280.dp, 820.dp),
            position = WindowPosition(Alignment.Center)
        )
        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            title = "Tsumugi",
            onPreviewKeyEvent = { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key == Key.F11) {
                    windowState.placement = if (windowState.placement == WindowPlacement.Fullscreen) {
                        WindowPlacement.Floating
                    } else {
                        WindowPlacement.Fullscreen
                    }
                    true
                } else {
                    false
                }
            }
        ) {
            window.minimumSize = Dimension(720, 540)
            val settings by container.settingsStore.settings.collectAsState()
            CompositionLocalProvider(LocalAppContext provides desktopApp, LocalServerSettings provides serverPanel) {
                TsumugiTheme(
                    mode = settings.themeMode,
                    preset = settings.themePreset,
                    language = settings.appLanguage
                ) {
                    TsumugiAppShell(
                        container = container,
                        installs = installs
                    )
                }
            }
        }
    }
}
