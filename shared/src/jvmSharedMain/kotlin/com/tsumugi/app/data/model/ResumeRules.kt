package com.tsumugi.app.data.model

internal fun <T> resumeTarget(ordered: List<T>, last: String?, completed: Set<String>, id: (T) -> String): T? {
    val index = ordered.indexOfFirst { id(it) == last }
    if (index < 0) return ordered.firstOrNull { id(it) !in completed } ?: ordered.firstOrNull()
    if (last !in completed) return ordered[index]
    return ordered.asSequence().drop(index + 1).firstOrNull { id(it) !in completed } ?: ordered[index]
}

internal fun activeTime(ms: Long): String {
    val minutes = ms / 60000
    return "${minutes / 60} h ${minutes % 60} min ${ms / 1000 % 60} s"
}
