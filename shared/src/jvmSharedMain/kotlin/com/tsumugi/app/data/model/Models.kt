package com.tsumugi.app.data.model

data class CatalogItem(
    val id: String,
    val type: MediaType,
    val subtype: VideoSubtype? = null,
    val source: String,
    val title: String,
    val subtitle: String? = null,
    val description: String? = null,
    val coverUrl: String? = null,
    val backdropUrl: String? = null,
    val year: String? = null,
    val rating: String? = null,
    val genres: List<String> = emptyList(),
    val imdbId: String? = null,
    val tmdbId: String? = null,
    val alternateTitles: List<String> = emptyList(),
    val malId: String? = null,
    val format: String? = null,
    val publication: String? = null,
    val popularity: Int? = null,
    val language: String? = null,
    val credits: List<String> = emptyList(),
    val readingSubtype: ReadingSubtype? = null,
    val isWebtoon: Boolean = false,
    val countryOfOrigin: String? = null
)

data class CatalogShelf(
    val id: String,
    val title: String,
    val categoryKey: String,
    val items: List<CatalogItem>,
    val subtitle: String? = null,
    val sourceBadge: String? = null,
    val browseKey: String? = null
)

data class EpisodeItem(
    val id: String,
    val title: String,
    val season: Int,
    val episode: Int,
    val thumbnail: String? = null,
    val overview: String? = null,
    val released: String? = null
)

data class ExternalSubtitle(
    val id: String,
    val url: String,
    val language: String,
    val label: String
)

data class StreamSource(
    val id: String,
    val sourceName: String,
    val title: String,
    val description: String? = null,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<ExternalSubtitle> = emptyList(),
    val playbackClient: okhttp3.OkHttpClient? = null,
    val isExternalLink: Boolean = false
)

data class MangaChapter(
    val id: String,
    val title: String,
    val chapterNumber: String? = null,
    val language: String? = null,
    val scanlator: String? = null,
    val pagesCount: Int? = null,
    val sourceKind: String,
    val sourceName: String,
    val apkPackage: String? = null,
    val chapterUrl: String? = null
)

data class MangaPage(
    val index: Int,
    val url: String,
    val headers: Map<String, String> = emptyMap()
)
