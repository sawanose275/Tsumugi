package com.tsumugi.app.data.extensions

internal data class AnimeNumber(val season: Int, val episode: Int)

private val pairPattern = Regex(
    """(?i)(?<![\p{L}\d])(?:temporada|season|[st])\s*[:.#-]?\s*(\d{1,3})\s*[-:·|/–.]?\s*(?:epis[oó]dio|episode|ep|e)\s*[.:#-]?\s*(\d{1,5})(?!\d)"""
)
private val crossPattern = Regex("""(?i)(?<!\d)(\d{1,2})\s*x\s*(\d{1,4})(?!\d)""")
private val seasonPattern = Regex("""(?i)\b(?:season|temporada|[st])\s*(\d{1,2})\b""")
private val ordinalSeason = Regex("""(?i)\b(\d{1,2})(?:ª|º|a|st|nd|rd|th)?\s*(?:temporada|season)\b""")
private val episodePattern = Regex("""(?i)\b(?:epis[oó]dio|episode|ep|e)\s*[.:#-]?\s*(\d{1,5})\b""")

internal fun animeSeason(title: String): Int? =
    (seasonPattern.find(title) ?: ordinalSeason.find(title))?.groupValues?.get(1)?.toIntOrNull()

internal fun animeNumber(name: String, number: Float, fallback: Int, defaultSeason: Int = 1): AnimeNumber {
    val pair = pairPattern.find(name) ?: crossPattern.find(name)
    if (pair != null) return AnimeNumber(pair.groupValues[1].toInt(), pair.groupValues[2].toInt())
    val episode = episodePattern.find(name)?.groupValues?.get(1)?.toIntOrNull()
        ?: number.takeIf { it.isFinite() && it >= 1 }?.toInt() ?: fallback
    return AnimeNumber(animeSeason(name) ?: defaultSeason, episode)
}
