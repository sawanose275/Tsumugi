package com.tsumugi.app.data.model

private val chapterLabel = Regex(
    """(?i)(?:\b(?:ch(?:apter)?|cap(?:[íi]tulo)?)\.?\s*#?|#)\s*(\d+(?:[.,]\d+)?[a-z]?)\b"""
)
private val plainNumber = Regex("""(?i)(\d+(?:[.,]\d+)?)([a-z]?)""")
private val volumeLabel = Regex("""(?i)^\s*vol(?:ume)?\.?\s*(\d+)\b""")
private val partLabel = Regex("""(?i)\b(?:parte?|pt)\.?\s*(\d+)\b""")

private fun String.normalNumber(): String? {
    val match = plainNumber.matchEntire(trim()) ?: return null
    return match.groupValues[1].replace(',', '.').toBigDecimal().stripTrailingZeros().toPlainString() +
        match.groupValues[2].lowercase()
}

private fun MangaChapter.numbered(): MangaChapter {
    val declared = chapterNumber?.normalNumber()
    val first = chapterLabel.find(title)
    val label = first?.groupValues?.get(1)?.normalNumber() ?: title.normalNumber()
    // Some directories prepend a truncated integer to the original decimal label.
    val repeated = if (first != null && title.getOrNull(first.range.last + 1) == ':') {
        first.next()?.groupValues?.get(1)?.normalNumber()
    } else null
    val number = when {
        repeated != null && repeated.substringBefore('.') == label && '.' in repeated -> repeated
        declared == null || declared == "0" -> label ?: declared
        else -> declared
    }
    return if (number == chapterNumber) this else copy(chapterNumber = number)
}

// One guide per source. Editions retain their own IDs for reading history and offline files.
internal class ChapterGuide(raw: List<MangaChapter>) {
    val editions = raw.distinctBy { it.id }.map { it.numbered() }
    private val groups = editions.groupBy { it.chapterNumber ?: "id:" + it.id }.values.flatMap { same ->
        if (same.size == 1) return@flatMap listOf(same)
        val volumes = same.map { volumeLabel.find(it.title)?.groupValues?.get(1) }.filterNotNull().distinct()
        val parts = same.map { partLabel.find(it.title)?.groupValues?.get(1) }.filterNotNull().distinct()
        same.groupBy {
            val volume = if (volumes.size > 1) volumeLabel.find(it.title)?.groupValues?.get(1) else null
            val part = if (parts.size > 1) partLabel.find(it.title)?.groupValues?.get(1) else null
            volume to part
        }.values
    }
    val count get() = groups.size

    fun chapters(current: String? = null, read: Set<String> = emptySet(), downloads: Set<String> = emptySet()) =
        groups.map { versions ->
            versions.firstOrNull { it.id == current }
                ?: versions.firstOrNull { it.id in read }
                ?: versions.firstOrNull { it.id in downloads }
                ?: versions.first()
        }

    fun readingOrder(selected: List<MangaChapter>, opened: MangaChapter): List<MangaChapter> {
        val index = groups.indexOfFirst { group -> group.any { it.id == opened.id } }
        return selected.mapIndexed { i, chapter -> if (i == index) opened else chapter }.asReversed()
    }
}
