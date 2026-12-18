package com.tsumugi.app.ui.screens

import com.tsumugi.app.data.model.MangaChapter

internal suspend fun lookupChapters(
    title: String, aliases: List<String>, lookup: suspend (String) -> List<MangaChapter>
): List<MangaChapter> {
    val names = (listOf(title) + aliases).map { it.trim() }.filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }.take(3)
    for (name in names) {
        val chapters = lookup(name)
        if (chapters.isNotEmpty()) return chapters
    }
    return emptyList()
}
