package com.tsumugi.app.data.extensions

import java.text.Normalizer
import kotlin.math.abs

private val seasonSuffix = Regex("""(?i)\s*[-:–(]?\s*\b(?:(?:season|temporada|s)\s*\d{1,2}|\d{1,2}(?:st|nd|rd|th|ª|º|a)?\s*(?:season|temporada))\s*\)?$""")
private val edition = Regex("""(?i)\s*[-–( \[]+\s*(?:dub(?:lado)?|legendado|sub|pt-br)\s*[)\]]?\s*$""")
private val movieMarker = Regex("""(?i)(?:[:\-–]\s*)?\b(?:the\s+movie|movie|o\s+filme|filme|gekijouban)\b""")
private val yearDigits = Regex("""\d{4}""")
private val stopWords = setOf("the", "a", "an", "of", "movie", "filme", "gekijouban")

private fun base(raw: String) = raw.trim().replace(edition, "").replace(seasonSuffix, "").trim()
private fun nameKey(raw: String) = Normalizer.normalize(base(raw), Normalizer.Form.NFD)
    .lowercase().replace(Regex("""\p{M}+"""), "").replace(Regex("""[^\p{L}\p{N}]+"""), "")
private fun movieKey(raw: String) = nameKey(base(raw).replace(movieMarker, " "))
private fun significantTokens(raw: String): Set<String> = Normalizer.normalize(base(raw).replace(movieMarker, " "), Normalizer.Form.NFD)
    .lowercase()
    .replace(Regex("""\p{M}+"""), "")
    .split(Regex("""[^\p{L}\p{N}]+"""))
    .filter { it.isNotBlank() && it !in stopWords }
    .toSet()

internal class AnimeNames(title: String, aliases: List<String>, val isMovie: Boolean = false) {
    private val full = (listOf(title) + aliases).filter { it.isNotBlank() }.distinct()
    val season = if (isMovie) null else full.firstNotNullOfOrNull { animeSeason(it) }
    val queries = if (isMovie) {
        full.map(::base).filter { it.isNotBlank() }.distinctBy { it.lowercase() }
    } else {
        (full.map(::base) + full.mapNotNull {
            val prefix = base(it).substringBefore(':').trim()
            prefix.takeIf { p -> p.length >= 4 && !p.equals(base(it), ignoreCase = true) }
        })
            .filter { it.isNotBlank() }.distinctBy { it.lowercase() }
    }
    private val exactKeys = full.map(::nameKey).filter { it.isNotBlank() }.toSet()
    private val movieKeys = full.map(::movieKey).filter { it.isNotBlank() }.toSet()
    private val anyHasMovieMarker = full.any { movieMarker.containsMatchIn(it) }
    private val queryTokens = full.map(::significantTokens).filter { it.isNotEmpty() }
    private val keys = queries.map(::nameKey).filter { it.isNotBlank() }.toSet()

    fun matches(name: String): Boolean {
        val k = nameKey(name)
        if (k.isBlank()) return false
        if (k in keys) return true
        // When matching movies on anime extensions, allow "The Movie" <-> "Movie" <-> "Filme",
        // but never let "Title: the Movie" match the bare TV series "Title".
        return isMovie && (!anyHasMovieMarker || movieMarker.containsMatchIn(name)) && movieKey(name) in movieKeys
    }

    fun rank(name: String, wanted: Int): Int {
        if (!matches(name)) return -1
        if (isMovie) return if (edition.containsMatchIn(name)) 0 else 1
        val explicit = animeSeason(name)
        if (explicit != null && explicit != wanted) return -1
        return (if (explicit == wanted) 4 else 0) + (if (edition.containsMatchIn(name)) 0 else 1)
    }

    fun scoreCinemetaMatch(
        candidateName: String,
        releaseInfo: String?,
        expectedYear: String?,
        candidateIsMovie: Boolean
    ): Int {
        val expYear = expectedYear?.let { yearDigits.find(it)?.value?.toIntOrNull() }
        val years = releaseInfo?.let { yearDigits.findAll(it).mapNotNull { m -> m.value.toIntOrNull() }.toList() }.orEmpty()
        val ongoing = releaseInfo?.trim()?.let { it.endsWith("-") || it.endsWith("–") } == true

        val yearBonus = if (expYear != null && years.isNotEmpty()) {
            if (candidateIsMovie) {
                val diff = abs(years.first() - expYear)
                if (diff > 1) return -1
                if (diff == 0) 40 else 20
            } else {
                val start = years.first()
                val end = if (ongoing) 9999 else years.last()
                when {
                    expYear in (start - 1)..(end + 1) -> if (expYear == start) 40 else 20
                    (season != null && season > 1) && expYear >= start -> 10
                    else -> return -1
                }
            }
        } else 0

        val candExact = nameKey(candidateName)
        val candMovie = movieKey(candidateName)
        val titleScore = when {
            candExact.isNotBlank() && candExact in exactKeys -> 100
            isMovie == candidateIsMovie && candMovie.isNotBlank() && candMovie in movieKeys -> 90
            !isMovie && !candidateIsMovie && matches(candidateName) -> 80
            else -> {
                val candTokens = significantTokens(candidateName)
                val bestOverlap = queryTokens.maxOfOrNull { qTokens ->
                    if (candTokens.isEmpty() || qTokens.isEmpty()) 0.0
                    else {
                        val common = candTokens.intersect(qTokens).size
                        val minSize = minOf(candTokens.size, qTokens.size)
                        val maxSize = maxOf(candTokens.size, qTokens.size)
                        when {
                            common == minSize && common.toDouble() / maxSize >= 0.65 -> 75.0
                            common >= 2 && common.toDouble() / maxSize >= 0.75 -> 70.0
                            else -> 0.0
                        }
                    }
                } ?: 0.0
                if (bestOverlap > 0.0 && (expYear == null || yearBonus > 0)) bestOverlap.toInt() else return -1
            }
        }

        return titleScore + yearBonus
    }
}
