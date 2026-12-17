package com.tsumugi.app.data.downloads

import java.security.MessageDigest

private val byteRange = Regex("""bytes (\d+)-(\d+)/(\d+)""", RegexOption.IGNORE_CASE)

// We request the entire tail. Never promote a truncated response to a complete video.
internal fun validByteRange(header: String?, offset: Long, length: Long): Boolean {
    val match = byteRange.matchEntire(header?.trim() ?: return false) ?: return false
    val (start, end, total) = match.destructured
    val size = total.toLongOrNull() ?: return false
    return offset >= 0 && start.toLongOrNull() == offset && size > offset &&
        end.toLongOrNull() == size - 1 && (length < 0 || length == size - offset)
}

private val unsafe = Regex("[^a-zA-Z0-9._-]")

internal fun downloadFileKey(raw: String): String {
    val clean = raw.replace(unsafe, "_").take(72)
    if (clean == raw && clean.isNotBlank() && clean != "." && clean != "..") return clean
    val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
    return clean.take(48) + "~" + digest.take(10).joinToString("") { "%02x".format(it) }
}
