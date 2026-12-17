package com.tsumugi.app.data.extensions

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Process
import dalvik.system.PathClassLoader
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile

/** Package information for an extension loaded by the app rather than PackageManager. */
object ExtensionPackages {
    private val packages = ConcurrentHashMap<String, Context>()

    fun find(name: String): Context? = packages[name]

    fun load(context: Context, apk: File, info: ApplicationInfo): PathClassLoader {
        val nativeDir = extractLibraries(context, apk)
        val loader = PathClassLoader(apk.absolutePath, nativeDir?.absolutePath, context.classLoader)
        if (nativeDir != null) {
            val appInfo = ApplicationInfo(info).apply {
                sourceDir = apk.absolutePath
                publicSourceDir = apk.absolutePath
                nativeLibraryDir = nativeDir.absolutePath
            }
            packages[info.packageName] = object : ContextWrapper(context) {
                override fun getPackageName() = info.packageName
                override fun getClassLoader() = loader
                override fun getApplicationInfo() = appInfo
                override fun getPackageCodePath() = apk.absolutePath
                override fun getPackageResourcePath() = apk.absolutePath
            }
        }
        return loader
    }

    private fun extractLibraries(context: Context, apk: File): File? = ZipFile(apk).use { zip ->
        val abis = if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS
        val libs = zip.entries().asSequence().filter {
            it.name.matches(libraryPath) && it.size in 1L..64L * 1024 * 1024
        }.toList()
        val abi = abis.firstOrNull { cpu -> libs.any { it.name.startsWith("lib/$cpu/") } } ?: return null
        val selected = libs.filter { it.name.startsWith("lib/$abi/") }
        require(selected.sumOf { it.size } <= 128L * 1024 * 1024)
        val dir = File(context.codeCacheDir, "extensions/${apk.name}/$abi")
        check(dir.isDirectory || dir.mkdirs())
        val maxLibBytes = 64L * 1024L * 1024L
        val maxTotalBytes = 128L * 1024L * 1024L
        var totalWritten = 0L
        val buf = ByteArray(16 * 1024)
        for (entry in selected) {
            val file = File(dir, entry.name.substringAfterLast('/'))
            // Publish a complete read-only file before loading any classes from this APK.
            val tmp = File.createTempFile("lib", ".tmp", dir)
            try {
                tmp.outputStream().use { output ->
                    check(tmp.setReadOnly())
                    zip.getInputStream(entry).use { input ->
                        var libWritten = 0L
                        while (true) {
                            val r = input.read(buf)
                            if (r == -1) break
                            libWritten += r
                            totalWritten += r
                            check(libWritten <= maxLibBytes && totalWritten <= maxTotalBytes) {
                                "Native library exceeds extraction size limit"
                            }
                            output.write(buf, 0, r)
                        }
                        if (entry.size >= 0L) check(libWritten == entry.size)
                    }
                }
                check(tmp.renameTo(file))
            } finally { tmp.delete() }
        }
        dir
    }

    private val libraryPath = Regex("""lib/[a-zA-Z0-9_-]+/lib[a-zA-Z0-9_.+-]+\.so""")
}
