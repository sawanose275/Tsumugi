package com.tsumugi.app.data.extensions

import java.util.Locale

// A package can publish separate sources for a language and its regional variants.
internal fun sourceLanguage(raw: String, language: String = "pt"): String {
    val tag = raw.trim().replace('_', '-').lowercase(Locale.ROOT)
    if (language != "pt") {
        if (tag in listOf("", "multi", "all")) return when (language) {
            "es" -> "Multilingüe"
            "fr" -> "Multilingue"
            "de" -> "Mehrsprachig"
            "ja" -> "多言語"
            "zh" -> "多语言"
            else -> "Multilingual"
        }
        return Locale.forLanguageTag(tag).getDisplayName(Locale.forLanguageTag(language)).ifBlank { tag }
    }
    return when (tag) {
        "", "multi", "all" -> "Multi-idioma"
        "pt" -> "Português (geral)"
        "pt-br" -> "Português (BR)"
        "pt-pt" -> "Português (Portugal)"
        else -> Locale.forLanguageTag(tag).getDisplayName(Locale.forLanguageTag("pt-BR"))
            .ifBlank { tag }.replaceFirstChar { it.uppercase(Locale.ROOT) }
    }
}

internal fun List<RepoExtensionItem>.uniqueSourceKeys() = distinctBy { it.key }

// Keep original IDs available to old library entries, but expose one Portuguese
// source when the same package publishes a generic and a Brazilian variant.
internal fun List<RepoExtensionItem>.visibleSources(enabled: Set<String>): List<RepoExtensionItem> {
    val hidden = mutableSetOf<String>()
    filterNot { it.isAnime }.groupBy { it.apkKey to it.name.trim().lowercase(Locale.ROOT) }
        .values.forEach { group ->
            val pt = group.singleOrNull { it.lang.equals("pt", true) } ?: return@forEach
            val br = group.singleOrNull { it.lang.replace('_', '-').equals("pt-br", true) } ?: return@forEach
            hidden += if (pt.key in enabled && br.key !in enabled) br.key else pt.key
        }
    return filterNot { it.key in hidden }
}
