package com.tsumugi.app.data.model

// Season zero is an optional collection, not a prequel to season one.
internal class EpisodeGuide(episodes: List<EpisodeItem>) {
    val ordered = episodes.sortedWith(compareBy<EpisodeItem> { it.season == 0 }
        .thenBy { it.season }.thenBy { it.episode })
    val bySeason = ordered.groupBy { it.season }

    fun initialSeason(requested: Int?, lastId: String?): Int {
        val last = lastId?.let { id -> ordered.firstOrNull { it.id == id }?.season }
        return requested?.takeIf { it > 0 && it in bySeason }
            ?: last?.takeIf { it > 0 }
            ?: bySeason.keys.firstOrNull { it > 0 }
            ?: bySeason.keys.firstOrNull() ?: 1
    }

    fun playbackQueue(season: Int): List<EpisodeItem> =
        if (season == 0) bySeason[0].orEmpty()
        else ordered.filter { it.season >= season }

    fun resume(season: Int, lastId: String?, completed: Set<String>): EpisodeItem? {
        val queue = playbackQueue(season)
        val last = lastId?.takeIf { id -> bySeason[season]?.any { it.id == id } == true }
        return resumeTarget(queue, last, completed) { it.id }
    }
}
