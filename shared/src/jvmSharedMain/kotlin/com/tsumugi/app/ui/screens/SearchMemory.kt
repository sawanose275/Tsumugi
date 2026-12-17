package com.tsumugi.app.ui.screens

import com.tsumugi.app.data.model.*
import java.text.Normalizer
import java.util.Locale

private val accents = Regex("""\p{M}+""")
private val separators = Regex("""[^\p{L}\p{N}]+""")
internal fun folded(text: String) = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
    .replace(accents, "").replace(separators, " ").trim()

private val names = mapOf(
    "aot" to "Attack on Titan", "snk" to "Attack on Titan", "fma" to "Fullmetal Alchemist",
    "fmab" to "Fullmetal Alchemist Brotherhood", "bnha" to "My Hero Academia",
    "jjk" to "Jujutsu Kaisen", "kny" to "Demon Slayer", "sao" to "Sword Art Online",
    "opm" to "One Punch Man", "hxh" to "Hunter x Hunter", "dbz" to "Dragon Ball Z",
    "ataque dos titas" to "Attack on Titan", "diarios de uma apotecaria" to "The Apothecary Diaries",
    "o diario de uma apotecaria" to "The Apothecary Diaries", "o conto de uma apotecaria" to "The Apothecary Diaries",
    "shingeki no kyojin" to "Attack on Titan", "boku no hero academia" to "My Hero Academia",
    "kimetsu no yaiba" to "Demon Slayer", "sousou no frieren" to "Frieren",
    "kusuriya no hitorigoto" to "The Apothecary Diaries"
)
internal fun nearTitle(a: String, b: String): Boolean {
    val limit = if (a.length >= 10) 2 else 1
    if (a.length < 4 || kotlin.math.abs(a.length - b.length) > limit || a.length > 90) return false
    val row = IntArray(b.length + 1) { it }
    for (i in a.indices) {
        var prev = row[0]
        row[0] = i + 1
        for (j in b.indices) {
            val old = row[j+1]
            row[j+1] = minOf(old+1, row[j]+1, prev + if (a[i] == b[j]) 0 else 1)
            prev = old
        }
        if (row.min() > limit) return false
    }
    return row.last() <= limit
}

internal fun expandTitle(raw: String, known: List<String>): String {
    val q = folded(raw)
    names[q]?.let { return it }
    known.firstOrNull { folded(it) == q }?.let { return it }
    // Allow typo correction only on 6+ char queries and never rewrite singular <-> plural pairs (e.g. Monster -> Monsters)
    if (q.length < 6) return raw
    return (names.values + known).firstOrNull { cand ->
        val fc = folded(cand)
        fc != "${q}s" && q != "${fc}s" && nearTitle(q, fc)
    } ?: raw
}

private fun formatsConflict(a: String?, b: String?): Boolean {
    if (a.isNullOrBlank() || b.isNullOrBlank()) return false
    val na = a.uppercase(Locale.ROOT)
    val nb = b.uppercase(Locale.ROOT)
    if (na == nb) return false
    val movieSet = setOf("MOVIE")
    val seriesSet = setOf("TV", "TV_SHORT", "ONA", "OVA", "SPECIAL")
    val novelSet = setOf("NOVEL")
    val comicSet = setOf("MANGA", "ONE_SHOT")
    return (na in movieSet && nb in seriesSet) || (nb in movieSet && na in seriesSet) ||
        (na in novelSet && nb in comicSet) || (nb in novelSet && na in comicSet)
}

internal data class Hit(val source: String, val label: String, val item: CatalogItem)
internal fun groupHits(hits: List<Hit>): List<List<Hit>> {
    val index = mutableMapOf<String, MutableList<MutableList<Hit>>>()
    val groups = mutableListOf<MutableList<Hit>>()
    for (hit in hits) {
        val item = hit.item
        val kind = item.subtype?.name ?: item.type.name
        val keys = buildList {
            add("id/${item.id}")
            item.imdbId?.let { add("imdb/$kind/$it") }
            item.tmdbId?.let { add("tmdb/$kind/$it") }
            item.malId?.takeIf { (it.toIntOrNull() ?: 0) > 0 }?.let { add("mal/$kind/$it") }
            (listOf(item.title) + item.alternateTitles).forEach {
                val key = folded(it)
                    .removeSuffix(" dublado")
                    .removeSuffix(" legendado")
                    .removeSuffix(" dub")
                    .removeSuffix(" sub")
                    .removeSuffix(" pt br")
                    .trim()
                if (key.isNotBlank()) add("title/$kind/$key")
            }
        }
        val group = keys.firstNotNullOfOrNull { key ->
            index[key]?.firstOrNull { bucket ->
                bucket.none { it.source == hit.source && it.item.id != item.id } &&
                    (!key.startsWith("title/") || bucket.none {
                        val other = it.item
                        (item.year != null && other.year != null && item.year != other.year) ||
                            (item.imdbId != null && other.imdbId != null && item.imdbId != other.imdbId) ||
                            (item.malId != null && other.malId != null && item.malId != other.malId) ||
                            formatsConflict(item.format, other.format)
                    })
            }
        } ?: mutableListOf<Hit>().also { groups.add(it) }
        if (group.none { it.item.id == item.id }) group.add(hit)
        keys.forEach { key ->
            val list = index.getOrPut(key) { mutableListOf() }
            if (group !in list) list.add(group)
        }
    }
    return groups
}

internal class SearchMemory {
    val results = object : LinkedHashMap<String,Pair<Long,List<CatalogItem>>>(64,.75f,true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String,Pair<Long,List<CatalogItem>>>) = size > 96
    }
    val failures = mutableMapOf<String,Pair<Int,Long>>()
    var filters = emptyMap<String,String>()
}
