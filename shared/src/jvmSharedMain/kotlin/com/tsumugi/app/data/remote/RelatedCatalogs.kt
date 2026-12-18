package com.tsumugi.app.data.remote

private val kitsuCategories = setOf(
    "action", "adventure", "comedy", "drama", "fantasy", "horror", "mystery", "romance",
    "sports", "thriller", "supernatural", "psychological", "music", "sci-fi", "slice-of-life"
)

internal fun kitsuCategory(genres: List<String>): String? = genres.asSequence()
    .map { it.trim().lowercase().replace(' ', '-') }
    .firstOrNull { it in kitsuCategories }
