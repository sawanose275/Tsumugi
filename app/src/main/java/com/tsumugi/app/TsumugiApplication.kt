package com.tsumugi.app

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import okio.Path.Companion.toOkioPath
import java.io.File

class TsumugiApplication : Application(), SingletonImageLoader.Factory {
    override fun createPackageContext(packageName: String, flags: Int): Context =
        com.tsumugi.app.data.extensions.ExtensionPackages.find(packageName)
            ?: super.createPackageContext(packageName, flags)

    lateinit var container: TsumugiContainer
        private set

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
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
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "coil_images").toOkioPath())
                    .maxSizeBytes(150L * 1024L * 1024L)
                    .build()
            }
            .crossfade(120)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        container = TsumugiContainer(this)
        container.startBackgroundWarmup()
    }
}
