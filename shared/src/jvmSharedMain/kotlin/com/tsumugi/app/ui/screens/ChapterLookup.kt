package com.tsumugi.app.ui.screens

import com.tsumugi.app.data.model.MangaChapter

internal suspend fun lookupChapters(
    title: String, aliases: List<String>, lookup: suspend (String) -> List<MangaChapter>
): List<MangaChapter> {
    val names = (listOf(title) + aliases).map { it.trim() }.filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }.take(3)
    var missing: Exception? = null
    for (name in names) {
        val chapters = try {
            lookup(name)
        } catch (error: Exception) {
            if (error is kotlinx.coroutines.CancellationException ||
                generateSequence<Throwable>(error) { it.cause }.none {
                    it is eu.kanade.tachiyomi.network.HttpException && it.code == 404
                }) throw error
            // A stale title link must not prevent a lookup by the original title.
            missing = error
            continue
        }
        if (chapters.isNotEmpty()) return chapters
    }
    missing?.let { throw it }
    return emptyList()
}
