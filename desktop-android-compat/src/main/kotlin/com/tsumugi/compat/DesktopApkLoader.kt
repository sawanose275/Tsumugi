package com.tsumugi.compat

import com.googlecode.d2j.dex.Dex2jar
import com.googlecode.d2j.reader.MultiDexFileReader
import net.dongliu.apk.parser.ApkFile
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URLClassLoader
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

data class DesktopApkManifest(
    val packageName: String,
    val versionName: String,
    val extensionClasses: List<String>,
    val animeExtensionClasses: List<String>,
    val nativeLibraries: List<String>
)

/**
 * Translates Android extension APKs (Mihon / Aniyomi) and DEX `.jar` packs (Kotatsu)
 * into cached JVM `.jar` archives using dex2jar + apk-parser and loads them via URLClassLoader.
 */
object DesktopApkLoader {
    private val nativeLibRegex = Regex("""^lib/[^/]+/lib.+\.so$""")

    fun inspectApk(apkFile: File): DesktopApkManifest {
        val nativeLibs = ZipFile(apkFile).use { zip ->
            zip.entries().asSequence()
                .filter { !it.isDirectory && it.name.matches(nativeLibRegex) }
                .map { it.name }
                .toList()
        }

        ApkFile(apkFile).use { apk ->
            val meta = apk.apkMeta
            val xml = apk.manifestXml
            val doc = DocumentBuilderFactory.newInstance()
                .apply {
                    setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                }
                .newDocumentBuilder()
                .parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))

            val extClasses = mutableListOf<String>()
            val animeClasses = mutableListOf<String>()
            val metaNodes = doc.getElementsByTagName("meta-data")
            for (i in 0 until metaNodes.length) {
                val el = metaNodes.item(i) as? Element ?: continue
                val name = el.getAttribute("android:name").ifBlank { el.getAttribute("name") }
                val value = el.getAttribute("android:value").ifBlank { el.getAttribute("value") }
                if (value.isBlank()) continue
                when (name) {
                    "tachiyomi.extension.class" ->
                        extClasses += value.split(';').map { it.trim() }.filter { it.isNotBlank() }
                    "tachiyomi.animeextension.class" ->
                        animeClasses += value.split(';').map { it.trim() }.filter { it.isNotBlank() }
                }
            }

            return DesktopApkManifest(
                packageName = meta.packageName.orEmpty(),
                versionName = meta.versionName.orEmpty(),
                extensionClasses = extClasses,
                animeExtensionClasses = animeClasses,
                nativeLibraries = nativeLibs
            )
        }
    }

    fun hasJvmClasses(archive: File): Boolean = runCatching {
        ZipFile(archive).use { zip ->
            zip.entries().asSequence().any { !it.isDirectory && it.name.endsWith(".class") }
        }
    }.getOrDefault(false)

    fun hasDexBytecode(archive: File): Boolean = runCatching {
        ZipFile(archive).use { zip ->
            zip.entries().asSequence().any { !it.isDirectory && it.name.matches(Regex("""classes\d*\.dex""")) }
        }
    }.getOrDefault(false)

    /**
     * Converts all `classes*.dex` entries in [archive] (APK or d8 `.jar`) to a single cached JVM `.jar`.
     * If [archive] already contains JVM `.class` entries and no DEX, returns [archive] directly.
     */
    fun ensureJvmJar(archive: File, cacheDir: File): File {
        if (hasJvmClasses(archive) && !hasDexBytecode(archive)) {
            return archive
        }
        cacheDir.mkdirs()
        val digest = sha256Short(archive)
        val cachedJar = File(cacheDir, "${archive.nameWithoutExtension}_$digest.jar")
        if (cachedJar.isFile && cachedJar.length() > 128L) {
            return cachedJar
        }

        val tmpOut = Files.createTempFile(cacheDir.toPath(), "dex2jar_", ".jar").toFile()
        try {
            val archiveBytes = archive.readBytes()
            val reader = MultiDexFileReader.open(archiveBytes)
            Dex2jar.from(reader)
                .skipDebug(true)
                .noCode(false)
                .to(tmpOut.toPath())

            // Copy non-dex/non-signature resources (e.g., META-INF/services, assets) into the translated JAR if any.
            val mergedTmp = Files.createTempFile(cacheDir.toPath(), "merged_", ".jar").toFile()
            try {
                mergeResources(tmpOut, archive, mergedTmp)
                if (cachedJar.exists()) cachedJar.delete()
                if (!mergedTmp.renameTo(cachedJar)) {
                    mergedTmp.copyTo(cachedJar, overwrite = true)
                    mergedTmp.delete()
                }
            } finally {
                if (mergedTmp.exists()) mergedTmp.delete()
            }
            return cachedJar
        } finally {
            if (tmpOut.exists()) tmpOut.delete()
        }
    }

    fun createClassLoader(archive: File, cacheDir: File, parent: ClassLoader): URLClassLoader {
        val jvmJar = ensureJvmJar(archive, cacheDir)
        return URLClassLoader(arrayOf(jvmJar.toURI().toURL()), parent)
    }

    private fun mergeResources(translatedJar: File, sourceArchive: File, outputJar: File) {
        val seen = HashSet<String>()
        ZipOutputStream(outputJar.outputStream().buffered()).use { zos ->
            ZipFile(translatedJar).use { z1 ->
                val entries = z1.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory || !seen.add(entry.name)) continue
                    zos.putNextEntry(ZipEntry(entry.name))
                    z1.getInputStream(entry).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            ZipFile(sourceArchive).use { z2 ->
                val entries = z2.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    val name = entry.name
                    if (name.endsWith(".dex") || name.startsWith("META-INF/MANIFEST.MF") ||
                        name.endsWith(".SF") || name.endsWith(".RSA") || name.endsWith(".DSA") ||
                        name == "AndroidManifest.xml" || name == "resources.arsc" ||
                        name.startsWith("res/") || name.startsWith("lib/")
                    ) continue
                    if (!seen.add(name)) continue
                    zos.putNextEntry(ZipEntry(name))
                    z2.getInputStream(entry).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }
    }

    private fun sha256Short(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val r = input.read(buf)
                if (r <= 0) break
                md.update(buf, 0, r)
            }
        }
        return md.digest().take(8).joinToString("") { "%02x".format(it) }
    }
}
