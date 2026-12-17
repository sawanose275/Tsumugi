package com.tsumugi.app.data.local

import android.content.Context
import android.net.Uri
import com.tsumugi.app.data.model.MangaPage
import com.tsumugi.app.data.model.ReadingSubtype
import com.tsumugi.app.platform.platformOpenInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipInputStream

data class CbzMetadata(
    val subtype: ReadingSubtype,
    val isWebtoon: Boolean = false
)

object LocalMediaReaders {
    private val imageExtRegex = Regex("\\.(jpe?g|png|webp|gif|bmp)$", RegexOption.IGNORE_CASE)

    suspend fun inspectCbzMetadata(
        context: Context,
        uri: Uri,
        displayName: String = ""
    ): CbzMetadata = inspectCbzMetadata(context, uri.toString(), displayName)

    suspend fun inspectCbzMetadata(
        context: Context,
        uriOrPath: String,
        displayName: String = ""
    ): CbzMetadata = withContext(Dispatchers.IO) {
        var comicInfoXml: String? = null
        runCatching {
            platformOpenInputStream(context, uriOrPath)?.use { stream ->
                ZipInputStream(stream).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val lower = entry.name.substringAfterLast('/').lowercase()
                        if (!entry.isDirectory && lower == "comicinfo.xml") {
                            comicInfoXml = zis.readBytes().toString(Charsets.UTF_8)
                            break
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
        }
        val xml = comicInfoXml
        if (!xml.isNullOrBlank()) {
            fun tag(name: String): String =
                Regex("<$name>(.*?)</$name>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(xml)?.groupValues?.getOrNull(1)?.trim().orEmpty()

            val formatTag = tag("Format").lowercase()
            val genreTag = tag("Genre").lowercase()
            val langTag = tag("LanguageISO").lowercase()
            val webtoon = formatTag.contains("web") || genreTag.contains("webtoon") || genreTag.contains("long strip")
            val subtype = when {
                genreTag.contains("manhwa") || formatTag.contains("manhwa") || langTag == "ko" -> ReadingSubtype.MANHWA
                genreTag.contains("manhua") || formatTag.contains("manhua") || langTag.startsWith("zh") -> ReadingSubtype.MANHUA
                else -> ReadingSubtype.MANGA
            }
            return@withContext CbzMetadata(
                subtype = subtype,
                isWebtoon = webtoon || subtype == ReadingSubtype.MANHWA || subtype == ReadingSubtype.MANHUA
            )
        }
        val lowerName = displayName.lowercase()
        val subtype = when {
            "manhwa" in lowerName || "webtoon" in lowerName -> ReadingSubtype.MANHWA
            "manhua" in lowerName -> ReadingSubtype.MANHUA
            else -> ReadingSubtype.MANGA
        }
        CbzMetadata(
            subtype = subtype,
            isWebtoon = subtype == ReadingSubtype.MANHWA || subtype == ReadingSubtype.MANHUA || "webtoon" in lowerName
        )
    }

    suspend fun extractCbz(
        context: Context,
        uri: Uri,
        mediaId: String
    ): List<MangaPage> = extractCbzPages(context, mediaId, uri.toString())

    suspend fun extractCbzPages(
        context: Context,
        mediaId: String,
        uriOrPath: String
    ): List<MangaPage> = withContext(Dispatchers.IO) {
        val safeId = mediaId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val outDir = File(context.cacheDir, "cbz/$safeId")
        val existing = outDir.listFiles()?.filter { it.isFile && imageExtRegex.containsMatchIn(it.name) }
            ?.sortedWith(compareBy { naturalKey(it.name) }).orEmpty()
        if (existing.isNotEmpty()) {
            return@withContext existing.mapIndexed { idx, file ->
                MangaPage(index = idx, url = Uri.fromFile(file).toString())
            }
        }
        outDir.mkdirs()
        val extracted = mutableListOf<File>()
        platformOpenInputStream(context, uriOrPath)?.use { stream ->
            ZipInputStream(stream).use { zis ->
                var idx = 0
                var entry = zis.nextEntry
                while (entry != null) {
                    val base = entry.name.substringAfterLast('/')
                    if (!entry.isDirectory && imageExtRegex.containsMatchIn(base)) {
                        val ext = base.substringAfterLast('.', "jpg")
                        val safeName = "%05d_%s.%s".format(
                            idx++,
                            base.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9._-]"), "_").take(40),
                            ext
                        )
                        val target = File(outDir, safeName)
                        target.outputStream().buffered().use { out -> zis.copyTo(out) }
                        extracted.add(target)
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
        extracted.sortedWith(compareBy { naturalKey(it.name) })
            .mapIndexed { idx, file -> MangaPage(index = idx, url = Uri.fromFile(file).toString()) }
    }

    private fun naturalKey(name: String): String =
        name.lowercase().replace(Regex("\\d+")) { it.value.padStart(10, '0') }
}
