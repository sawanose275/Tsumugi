package com.tsumugi.app.data.remote

import com.tsumugi.app.data.local.ExtensionEntity
import com.tsumugi.app.data.local.HistoryEntity
import com.tsumugi.app.data.local.LibraryEntity
import com.tsumugi.app.data.model.AppSettings
import com.tsumugi.app.data.model.CatalogItem
import com.tsumugi.app.data.model.CatalogShelf
import com.tsumugi.app.data.model.EpisodeItem
import com.tsumugi.app.data.model.ExtensionKind
import com.tsumugi.app.data.model.LetterboxdListConfig
import com.tsumugi.app.data.model.MediaTabs
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.data.model.ReadingSubtype
import com.tsumugi.app.data.model.VideoSubtype
import com.tsumugi.app.ui.theme.TsumugiI18n
import com.tsumugi.app.ui.theme.TsumugiStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import eu.kanade.tachiyomi.network.await
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class VideoMetaDetail(
    val id: String,
    val tmdbId: String?,
    val title: String,
    val description: String?,
    val coverUrl: String?,
    val backdropUrl: String?,
    val year: String?,
    val rating: String?,
    val runtime: String?,
    val genres: List<String>,
    val episodes: List<EpisodeItem>,
    val mediaKind: String? = null
)

data class BrowsePageResult(
    val items: List<CatalogItem>,
    val hasMore: Boolean,
    val availableGenres: List<String> = emptyList()
)

private data class SeasonDescriptor(
    val apiSeason: String,
    val year: Int,
    val labelPt: String
)

private data class LetterboxdRawFilm(
    val title: String,
    val year: String?,
    val posterUrl: String?
)

private data class AniListBatchSpec(
    val alias: String,
    val shelfId: String,
    val title: String,
    val mediaKind: String,
    val categoryKey: String,
    val browseKey: String,
    val filterArgs: String,
    val subtitle: String? = null,
    val perPage: Int = 24
)

class CatalogRepository(private val http: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true }
    private val itemCache = ConcurrentHashMap<String, CatalogItem>()
    private val shelfCache = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, List<CatalogShelf>>(24, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<CatalogShelf>>): Boolean = size > 24
        }
    )
    private val shelfFetchedAt = ConcurrentHashMap<String, Long>()
    private val browseSeedCache = ConcurrentHashMap<String, List<CatalogItem>>()
    private val addonCatalogsCache = ConcurrentHashMap<String, List<StremioCatalogDescriptor>>()
    private val letterboxdRawCache = ConcurrentHashMap<String, List<LetterboxdRawFilm>>()
    private val resolveSemaphore = Semaphore(4)
    private val jikanMutex = Mutex()
    @Volatile private var jikanNextAt = 0L

    companion object {
        val MOVIE_GENRES = listOf(
            "Action", "Adventure", "Comedy", "Crime", "Drama",
            "Fantasy", "Horror", "Mystery", "Romance", "Sci-Fi", "Thriller"
        )
        val SERIES_GENRES = listOf(
            "Action", "Comedy", "Crime", "Drama", "Fantasy",
            "Mystery", "Sci-Fi", "Thriller"
        )
        val ANIME_GENRES = listOf(
            "Action", "Adventure", "Comedy", "Drama", "Fantasy",
            "Horror", "Mystery", "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Thriller"
        )
        val MANGA_GENRES = listOf(
            "Action", "Adventure", "Comedy", "Drama", "Fantasy",
            "Horror", "Mystery", "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports"
        )

        private val EXCLUDED_CINEMETA_GENRES = setOf(
            "Short", "Documentary", "Talk-Show", "News", "Reality-TV", "Game-Show", "Music"
        )

        private const val ANILIST_MEDIA_FIELDS = """
            id
            title { romaji english native }
            idMal format status popularity countryOfOrigin
            coverImage { extraLarge large }
            bannerImage
            description(asHtml: false)
            seasonYear
            startDate { year }
            averageScore
            genres
        """
    }

    suspend fun searchMal(query: String, manga: Boolean): List<CatalogItem> {
        val kind = if (manga) "manga" else "anime"
        val encoded = URLEncoder.encode(query, "UTF-8")
        val data = withTransientRetry {
            getJikanJson("https://api.jikan.moe/v4/$kind?q=$encoded&sfw=true&limit=15")
        }["data"] as? JsonArray
        return data.orEmpty().mapNotNull { parseJikanMedia(it.jsonObject, manga) }
    }

    suspend fun searchCredits(query: String, mode: String): List<CatalogItem> {
        val studio = mode == "Studio"
        val entity = if (studio) "Studio" else "Staff"
        val connection = if (studio) "media" else "staffMedia"
        val role = if (studio) "" else "staffRole"
        val doc = "query { $entity(search: ${JsonPrimitive(query)}) { $connection(perPage: 50, sort: [POPULARITY_DESC]) { edges { $role node { type isAdult $ANILIST_MEDIA_FIELDS } } } } }"
        val response = executeAniListQuery(doc)
        val person = response["data"]?.jsonObject?.get(entity) as? JsonObject ?: return emptyList()
        val edges = person[connection]?.jsonObject?.get("edges") as? JsonArray ?: return emptyList()
        return edges.mapNotNull {
            val job = it.jsonObject["staffRole"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (mode == "Director" && !job.contains("director", true)) return@mapNotNull null
            if (mode == "Author" && !Regex("story|original|author|script|art", RegexOption.IGNORE_CASE).containsMatchIn(job)) return@mapNotNull null
            val node = it.jsonObject["node"] as? JsonObject ?: return@mapNotNull null
            if (node["isAdult"]?.jsonPrimitive?.contentOrNull != "false") return@mapNotNull null
            val mediaType = node["type"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            parseAniListMediaObject(node, mediaType)?.copy(credits = listOf(query, job))
        }
    }

    suspend fun franchise(item: CatalogItem): List<Pair<String,CatalogItem>> {
        val id = item.id.substringAfterLast('-').toIntOrNull() ?: return emptyList()
        if (!item.id.startsWith("al-")) return emptyList()
        val doc = "query { Media(id: $id) { relations { edges { relationType node { type isAdult $ANILIST_MEDIA_FIELDS } } } } }"
        val media = executeAniListQuery(doc)["data"]?.jsonObject?.get("Media") as? JsonObject ?: return emptyList()
        val edges = media["relations"]?.jsonObject?.get("edges") as? JsonArray ?: return emptyList()
        return edges.mapNotNull {
            val node = it.jsonObject["node"] as? JsonObject ?: return@mapNotNull null
            if (node["isAdult"]?.jsonPrimitive?.contentOrNull != "false") return@mapNotNull null
            val mediaType = node["type"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val relType = it.jsonObject["relationType"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val related = parseAniListMediaObject(node, mediaType) ?: return@mapNotNull null
            relType to related
        }
    }

    @Volatile var hiddenGenres: Set<String> = emptySet()
    fun allowed(item: CatalogItem) = item.genres.none { it.lowercase() in hiddenGenres }
    private fun discoverable(item: CatalogItem) = allowed(item) && item.matchesExploreFormat()
    fun suggestions() = itemCache.values.toList().takeLast(1200)

    fun getCachedItem(id: String): CatalogItem? = itemCache[id]

    fun getCachedBrowseSeed(browseKey: String): List<CatalogItem> =
        browseSeedCache[browseKey].orEmpty()

    fun rememberItem(item: CatalogItem) {
        itemCache[item.id] = item
    }

    fun clearShelfCache() {
        shelfCache.clear()
        shelfFetchedAt.clear()
        addonCatalogsCache.clear()
        letterboxdRawCache.clear()
    }

    private fun remember(items: List<CatalogItem>) {
        items.forEach { itemCache[it.id] = it }
    }

    private fun rememberShelf(shelf: CatalogShelf): CatalogShelf {
        remember(shelf.items)
        shelf.browseKey?.let { key ->
            if (shelf.items.isNotEmpty()) browseSeedCache[key] = shelf.items
        }
        return shelf
    }

    private fun currentAnimeSeason(): SeasonDescriptor {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH)
        return when (month) {
            in 0..2 -> SeasonDescriptor("WINTER", year, "Inverno $year")
            in 3..5 -> SeasonDescriptor("SPRING", year, "Primavera $year")
            in 6..8 -> SeasonDescriptor("SUMMER", year, "Verão $year")
            else -> SeasonDescriptor("FALL", year, "Outono $year")
        }
    }

    private fun nextAnimeSeason(): SeasonDescriptor {
        val cur = currentAnimeSeason()
        return when (cur.apiSeason) {
            "WINTER" -> SeasonDescriptor("SPRING", cur.year, "Primavera ${cur.year}")
            "SPRING" -> SeasonDescriptor("SUMMER", cur.year, "Verão ${cur.year}")
            "SUMMER" -> SeasonDescriptor("FALL", cur.year, "Outono ${cur.year}")
            else -> SeasonDescriptor("WINTER", cur.year + 1, "Inverno ${cur.year + 1}")
        }
    }

    @Volatile private var aniListRetryAfter = 0L

    private suspend fun <T> withTransientRetry(block: suspend () -> T): T {
        return try {
            block()
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (t: Throwable) {
            if (t !is java.io.IOException) throw t
            delay(400L)
            block()
        }
    }

    private suspend fun getJson(url: String): JsonObject = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "Tsumugi/1.0 (Android)")
            .build()
        http.newCall(req).await().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code}")
            val body = res.body.string()
            json.parseToJsonElement(body).jsonObject
        }
    }

    private suspend fun getText(url: String): String = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36")
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .build()
        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code}")
            res.body.string()
        }
    }

    // -------------------------------------------------------------------------
    // 1. CINEMETA (IMDb) — Movies & Series with sort, genre, and skip pagination
    // -------------------------------------------------------------------------
    suspend fun fetchCinemetaCatalog(
        kind: String,
        search: String? = null,
        catalogId: String = "top",
        genre: String? = null,
        skip: Int = 0,
        limit: Int = 18
    ): List<CatalogItem> = withTransientRetry {
        val isSearch = !search.isNullOrBlank()
        val url = when {
            isSearch -> {
                val enc = URLEncoder.encode(search!!.trim(), "UTF-8").replace("+", "%20")
                "https://v3-cinemeta.strem.io/catalog/$kind/top/search=$enc.json"
            }
            else -> {
                val extras = buildList {
                    if (!genre.isNullOrBlank()) {
                        val encGenre = URLEncoder.encode(genre.trim(), "UTF-8").replace("+", "%20")
                        add("genre=$encGenre")
                    }
                    if (skip > 0) add("skip=$skip")
                }
                if (extras.isEmpty()) {
                    "https://v3-cinemeta.strem.io/catalog/$kind/$catalogId.json"
                } else {
                    "https://v3-cinemeta.strem.io/catalog/$kind/$catalogId/${extras.joinToString("&")}.json"
                }
            }
        }

        val root = getJson(url)
        val metas = root["metas"] as? JsonArray ?: return@withTransientRetry emptyList()
        val minScore = when {
            isSearch -> 0.0
            catalogId == "year" -> 5.8
            catalogId == "imdbRating" -> 7.4
            !genre.isNullOrBlank() -> 6.5
            else -> 6.8
        }

        val rawItems = metas.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val poster = obj["poster"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val bg = obj["background"]?.jsonPrimitive?.contentOrNull ?: poster
            val desc = obj["description"]?.jsonPrimitive?.contentOrNull
            val year = obj["releaseInfo"]?.jsonPrimitive?.contentOrNull?.take(4)
            val rating = obj["imdbRating"]?.jsonPrimitive?.contentOrNull
            val genres = (obj["genres"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                .orEmpty()

            if (!isSearch) {
                val score = rating?.toDoubleOrNull()
                if (catalogId != "year" && (score == null || score < minScore)) return@mapNotNull null
                if (catalogId == "year" && score != null && score < minScore) return@mapNotNull null
                if (genres.any { it in EXCLUDED_CINEMETA_GENRES }) return@mapNotNull null
                if (kind == "series" && genre != "Animation" && genres.contains("Animation")) return@mapNotNull null
            }

            CatalogItem(
                id = id,
                type = MediaType.VIDEO,
                subtype = if (kind == "series") VideoSubtype.SERIES else VideoSubtype.MOVIE,
                source = "stremio",
                title = name,
                subtitle = listOfNotNull(year, genres.firstOrNull()).joinToString(" · "),
                description = desc,
                coverUrl = poster,
                backdropUrl = bg,
                year = year,
                rating = rating,
                genres = genres,
                imdbId = id,
                tmdbId = obj["moviedb_id"]?.jsonPrimitive?.contentOrNull,
                language = obj["language"]?.jsonPrimitive?.contentOrNull,
                credits = (obj["director"] as? JsonArray).orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull }
            )
        }

        val items = when {
            isSearch -> rawItems.take(limit)
            catalogId == "imdbRating" -> rawItems
                .sortedByDescending { it.rating?.toDoubleOrNull() ?: 0.0 }
                .take(limit)
            else -> rawItems.take(limit)
        }

        remember(items)
        items
    }

    internal suspend fun resolveAnimeId(
        names: com.tsumugi.app.data.extensions.AnimeNames,
        preferredKind: String? = null,
        year: String? = null
    ): Pair<String, String>? {
        val kinds = when (preferredKind) {
            "movie" -> listOf("movie")
            "series" -> listOf("series")
            else -> if (names.isMovie) listOf("movie", "series") else listOf("series", "movie")
        }
        val deadlineMs = System.currentTimeMillis() + 6_000L
        var bestScore = -1
        var bestMatch: Pair<String, String>? = null
        for (kind in kinds) {
            val candIsMovie = kind == "movie"
            for (name in names.queries) {
                if (bestMatch != null && System.currentTimeMillis() >= deadlineMs) return bestMatch
                val enc = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
                val root = try {
                    getJson("https://v3-cinemeta.strem.io/catalog/$kind/top/search=$enc.json")
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                  catch (_: Exception) { continue }
                val results = root["metas"] as? JsonArray ?: continue
                for (entry in results) {
                    val obj = entry as? JsonObject ?: continue
                    val candName = obj["name"]?.jsonPrimitive?.contentOrNull ?: continue
                    val candId = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
                    val releaseInfo = obj["releaseInfo"]?.jsonPrimitive?.contentOrNull
                    val score = names.scoreCinemetaMatch(candName, releaseInfo, year, candIsMovie)
                    if (score > bestScore) {
                        bestScore = score
                        bestMatch = candId to kind
                        if (score >= 130) return bestMatch
                    }
                }
            }
            if (bestMatch != null && preferredKind != null) return bestMatch
        }
        return bestMatch
    }

    suspend fun resolveImdbIdByTitle(title: String, kind: String): String? {
        val clean = title.trim()
        if (clean.isBlank() || clean.equals("Sem título", ignoreCase = true)) return null
        return runCatching {
            val enc = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
            val root = getJson("https://v3-cinemeta.strem.io/catalog/$kind/top/search=$enc.json")
            val metas = root["metas"] as? JsonArray ?: return null
            metas.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
        }.getOrNull()
    }

    suspend fun fetchCinemetaMeta(kind: String, id: String): VideoMetaDetail? {
        return runCatching {
            val enc = URLEncoder.encode(id, "UTF-8")
            val root = getJson("https://v3-cinemeta.strem.io/meta/$kind/$enc.json")
            val meta = root["meta"]?.jsonObject ?: return null
            val name = meta["name"]?.jsonPrimitive?.contentOrNull ?: return null
            val tmdbId = meta["moviedb_id"]?.jsonPrimitive?.contentOrNull
            val genres = (meta["genres"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                .orEmpty()
            val videos = (meta["videos"] as? JsonArray).orEmpty().mapNotNull { vEl ->
                val v = vEl.jsonObject
                val vId = v["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val season = v["season"]?.jsonPrimitive?.intOrNull ?: 1
                val epNum = v["episode"]?.jsonPrimitive?.intOrNull
                    ?: v["number"]?.jsonPrimitive?.intOrNull ?: 1
                val epTitle = v["title"]?.jsonPrimitive?.contentOrNull
                    ?: v["name"]?.jsonPrimitive?.contentOrNull
                    ?: "Episódio $epNum"
                EpisodeItem(
                    id = vId,
                    title = epTitle,
                    season = season,
                    episode = epNum,
                    thumbnail = v["thumbnail"]?.jsonPrimitive?.contentOrNull,
                    overview = v["overview"]?.jsonPrimitive?.contentOrNull,
                    released = v["released"]?.jsonPrimitive?.contentOrNull
                )
            }

            VideoMetaDetail(
                id = id,
                tmdbId = tmdbId,
                title = name,
                description = meta["description"]?.jsonPrimitive?.contentOrNull,
                coverUrl = meta["poster"]?.jsonPrimitive?.contentOrNull,
                backdropUrl = meta["background"]?.jsonPrimitive?.contentOrNull,
                year = meta["releaseInfo"]?.jsonPrimitive?.contentOrNull?.take(4),
                rating = meta["imdbRating"]?.jsonPrimitive?.contentOrNull,
                runtime = meta["runtime"]?.jsonPrimitive?.contentOrNull,
                genres = genres,
                episodes = videos,
                mediaKind = meta["type"]?.jsonPrimitive?.contentOrNull ?: kind
            )
        }.getOrNull()
    }

    // -------------------------------------------------------------------------
    // 2. ANILIST GRAPHQL — Aliased Batch (1 HTTP call!) + Paginated Feed + Recs
    // -------------------------------------------------------------------------
    private fun parseAniListMediaObject(m: JsonObject, mediaKind: String): CatalogItem? {
        val isManga = mediaKind == "MANGA"
        val alId = m["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val titleObj = m["title"]?.jsonObject
        val title = titleObj?.get("english")?.jsonPrimitive?.contentOrNull
            ?: titleObj?.get("romaji")?.jsonPrimitive?.contentOrNull
            ?: return null
        val coverObj = m["coverImage"]?.jsonObject
        val cover = coverObj?.get("extraLarge")?.jsonPrimitive?.contentOrNull
            ?: coverObj?.get("large")?.jsonPrimitive?.contentOrNull
        val banner = m["bannerImage"]?.jsonPrimitive?.contentOrNull ?: cover
        val year = m["seasonYear"]?.jsonPrimitive?.contentOrNull
            ?: m["startDate"]?.jsonObject?.get("year")?.jsonPrimitive?.contentOrNull
        val scoreInt = m["averageScore"]?.jsonPrimitive?.intOrNull
        val rating = scoreInt?.let { String.format(Locale.US, "%.1f", it / 10.0) }
        val rawDesc = m["description"]?.jsonPrimitive?.contentOrNull
            ?.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            ?.replace(Regex("<[^>]+>"), "")
            ?.trim()
        val genres = (m["genres"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            .orEmpty()
        val formatStr = m["format"]?.jsonPrimitive?.contentOrNull
        val countryStr = m["countryOfOrigin"]?.jsonPrimitive?.contentOrNull
        val readingSub = if (isManga) {
            ReadingSubtype.fromCountryOrFormat(
                country = countryStr,
                format = formatStr,
                genres = genres,
                title = title
            )
        } else null
        val webtoon = isManga && ReadingSubtype.isWebtoonLike(readingSub, genres, formatStr)

        return CatalogItem(
            id = "al-${mediaKind.lowercase(Locale.ROOT)}-$alId",
            type = if (isManga) MediaType.MANGA else MediaType.VIDEO,
            subtype = if (isManga) null else VideoSubtype.ANIME,
            source = "anilist",
            alternateTitles = listOfNotNull(titleObj?.get("romaji")?.jsonPrimitive?.contentOrNull, titleObj?.get("native")?.jsonPrimitive?.contentOrNull),
            malId = m["idMal"]?.jsonPrimitive?.contentOrNull,
            format = formatStr,
            publication = m["status"]?.jsonPrimitive?.contentOrNull,
            popularity = m["popularity"]?.jsonPrimitive?.intOrNull,
            title = title,
            subtitle = listOfNotNull(year, genres.firstOrNull()).joinToString(" · "),
            description = rawDesc,
            coverUrl = cover,
            backdropUrl = banner,
            year = year,
            rating = rating,
            genres = genres,
            countryOfOrigin = countryStr,
            readingSubtype = readingSub,
            isWebtoon = webtoon
        )
    }

    private val parenthesesPattern = Regex("\\([^)]*\\)")
    private val seasonSuffixPattern = Regex("season\\s*\\d+.*")
    private val partSuffixPattern = Regex("part\\s*\\d+.*")
    private val finalSuffixPattern = Regex("the final.*")
    private val ordinalSeasonPattern = Regex("\\d+(st|nd|rd|th)\\s+season.*")
    private val separatorsPattern = Regex("[^\\p{L}\\p{N}]+")

    private fun normalizeFranchiseKey(title: String): String {
        val base = title
            .lowercase(Locale.ROOT)
            .substringBefore(":")
            .replace(parenthesesPattern, " ")
            .replace(seasonSuffixPattern, "")
            .replace(partSuffixPattern, "")
            .replace(finalSuffixPattern, "")
            .replace(ordinalSeasonPattern, "")
            .replace(separatorsPattern, " ")
            .trim()
        return base.ifBlank { title.lowercase(Locale.ROOT).trim() }
    }

    private fun dedupeFranchises(items: List<CatalogItem>): List<CatalogItem> {
        val seenRoots = mutableSetOf<String>()
        return items.filter { item ->
            seenRoots.add(normalizeFranchiseKey(item.title))
        }
    }

    /**
     * Global cross-shelf deduplicator for a discovery tab:
     * 1. Removes items already shown in an earlier shelf (matching by id, imdbId, OR normalized franchise title
     *    so AniList + MAL + overlapping genre shelves never repeat Berserk/JoJo/Vagabond).
     * 2. Deprioritizes titles already saved in the user's Archive (pushes them to the tail of each shelf)
     *    so discovery always surfaces fresh titles first.
     */
    private fun deduplicateAcrossShelves(
        shelves: List<CatalogShelf>,
        library: List<LibraryEntity>,
        roots: MutableMap<String, String>,
        maxPerShelf: Int = 16
    ): List<CatalogShelf> {
        fun rootFor(title: String) = roots.getOrPut(title) { normalizeFranchiseKey(title) }
        val seenIds = HashSet<String>()
        val seenImdb = HashSet<String>()
        val seenRoots = HashSet<String>()

        val ownedIds = library.map { it.id }.toHashSet()
        val ownedRoots = library.map { rootFor(it.title) }.toHashSet()

        return shelves.mapNotNull { shelf ->
            val uniqueForShelf = ArrayList<CatalogItem>(shelf.items.size)
            val localRoots = HashSet<String>()
            for (item in shelf.items) {
                val root = rootFor(item.title)
                val imdb = item.imdbId?.takeIf { it.isNotBlank() }
                if (item.id in seenIds) continue
                if (imdb != null && imdb in seenImdb) continue
                if (root in seenRoots || root in localRoots) continue
                localRoots.add(root)
                uniqueForShelf.add(item)
            }
            if (uniqueForShelf.size < 3 && shelf.id != "personalized-${shelf.categoryKey}") {
                return@mapNotNull null
            }

            // Push already-saved library titles to the end of discovery shelves
            val (fresh, saved) = uniqueForShelf.partition { item ->
                item.id !in ownedIds && rootFor(item.title) !in ownedRoots
            }
            val ordered = (fresh + saved).take(maxPerShelf)
            if (ordered.isEmpty()) return@mapNotNull null

            // Mark only the actually displayed items as globally seen
            ordered.forEach { item ->
                seenIds.add(item.id)
                item.imdbId?.takeIf { it.isNotBlank() }?.let { seenImdb.add(it) }
                seenRoots.add(rootFor(item.title))
            }

            shelf.copy(items = ordered)
        }
    }

    /**
     * Hydrates a single AniList catalog item by its local mediaId (`al-anime-<id>`, `al-manga-<id>`,
     * `mal-anime-<id>`, or `mal-manga-<id>`) so opening saved Library/History entries always recovers
     * exact format (TV vs MOVIE), alternate titles, year, genres, description, and banner image.
     */
    suspend fun fetchAniListById(mediaId: String): CatalogItem? {
        getCachedItem(mediaId)?.let { return it }
        val (mediaKind, idField, rawId) = when {
            mediaId.startsWith("al-anime-") -> Triple("ANIME", "id", mediaId.removePrefix("al-anime-"))
            mediaId.startsWith("al-manga-") -> Triple("MANGA", "id", mediaId.removePrefix("al-manga-"))
            mediaId.startsWith("mal-anime-") -> Triple("ANIME", "idMal", mediaId.removePrefix("mal-anime-"))
            mediaId.startsWith("mal-manga-") -> Triple("MANGA", "idMal", mediaId.removePrefix("mal-manga-"))
            else -> return null
        }
        val numericId = rawId.toIntOrNull() ?: return null
        val query = """
            query (${'$'}id: Int, ${'$'}type: MediaType) {
              Media($idField: ${'$'}id, type: ${'$'}type) {
                $ANILIST_MEDIA_FIELDS
              }
            }
        """.trimIndent()
        return runCatching {
            val root = executeAniListQuery(query, """{"id":$numericId,"type":"$mediaKind"}""")
            val mediaObj = (root["data"] as? JsonObject)?.get("Media") as? JsonObject ?: return null
            parseAniListMediaObject(mediaObj, mediaKind)
                ?.copy(id = mediaId)
                ?.also { rememberItem(it) }
        }.getOrNull()
    }

    private suspend fun executeAniListQuery(query: String, variablesJson: String = "{}"): JsonObject =
        withContext(Dispatchers.IO) {
            withTransientRetry {
                if (System.currentTimeMillis() < aniListRetryAfter) error("AniList HTTP 429")
                val payload = """{"query":${JsonPrimitive(query)},"variables":$variablesJson}"""
                val req = Request.Builder()
                    .url("https://graphql.anilist.co")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .header("Accept", "application/json")
                    .header("User-Agent", "Tsumugi/1.0 (Android)")
                    .build()
                http.newCall(req).apply { timeout().timeout(8, java.util.concurrent.TimeUnit.SECONDS) }.await().use { res ->
                    if (res.code == 429) {
                        val seconds = res.header("Retry-After")?.toLongOrNull() ?: 25L
                        aniListRetryAfter = System.currentTimeMillis() + seconds.coerceIn(5, 35) * 1000L
                    }
                    if (!res.isSuccessful) error("AniList HTTP ${res.code}")
                    json.parseToJsonElement(res.body.string()).jsonObject
                }
            }
        }

    /**
     * Fetches multiple AniList shelves in ONE single GraphQL HTTP call using aliases,
     * completely eliminating burst rate limits (HTTP 429) and cutting load time to ~350ms.
     */
    private suspend fun fetchAniListBatchShelves(specs: List<AniListBatchSpec>): List<CatalogShelf> {
        if (specs.isEmpty()) return emptyList()
        val body = specs.joinToString("\n") { s ->
            """
                ${s.alias}: Page(page: 1, perPage: ${s.perPage}) {
                  media(${s.filterArgs}) {
                    $ANILIST_MEDIA_FIELDS
                  }
                }
            """.trimIndent()
        }
        val query = "query {\n$body\n}"
        val root = executeAniListQuery(query)
        val data = root["data"] as? JsonObject ?: return emptyList()

        return withContext(Dispatchers.Default) { specs.mapNotNull { spec ->
            val mediaArr = (data[spec.alias] as? JsonObject)?.get("media") as? JsonArray ?: return@mapNotNull null
            val parsed = mediaArr.mapNotNull { el ->
                (el as? JsonObject)?.let { runCatching { parseAniListMediaObject(it, spec.mediaKind) }.getOrNull() }
            }
            val deduped = dedupeFranchises(parsed).take(36)
            if (deduped.isEmpty()) return@mapNotNull null
            rememberShelf(
                CatalogShelf(
                    id = spec.shelfId,
                    title = spec.title,
                    categoryKey = spec.categoryKey,
                    items = deduped,
                    subtitle = spec.subtitle,
                    sourceBadge = "AniList",
                    browseKey = spec.browseKey
                )
            )
        } }
    }

    suspend fun fetchAniListCatalog(mediaKind: String, search: String? = null): List<CatalogItem> {
        if (!search.isNullOrBlank()) {
            return fetchAniListFeed(
                mediaKind = mediaKind,
                mode = "search",
                search = search,
                page = 1,
                perPage = 18,
                dedupe = false
            ).items
        }
        return fetchAniListFeed(
            mediaKind = mediaKind,
            mode = "top",
            page = 1,
            perPage = 24,
            dedupe = true
        ).items.take(16)
    }

    suspend fun fetchAniListFeed(
        mediaKind: String,
        mode: String,
        genre: String? = null,
        sortOverride: String = "default",
        search: String? = null,
        page: Int = 1,
        perPage: Int = 24,
        dedupe: Boolean = true
    ): BrowsePageResult = withContext(Dispatchers.IO) {
        val isManga = mediaKind == "MANGA"
        val curSeason = currentAnimeSeason()
        val nxtSeason = nextAnimeSeason()

        val sortClause = when (sortOverride) {
            "score" -> "[SCORE_DESC, POPULARITY_DESC]"
            "popular" -> "[POPULARITY_DESC]"
            "recent" -> "[START_DATE_DESC, POPULARITY_DESC]"
            else -> when (mode) {
                "search" -> "[SEARCH_MATCH, POPULARITY_DESC]"
                "season" -> "[POPULARITY_DESC, SCORE_DESC]"
                "upcoming" -> "[POPULARITY_DESC]"
                "trending" -> "[TRENDING_DESC, POPULARITY_DESC]"
                "top", "movie", "completed" -> "[SCORE_DESC, POPULARITY_DESC]"
                else -> "[SCORE_DESC, POPULARITY_DESC]"
            }
        }

        val filters = buildList {
            add("type: \$type")
            add("sort: $sortClause")
            add("isAdult: false")
            if (mode != "search") {
                add("""genre_not_in: ["Ecchi", "Hentai"]""")
            }
            if (!search.isNullOrBlank()) add("search: \$search")
            if (!genre.isNullOrBlank()) add("genre: \$genre")
            when (mode) {
                "season" -> {
                    add("season: ${curSeason.apiSeason}")
                    add("seasonYear: ${curSeason.year}")
                    add("format: TV")
                }
                "season_fallback" -> {
                    add("status: RELEASING")
                    add("format: TV")
                    add("popularity_greater: 10000")
                }
                "upcoming" -> {
                    add("season: ${nxtSeason.apiSeason}")
                    add("seasonYear: ${nxtSeason.year}")
                    add("format: TV")
                }
                "upcoming_fallback" -> {
                    add("status: NOT_YET_RELEASED")
                    add("format: TV")
                }
                "trending" -> {
                    if (isManga) {
                        add("countryOfOrigin: JP")
                        add("status: RELEASING")
                        add("format: MANGA")
                        add("popularity_greater: 12000")
                        add("averageScore_greater: 72")
                    } else {
                        add("popularity_greater: 20000")
                    }
                }
                "newgen" -> {
                    add("countryOfOrigin: JP")
                    add("status: RELEASING")
                    add("format: MANGA")
                    add("startDate_greater: 20210000")
                    add("popularity_greater: 6000")
                    add("averageScore_greater: 73")
                }
                "manhwa" -> {
                    add("countryOfOrigin: KR")
                    add("format_not_in: [NOVEL, ONE_SHOT]")
                    add("popularity_greater: 15000")
                    add("averageScore_greater: 74")
                }
                "manhwa_trending" -> {
                    add("countryOfOrigin: KR")
                    add("format_not_in: [NOVEL, ONE_SHOT]")
                    add("status: RELEASING")
                    add("popularity_greater: 8000")
                    add("averageScore_greater: 70")
                }
                "manhwa_completed" -> {
                    add("countryOfOrigin: KR")
                    add("format_not_in: [NOVEL, ONE_SHOT]")
                    add("status: FINISHED")
                    add("popularity_greater: 10000")
                    add("averageScore_greater: 72")
                }
                "manhua" -> {
                    add("countryOfOrigin: CN")
                    add("format_not_in: [NOVEL, ONE_SHOT]")
                    add("popularity_greater: 6000")
                    add("averageScore_greater: 70")
                }
                "movie" -> {
                    add("format: MOVIE")
                    add("popularity_greater: 35000")
                    add("averageScore_greater: 74")
                }
                "completed" -> {
                    add("status: FINISHED")
                    if (isManga) {
                        add("countryOfOrigin: JP")
                        add("format: MANGA")
                        add("popularity_greater: 25000")
                        add("averageScore_greater: 76")
                    } else {
                        add("format: TV")
                        add("popularity_greater: 60000")
                        add("averageScore_greater: 78")
                    }
                }
                "top" -> {
                    if (isManga) {
                        add("countryOfOrigin: JP")
                        add("format: MANGA")
                        add("popularity_greater: 30000")
                        add("averageScore_greater: 78")
                    } else {
                        add("format: TV")
                        add("popularity_greater: 80000")
                        add("averageScore_greater: 78")
                    }
                }
                "gems" -> {
                    if (isManga) {
                        add("countryOfOrigin: JP")
                        add("format: MANGA")
                        add("popularity_greater: 4500")
                        add("popularity_lesser: 35000")
                        add("averageScore_greater: 78")
                    } else {
                        add("format: TV")
                        add("popularity_greater: 10000")
                        add("popularity_lesser: 65000")
                        add("averageScore_greater: 77")
                    }
                }
                "genre" -> {
                    if (isManga) {
                        add("countryOfOrigin: JP")
                        add("format: MANGA")
                        add("popularity_greater: 15000")
                        if (sortOverride != "recent") add("averageScore_greater: 73")
                    } else {
                        add("format: TV")
                        add("popularity_greater: 40000")
                        if (sortOverride != "recent") add("averageScore_greater: 74")
                    }
                }
            }
        }

        val varDecl = buildList {
            add("\$type: MediaType")
            add("\$page: Int")
            add("\$perPage: Int")
            if (!search.isNullOrBlank()) add("\$search: String")
            if (!genre.isNullOrBlank()) add("\$genre: String")
        }.joinToString(", ")

        val query = """
            query ($varDecl) {
              Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                pageInfo { hasNextPage }
                media(${filters.joinToString(", ")}) {
                  $ANILIST_MEDIA_FIELDS
                }
              }
            }
        """.trimIndent()

        val varsMap = buildMap<String, JsonPrimitive> {
            put("type", JsonPrimitive(mediaKind))
            put("page", JsonPrimitive(page))
            put("perPage", JsonPrimitive(perPage))
            if (!search.isNullOrBlank()) put("search", JsonPrimitive(search.trim()))
            if (!genre.isNullOrBlank()) put("genre", JsonPrimitive(genre.trim()))
        }
        val varsJson = JsonObject(varsMap).toString()

        val root = executeAniListQuery(query, varsJson)
        val pageObj = root["data"]?.jsonObject?.get("Page")?.jsonObject
        val hasNext = pageObj?.get("pageInfo")?.jsonObject?.get("hasNextPage")?.jsonPrimitive?.contentOrNull == "true"
        val mediaArr = pageObj?.get("media")?.jsonArray ?: return@withContext BrowsePageResult(emptyList(), false)

        val parsed = mediaArr.mapNotNull { el -> parseAniListMediaObject(el.jsonObject, mediaKind) }
        val finalItems = if (dedupe) dedupeFranchises(parsed) else parsed

        if (page == 1 && finalItems.size < 6 && mode == "season") {
            return@withContext fetchAniListFeed(mediaKind, "season_fallback", genre, sortOverride, search, page, perPage, dedupe)
        }
        if (page == 1 && finalItems.size < 6 && mode == "upcoming") {
            return@withContext fetchAniListFeed(mediaKind, "upcoming_fallback", genre, sortOverride, search, page, perPage, dedupe)
        }

        remember(finalItems)
        BrowsePageResult(
            items = finalItems,
            hasMore = hasNext,
            availableGenres = if (isManga) MANGA_GENRES else ANIME_GENRES
        )
    }

    private suspend fun fetchAniListRecommendationsForSeed(
        mediaKind: String,
        aniListId: Int?,
        titleSearch: String?,
        malId: Int? = null
    ): List<CatalogItem> = withContext(Dispatchers.IO) {
        val lookupClause = when {
            malId != null -> "idMal: $malId, type: $mediaKind"
            aniListId != null -> "id: $aniListId, type: $mediaKind"
            !titleSearch.isNullOrBlank() -> "search: \$search, type: $mediaKind"
            else -> return@withContext emptyList()
        }
        val varHeader = if (aniListId == null && malId == null) "(\$search: String)" else ""
        val query = """
            query $varHeader {
              Media($lookupClause) {
                recommendations(sort: [RATING_DESC], perPage: 10) {
                  nodes {
                    mediaRecommendation {
                      id
                      type
                      isAdult
                      $ANILIST_MEDIA_FIELDS
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val vars = if (aniListId == null && malId == null) {
            JsonObject(mapOf("search" to JsonPrimitive(titleSearch!!.trim()))).toString()
        } else {
            "{}"
        }

        val root = executeAniListQuery(query, vars)
        val nodes = root["data"]?.jsonObject
            ?.get("Media")?.jsonObject
            ?.get("recommendations")?.jsonObject
            ?.get("nodes")?.jsonArray ?: return@withContext emptyList()

        val items = nodes.mapNotNull { el ->
            val rec = el.jsonObject["mediaRecommendation"] as? JsonObject ?: return@mapNotNull null
            if (rec["isAdult"]?.jsonPrimitive?.contentOrNull == "true") return@mapNotNull null
            val recType = rec["type"]?.jsonPrimitive?.contentOrNull ?: mediaKind
            val parsed = parseAniListMediaObject(rec, recType) ?: return@mapNotNull null
            if (parsed.genres.any { it.equals("Ecchi", true) || it.equals("Hentai", true) }) return@mapNotNull null
            parsed
        }
        remember(items)
        items
    }

    private suspend fun malSuggestions(kind: String, mediaId: String, title: String, knownId: String?): List<CatalogItem> {
        val manga = kind == "manga"
        val id = knownId?.toIntOrNull()?.takeIf { it > 0 }
            ?: mediaId.removePrefix("mal-$kind-").toIntOrNull()?.takeIf { mediaId.startsWith("mal-$kind-") }
            ?: searchMal(title, manga).firstOrNull { candidate ->
                (candidate.alternateTitles + candidate.title).any { it.equals(title.trim(), true) }
            }?.malId?.toIntOrNull() ?: return emptyList()
        val rows = getJikanJson("https://api.jikan.moe/v4/$kind/$id/recommendations")["data"] as? JsonArray
        return rows.orEmpty().mapNotNull { row ->
            val entry = row.jsonObject["entry"] as? JsonObject ?: return@mapNotNull null
            parseJikanMedia(entry, manga)
        }
    }

    suspend fun fetchRelatedTitles(
        type: MediaType,
        subtype: VideoSubtype?,
        mediaId: String,
        title: String,
        genres: List<String> = emptyList(),
        provider: String,
        knownMalId: String?
    ): List<CatalogItem> = withContext(Dispatchers.IO) {
        if (title.isBlank() || title == "Sem título") return@withContext emptyList()
        val selfRoot = normalizeFranchiseKey(title)
        val raw = run {
            when {
                provider == "MyAnimeList" -> malSuggestions(
                    if (type == MediaType.MANGA) "manga" else "anime", mediaId, title, knownMalId
                )
                provider == "Kitsu" -> fetchKitsuFeed(
                    if (type == MediaType.MANGA) "manga" else "anime", mode = "popular",
                    category = kitsuCategory(genres)
                ).items
                type == MediaType.MANGA || subtype == VideoSubtype.ANIME -> {
                    val kind = if (type == MediaType.MANGA) "MANGA" else "ANIME"
                    val alId = Regex("^al-(?:anime|manga)-(\\d+)$")
                        .find(mediaId)?.groupValues?.get(1)?.toIntOrNull()
                    val malId = mediaId.takeIf { it.startsWith("mal-") }?.substringAfterLast('-')?.toIntOrNull()
                    fetchAniListRecommendationsForSeed(kind, alId, if (alId == null) title else null, malId)
                }
                else -> {
                    val kind = if (subtype == VideoSubtype.SERIES) "series" else "movie"
                    val validGenres = if (kind == "series") SERIES_GENRES else MOVIE_GENRES
                    val pickGenre = genres.firstOrNull { it in validGenres } ?: return@run emptyList<CatalogItem>()
                    fetchCinemetaCatalog(kind = kind, catalogId = "top", genre = pickGenre, limit = 24)
                }
            }
        }

        val filtered = dedupeFranchises(raw).filter { item ->
            item.id != mediaId && normalizeFranchiseKey(item.title) != selfRoot &&
                (knownMalId == null || knownMalId != item.malId) && allowed(item)
        }.take(12)
        remember(filtered)
        filtered
    }

    // -------------------------------------------------------------------------
    // 3. MYANIMELIST (via Jikan v4 public API — strictly bounded timeout!)
    // -------------------------------------------------------------------------
    private fun parseJikanMedia(obj: JsonObject, isManga: Boolean): CatalogItem? {
        val malId = obj["mal_id"]?.jsonPrimitive?.contentOrNull ?: return null
        val title = obj["title_english"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: obj["title"]?.jsonPrimitive?.contentOrNull
            ?: return null
        val images = obj["images"]?.jsonObject
        val jpg = images?.get("jpg")?.jsonObject
        val webp = images?.get("webp")?.jsonObject
        val cover = jpg?.get("large_image_url")?.jsonPrimitive?.contentOrNull
            ?: webp?.get("large_image_url")?.jsonPrimitive?.contentOrNull
            ?: jpg?.get("image_url")?.jsonPrimitive?.contentOrNull
            ?: return null
        val year = obj["year"]?.jsonPrimitive?.contentOrNull
            ?: obj["aired"]?.jsonObject?.get("prop")?.jsonObject?.get("from")?.jsonObject?.get("year")?.jsonPrimitive?.contentOrNull
            ?: obj["published"]?.jsonObject?.get("prop")?.jsonObject?.get("from")?.jsonObject?.get("year")?.jsonPrimitive?.contentOrNull
        val scoreDouble = obj["score"]?.jsonPrimitive?.doubleOrNull
        val rating = scoreDouble?.let { String.format(Locale.US, "%.1f", it) }
        val synopsis = obj["synopsis"]?.jsonPrimitive?.contentOrNull?.trim()
        val genres = (obj["genres"] as? JsonArray)
            ?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull }
            .orEmpty()

        if (genres.any { it.equals("Hentai", true) || it.equals("Ecchi", true) }) return null
        val formatStr = obj["type"]?.jsonPrimitive?.contentOrNull
        val readingSub = if (isManga) {
            ReadingSubtype.fromCountryOrFormat(format = formatStr, genres = genres, title = title)
        } else null
        val webtoon = isManga && ReadingSubtype.isWebtoonLike(readingSub, genres, formatStr)

        return CatalogItem(
            id = "mal-${if (isManga) "manga" else "anime"}-$malId",
            type = if (isManga) MediaType.MANGA else MediaType.VIDEO,
            subtype = if (isManga) null else VideoSubtype.ANIME,
            source = "myanimelist",
            malId = malId.toString(),
            format = formatStr,
            publication = obj["status"]?.jsonPrimitive?.contentOrNull,
            popularity = obj["members"]?.jsonPrimitive?.intOrNull,
            alternateTitles = listOfNotNull(obj["title"]?.jsonPrimitive?.contentOrNull),
            title = title,
            subtitle = listOfNotNull(year, genres.firstOrNull()).joinToString(" · ").ifBlank { "MyAnimeList" },
            description = synopsis,
            coverUrl = cover,
            backdropUrl = cover,
            year = year,
            rating = rating,
            genres = genres,
            readingSubtype = readingSub,
            isWebtoon = webtoon
        )
    }

    private suspend fun getJikanJson(url: String): JsonObject {
        jikanMutex.withLock {
            val now = System.currentTimeMillis()
            val waitMs = jikanNextAt - now
            if (waitMs > 0) delay(waitMs)
            jikanNextAt = System.currentTimeMillis() + 420L
        }
        return getJson(url)
    }

    suspend fun fetchMalFeed(
        mediaKind: String,
        mode: String,
        page: Int = 1,
        limit: Int = 20
    ): BrowsePageResult = withContext(Dispatchers.IO) {
        val isManga = mediaKind == "manga"
        if (mode == "recs") {
            val endpoint = "https://api.jikan.moe/v4/recommendations/${if (isManga) "manga" else "anime"}?page=$page"
            val root = getJikanJson(endpoint)
            val data = root["data"] as? JsonArray ?: return@withContext BrowsePageResult(emptyList(), false)
            val hasNext = root["pagination"]?.jsonObject?.get("has_next_page")?.jsonPrimitive?.contentOrNull == "true"
            val seen = mutableSetOf<String>()
            val items = mutableListOf<CatalogItem>()
            for (el in data) {
                val entries = (el as? JsonObject)?.get("entry") as? JsonArray ?: continue
                for (entryEl in entries) {
                    val entry = entryEl as? JsonObject ?: continue
                    val malId = entry["mal_id"]?.jsonPrimitive?.contentOrNull ?: continue
                    val id = "mal-${if (isManga) "manga" else "anime"}-$malId"
                    if (!seen.add(id)) continue
                    val title = entry["title"]?.jsonPrimitive?.contentOrNull ?: continue
                    val jpg = entry["images"]?.jsonObject?.get("jpg")?.jsonObject
                    val cover = jpg?.get("large_image_url")?.jsonPrimitive?.contentOrNull
                        ?: jpg?.get("image_url")?.jsonPrimitive?.contentOrNull
                        ?: continue
                    items.add(
                        CatalogItem(
                            id = id,
                            type = if (isManga) MediaType.MANGA else MediaType.VIDEO,
                            subtype = if (isManga) null else VideoSubtype.ANIME,
                            source = "myanimelist",
                            title = title,
                            subtitle = "Recomendado no MAL",
                            coverUrl = cover,
                            backdropUrl = cover
                        )
                    )
                    if (items.size >= limit) break
                }
                if (items.size >= limit) break
            }
            remember(items)
            return@withContext BrowsePageResult(items, hasNext)
        }

        val url = when {
            !isManga && mode == "season" -> "https://api.jikan.moe/v4/seasons/now?page=$page&limit=$limit&sfw=true"
            !isManga && mode == "popular" -> "https://api.jikan.moe/v4/top/anime?filter=bypopularity&page=$page&limit=$limit&sfw=true"
            !isManga -> "https://api.jikan.moe/v4/top/anime?page=$page&limit=$limit&sfw=true"
            mode == "publishing" -> "https://api.jikan.moe/v4/top/manga?type=manga&filter=publishing&page=$page&limit=$limit&sfw=true"
            mode == "popular" -> "https://api.jikan.moe/v4/top/manga?type=manga&filter=bypopularity&page=$page&limit=$limit&sfw=true"
            mode == "manhwa" -> "https://api.jikan.moe/v4/top/manga?type=manhwa&page=$page&limit=$limit&sfw=true"
            mode == "manhua" -> "https://api.jikan.moe/v4/top/manga?type=manhua&page=$page&limit=$limit&sfw=true"
            else -> "https://api.jikan.moe/v4/top/manga?type=manga&page=$page&limit=$limit&sfw=true"
        }

        val root = getJikanJson(url)
        val data = root["data"] as? JsonArray ?: return@withContext BrowsePageResult(emptyList(), false)
        val hasNext = root["pagination"]?.jsonObject?.get("has_next_page")?.jsonPrimitive?.contentOrNull == "true"
        val items = data.mapNotNull { el ->
            (el as? JsonObject)?.let { parseJikanMedia(it, isManga) }
        }
        remember(items)
        BrowsePageResult(items, hasNext)
    }

    // -------------------------------------------------------------------------
    // 3B. KITSU PUBLIC API (Anime & Manga — zero-key reference catalog)
    // -------------------------------------------------------------------------
    suspend fun fetchKitsuFeed(
        mediaKind: String,
        mode: String = "trending",
        page: Int = 1,
        limit: Int = 20,
        subtypeFilter: String? = null,
        category: String? = null
    ): BrowsePageResult = withContext(Dispatchers.IO) {
        val isManga = mediaKind.equals("manga", ignoreCase = true)
        val kind = if (isManga) "manga" else "anime"
        val safeLimit = limit.coerceIn(5, 20)
        val offset = ((page - 1) * safeLimit).coerceAtLeast(0)
        val filterParam = subtypeFilter?.takeIf { it.isNotBlank() }?.let { "filter[subtype]=$it&" }.orEmpty() +
            category?.let { "filter[categories]=$it&" }.orEmpty()
        val url = when {
            filterParam.isEmpty() && mode == "trending" && page == 1 -> "https://kitsu.io/api/edge/trending/$kind?limit=$safeLimit"
            mode == "top" -> "https://kitsu.io/api/edge/$kind?${filterParam}sort=-averageRating&page[limit]=$safeLimit&page[offset]=$offset"
            else -> "https://kitsu.io/api/edge/$kind?${filterParam}sort=-userCount&page[limit]=$safeLimit&page[offset]=$offset"
        }
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.api+json")
            .header("User-Agent", "Tsumugi/1.0 (Android)")
            .build()
        val root = http.newCall(req).apply { timeout().timeout(7, java.util.concurrent.TimeUnit.SECONDS) }.await().use { res ->
            if (!res.isSuccessful) error("Kitsu HTTP ${res.code}")
            json.parseToJsonElement(res.body.string()).jsonObject
        }
        val data = root["data"] as? JsonArray ?: return@withContext BrowsePageResult(emptyList(), false)
        val items = data.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val kid = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val attrs = obj["attributes"] as? JsonObject ?: return@mapNotNull null
            if (attrs["nsfw"]?.jsonPrimitive?.contentOrNull == "true") return@mapNotNull null
            val title = attrs["canonicalTitle"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val posterObj = attrs["posterImage"] as? JsonObject
            val cover = posterObj?.get("large")?.jsonPrimitive?.contentOrNull
                ?: posterObj?.get("medium")?.jsonPrimitive?.contentOrNull
                ?: posterObj?.get("original")?.jsonPrimitive?.contentOrNull
                ?: return@mapNotNull null
            val coverObj = attrs["coverImage"] as? JsonObject
            val backdrop = coverObj?.get("large")?.jsonPrimitive?.contentOrNull
                ?: coverObj?.get("original")?.jsonPrimitive?.contentOrNull
                ?: cover
            val year = attrs["startDate"]?.jsonPrimitive?.contentOrNull?.take(4)?.takeIf { it.all(Char::isDigit) }
            val rating = attrs["averageRating"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.let { score ->
                String.format(Locale.US, "%.1f", score / 10.0)
            }
            val desc = attrs["synopsis"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
            val sub = attrs["subtype"]?.jsonPrimitive?.contentOrNull
            val locales = (attrs["titles"] as? JsonObject)?.keys.orEmpty()
            if (isManga && !isKitsuManga(sub, locales)) return@mapNotNull null
            val readingSub = if (isManga) {
                ReadingSubtype.fromCountryOrFormat(format = sub ?: subtypeFilter, title = title)
            } else null
            CatalogItem(
                id = "kitsu-$kind-$kid",
                type = if (isManga) MediaType.MANGA else MediaType.VIDEO,
                subtype = if (isManga) null else VideoSubtype.ANIME,
                source = "kitsu",
                title = title,
                subtitle = listOfNotNull(year, readingSub?.label ?: sub).joinToString(" · ").ifBlank { null },
                description = desc,
                coverUrl = cover,
                backdropUrl = backdrop,
                year = year,
                rating = rating,
                format = sub,
                readingSubtype = readingSub,
                isWebtoon = isManga && ReadingSubtype.isWebtoonLike(readingSub, format = sub)
            )
        }
        remember(items)
        BrowsePageResult(
            items = items,
            hasMore = (filterParam.isNotEmpty() || mode != "trending") && items.size >= safeLimit
        )
    }

    // -------------------------------------------------------------------------
    // 3C. APPLE TV RSS (Curated Top Movies & Top TV Series — zero-key)
    // -------------------------------------------------------------------------
    private fun cleanAppleTvTitle(raw: String, isSeries: Boolean): String {
        var title = raw.trim()
        if (isSeries) {
            title = title
                .replace(Regex(",?\\s*The Complete Series.*$", RegexOption.IGNORE_CASE), "")
                .replace(Regex("[:,]?\\s*Complete Series.*$", RegexOption.IGNORE_CASE), "")
                .replace(Regex(",?\\s*The Season\\s+\\d+.*$", RegexOption.IGNORE_CASE), "")
                .replace(Regex("[:,]?\\s*Seasons?\\s+\\d+.*$", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s*\\(Original\\)$", RegexOption.IGNORE_CASE), "")
        } else {
            title = title.replace(Regex("\\s*\\((19|20)\\d{2}\\)$"), "")
        }
        return title.trim().trimEnd(',', ':', '-', '–').trim()
    }

    suspend fun fetchAppleTvSeries(limit: Int = 25): BrowsePageResult = withContext(Dispatchers.IO) {
        val url = "https://itunes.apple.com/us/rss/toptvseasons/limit=${(limit + 10).coerceIn(15, 45)}/json"
        val root = getJson(url)
        val entries = (root["feed"] as? JsonObject)?.get("entry") as? JsonArray ?: return@withContext BrowsePageResult(emptyList(), false)
        val items = entries.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val rawName = (obj["im:name"] as? JsonObject)?.get("label")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = cleanAppleTvTitle(rawName, isSeries = true).takeIf { it.length >= 2 } ?: return@mapNotNull null
            val rawImg = (obj["im:image"] as? JsonArray)?.lastOrNull()?.jsonObject?.get("label")?.jsonPrimitive?.contentOrNull
                ?: return@mapNotNull null
            val hiResImg = rawImg.replace(Regex("/\\d+x\\d+bb\\.(png|jpg)$"), "/600x900bb.jpg")
            val year = (obj["im:releaseDate"] as? JsonObject)?.get("label")?.jsonPrimitive?.contentOrNull
                ?.take(4)?.takeIf { it.all(Char::isDigit) }
            val genre = (obj["category"] as? JsonObject)?.get("attributes")?.jsonObject?.get("label")?.jsonPrimitive?.contentOrNull
            if (genre != null && genre in EXCLUDED_CINEMETA_GENRES) return@mapNotNull null
            val summary = (obj["summary"] as? JsonObject)?.get("label")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
            val idSlug = name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-')
            CatalogItem(
                id = "appletv-series-$idSlug",
                type = MediaType.VIDEO,
                subtype = VideoSubtype.SERIES,
                source = "appletv",
                title = name,
                subtitle = year,
                description = summary,
                coverUrl = hiResImg,
                backdropUrl = hiResImg,
                year = year,
                genres = listOfNotNull(genre)
            )
        }.distinctBy { it.title.lowercase(Locale.ROOT) }.take(limit)
        remember(items)
        BrowsePageResult(items = items, hasMore = false, availableGenres = SERIES_GENRES)
    }

    suspend fun fetchAppleTvMovies(limit: Int = 25): BrowsePageResult = withContext(Dispatchers.IO) {
        val url = "https://itunes.apple.com/us/rss/topmovies/limit=${limit.coerceIn(10, 40)}/json"
        val root = getJson(url)
        val entries = (root["feed"] as? JsonObject)?.get("entry") as? JsonArray ?: return@withContext BrowsePageResult(emptyList(), false)
        val items = entries.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val rawName = (obj["im:name"] as? JsonObject)?.get("label")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = cleanAppleTvTitle(rawName, isSeries = false).takeIf { it.length >= 2 } ?: return@mapNotNull null
            val rawImg = (obj["im:image"] as? JsonArray)?.lastOrNull()?.jsonObject?.get("label")?.jsonPrimitive?.contentOrNull
                ?: return@mapNotNull null
            val hiResImg = rawImg.replace(Regex("/\\d+x\\d+bb\\.(png|jpg)$"), "/600x900bb.jpg")
            val year = (obj["im:releaseDate"] as? JsonObject)?.get("label")?.jsonPrimitive?.contentOrNull
                ?.take(4)?.takeIf { it.all(Char::isDigit) }
            val genre = (obj["category"] as? JsonObject)?.get("attributes")?.jsonObject?.get("label")?.jsonPrimitive?.contentOrNull
            if (genre != null && genre in EXCLUDED_CINEMETA_GENRES) return@mapNotNull null
            val summary = (obj["summary"] as? JsonObject)?.get("label")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
            val idSlug = name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-')
            CatalogItem(
                id = "appletv-movie-$idSlug-${year.orEmpty()}",
                type = MediaType.VIDEO,
                subtype = VideoSubtype.MOVIE,
                source = "appletv",
                title = name,
                subtitle = year,
                description = summary,
                coverUrl = hiResImg,
                backdropUrl = hiResImg,
                year = year,
                genres = listOfNotNull(genre)
            )
        }.distinctBy { it.title.lowercase(Locale.ROOT) }
        remember(items)
        BrowsePageResult(items = items, hasMore = false, availableGenres = MOVIE_GENRES)
    }

    // -------------------------------------------------------------------------
    // 4. LETTERBOXD PUBLIC LISTS / RSS
    // -------------------------------------------------------------------------
    private suspend fun fetchLetterboxdRawFilms(listUrl: String): List<LetterboxdRawFilm> {
        letterboxdRawCache[listUrl]?.let { return it }
        val cleanUrl = listUrl.trim()
        val parsed = runCatching {
            val rawText = getText(cleanUrl)
            if (cleanUrl.endsWith("/rss", true) || cleanUrl.endsWith("/rss/", true) || rawText.trimStart().startsWith("<?xml")) {
                parseLetterboxdRss(rawText)
            } else {
                parseLetterboxdHtml(rawText)
            }
        }.getOrDefault(emptyList())
        if (parsed.isNotEmpty()) letterboxdRawCache[listUrl] = parsed
        return parsed
    }

    private fun parseLetterboxdRss(xml: String): List<LetterboxdRawFilm> {
        val doc = Jsoup.parse(xml, "", org.jsoup.parser.Parser.xmlParser())
        return doc.select("item").mapNotNull { item ->
            val filmTitle = item.selectFirst("letterboxd|filmTitle, filmTitle")?.text()?.trim()
                ?: item.selectFirst("title")?.text()?.substringBefore(",")?.trim()
                ?: return@mapNotNull null
            val filmYear = item.selectFirst("letterboxd|filmYear, filmYear")?.text()?.trim()
            val descHtml = item.selectFirst("description")?.text().orEmpty()
            val poster = Jsoup.parse(descHtml).selectFirst("img")?.attr("src")?.takeIf { it.startsWith("http") }
            LetterboxdRawFilm(filmTitle, filmYear, poster)
        }.distinctBy { "${it.title.lowercase(Locale.ROOT)}|${it.year}" }
    }

    private fun parseLetterboxdHtml(html: String): List<LetterboxdRawFilm> {
        val doc = Jsoup.parse(html)
        val out = mutableListOf<LetterboxdRawFilm>()
        val nodes = doc.select("li.poster-container, li.posteritem, div.film-poster, div.react-component[data-item-name]")
        for (el in nodes) {
            val itemNameAttr = el.attr("data-item-name").ifBlank {
                el.selectFirst("[data-item-name]")?.attr("data-item-name").orEmpty()
            }
            val filmNameAttr = el.attr("data-film-name").ifBlank {
                el.selectFirst("[data-film-name]")?.attr("data-film-name").orEmpty()
            }
            val yearAttr = el.attr("data-film-release-year").ifBlank {
                el.selectFirst("[data-film-release-year]")?.attr("data-film-release-year").orEmpty()
            }
            val img = el.selectFirst("img")
            val alt = img?.attr("alt")?.trim().orEmpty()
            val poster = img?.attr("src")?.takeIf { it.startsWith("http") && !it.contains("empty-poster") }

            var rawTitle = filmNameAttr.ifBlank { itemNameAttr }.ifBlank { alt }
            var year: String? = yearAttr.ifBlank { null }

            val yearRegex = Regex("\\s*\\((\\d{4})\\)\\s*$")
            val match = yearRegex.find(rawTitle)
            if (match != null) {
                if (year == null) year = match.groupValues[1]
                rawTitle = rawTitle.replace(yearRegex, "").trim()
            }

            if (rawTitle.length >= 2 && !rawTitle.equals("Poster", true)) {
                out.add(LetterboxdRawFilm(rawTitle, year, poster))
            }
        }
        return out.distinctBy { "${it.title.lowercase(Locale.ROOT)}|${it.year}" }
    }

    suspend fun fetchLetterboxdListPage(
        config: LetterboxdListConfig,
        page: Int = 1,
        pageSize: Int = 15
    ): BrowsePageResult = coroutineScope {
        val allRaw = fetchLetterboxdRawFilms(config.url)
        if (allRaw.isEmpty()) return@coroutineScope BrowsePageResult(emptyList(), false)

        val start = ((page - 1) * pageSize).coerceAtLeast(0)
        if (start >= allRaw.size) return@coroutineScope BrowsePageResult(emptyList(), false)
        val slice = allRaw.subList(start, (start + pageSize).coerceAtMost(allRaw.size))

        val resolved = slice.map { raw ->
            async(Dispatchers.IO) {
                resolveSemaphore.withPermit {
                    runCatching {
                        val candidates = fetchCinemetaCatalog("movie", search = raw.title, limit = 5)
                        val exact = candidates.firstOrNull { c ->
                            raw.year != null && c.year == raw.year
                        } ?: candidates.firstOrNull()
                        exact?.copy(source = "letterboxd")
                    }.getOrNull() ?: CatalogItem(
                        id = "lb-${raw.title.lowercase(Locale.ROOT).hashCode()}",
                        type = MediaType.VIDEO,
                        subtype = VideoSubtype.MOVIE,
                        source = "letterboxd",
                        title = raw.title,
                        subtitle = raw.year ?: config.name,
                        coverUrl = raw.posterUrl,
                        backdropUrl = raw.posterUrl,
                        year = raw.year
                    )
                }
            }
        }.awaitAll().distinctBy { it.id }

        remember(resolved)
        BrowsePageResult(
            items = resolved,
            hasMore = start + slice.size < allRaw.size
        )
    }

    // -------------------------------------------------------------------------
    // 5. "RECOMENDADO PARA VOCÊ" — Local Library + History Seeds
    // -------------------------------------------------------------------------
    suspend fun fetchPersonalizedShelf(
        categoryKey: String,
        library: List<LibraryEntity>,
        history: List<HistoryEntity>,
        allowCinemeta: Boolean,
        allowAniList: Boolean,
        allowMal: Boolean = true,
        strings: TsumugiStrings = TsumugiI18n.PT_BR
    ): CatalogShelf? = coroutineScope {
        if (history.isEmpty()) return@coroutineScope null

        val ownedIds = (library.map { it.id } + history.map { it.mediaId }).toSet()
        val ownedTitles = (library.map { it.title.lowercase(Locale.ROOT) } +
            history.map { it.title.lowercase(Locale.ROOT) }).toSet()

        val seeds = (history.sortedByDescending { it.openedAt }.map { h ->
            val cached = itemCache[h.mediaId]
            library.firstOrNull { it.id == h.mediaId } ?: LibraryEntity(
                id = h.mediaId, type = h.mediaType, title = h.title, source = cached?.source ?: "history",
                subtype = cached?.subtype ?: if (h.mediaId.startsWith("al-anime") || h.mediaId.startsWith("ext-anime")) VideoSubtype.ANIME else null
            )
        } + library.sortedByDescending { maxOf(it.lastOpenedAt, it.addedAt) }).distinctBy { it.id }
        val seedNames = mutableListOf<String>()
        val results = mutableListOf<CatalogItem>()
        val sourceRefs = LinkedHashSet<String>()

        if (allowAniList && categoryKey in setOf("all", "anime", "manga")) {
            val otakuSeeds = seeds.filter { item ->
                when (categoryKey) {
                    "manga" -> item.type == MediaType.MANGA
                    "anime" -> item.subtype == VideoSubtype.ANIME
                    else -> item.type == MediaType.MANGA || item.subtype == VideoSubtype.ANIME
                }
            }.take(2)

            val alRecs = otakuSeeds.map { seed ->
                seedNames.add(seed.title)
                async {
                    runCatching {
                        val kind = if (seed.type == MediaType.MANGA) "MANGA" else "ANIME"
                        val alId = Regex("^al-(?:anime|manga)-(\\d+)$")
                            .find(seed.id)?.groupValues?.get(1)?.toIntOrNull()
                        fetchAniListRecommendationsForSeed(kind, alId, if (alId == null) seed.title else null)
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
            if (alRecs.isNotEmpty()) {
                sourceRefs.add("AniList")
                results.addAll(alRecs)
            }
        }

        if (allowMal && categoryKey == "anime" && results.size < 12) {
            val malRecs = runCatching {
                withTimeoutOrNull(4_500) {
                    fetchMalFeed(mediaKind = categoryKey, mode = "recs", page = 1, limit = 12).items
                }.orEmpty()
            }.getOrDefault(emptyList())
            if (malRecs.isNotEmpty()) {
                sourceRefs.add("MyAnimeList")
                results.addAll(malRecs)
            }
        }

        if (allowCinemeta && (categoryKey == "all" || categoryKey == "movie" || categoryKey == "series")) {
            val videoSeeds = seeds.filter { item ->
                when (categoryKey) {
                    "movie" -> item.subtype == VideoSubtype.MOVIE
                    "series" -> item.subtype == VideoSubtype.SERIES
                    else -> item.subtype == VideoSubtype.MOVIE || item.subtype == VideoSubtype.SERIES
                }
            }.take(3)

            if (videoSeeds.isNotEmpty()) {
                videoSeeds.firstOrNull()?.let { if (seedNames.size < 2) seedNames.add(it.title) }
                val favoriteGenres = videoSeeds.flatMap { seed ->
                    itemCache[seed.id]?.genres.orEmpty()
                }.filter { it in MOVIE_GENRES }
                    .groupingBy { it }
                    .eachCount()
                    .entries
                    .sortedByDescending { it.value }
                    .map { it.key }
                    .ifEmpty { listOf("Drama", "Thriller") }
                    .take(2)

                val targetKind = when (categoryKey) {
                    "series" -> "series"
                    "movie" -> "movie"
                    else -> if (videoSeeds.first().subtype == VideoSubtype.SERIES) "series" else "movie"
                }

                val cinRecs = favoriteGenres.map { g ->
                    async {
                        runCatching {
                            fetchCinemetaCatalog(targetKind, catalogId = "top", genre = g, limit = 12)
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll().flatten()
                if (cinRecs.isNotEmpty()) {
                    sourceRefs.add("IMDb")
                    results.addAll(cinRecs)
                }
            }
        }

        val filtered = results
            .filter { it.id !in ownedIds && it.title.lowercase(Locale.ROOT) !in ownedTitles }
            .distinctBy { it.id }
            .take(18)

        if (filtered.isEmpty()) return@coroutineScope null

        val subtitle = strings.personalizedSubtitle(categoryKey)

        rememberShelf(
            CatalogShelf(
                id = "personalized-$categoryKey",
                title = strings.shelfRecommendedForYou,
                categoryKey = categoryKey,
                items = filtered,
                subtitle = subtitle,
                sourceBadge = sourceRefs.take(2).joinToString(" · ").ifBlank { null },
                browseKey = "personalized:$categoryKey"
            )
        )
    }

    // -------------------------------------------------------------------------
    // 6. STREMIO DISCOVERY ADDONS ON HOME
    // -------------------------------------------------------------------------
    private suspend fun fetchStremioAddonShelves(
        categoryKey: String,
        extensions: List<ExtensionEntity>,
        stremioService: StremioService,
        maxShelves: Int
    ): List<CatalogShelf> = coroutineScope {
        val addons = extensions.filter {
            it.enabled &&
                it.kind == ExtensionKind.STREMIO &&
                !it.url.contains("v3-cinemeta.strem.io")
        }
        if (addons.isEmpty()) return@coroutineScope emptyList()

        val targets = mutableListOf<Triple<ExtensionEntity, StremioCatalogDescriptor, String>>()
        for (addon in addons) {
            val catalogs = addonCatalogsCache[addon.url] ?: withTimeoutOrNull(4_000) {
                runCatching { stremioService.fetchAddonCatalogs(addon.url) }.getOrDefault(emptyList())
            }.orEmpty().also {
                if (it.isNotEmpty()) addonCatalogsCache[addon.url] = it
            }

            for (cat in catalogs) {
                val catMediaKey = when {
                    cat.type.equals("anime", true) -> "anime"
                    cat.type.equals("series", true) || cat.type.equals("tv", true) -> "series"
                    cat.type.equals("movie", true) -> "movie"
                    else -> continue
                }
                if (categoryKey == "all" || categoryKey == catMediaKey) {
                    targets.add(Triple(addon, cat, catMediaKey))
                }
                if (targets.size >= maxShelves) break
            }
            if (targets.size >= maxShelves) break
        }

        targets.map { (addon, cat, catMediaKey) ->
            async {
                withTimeoutOrNull(5_500) {
                    runCatching {
                        val items = stremioService.fetchCatalogItems(addon.url, addon.name, cat, skip = 0).take(16)
                        if (items.isEmpty()) return@runCatching null
                        rememberShelf(
                            CatalogShelf(
                                id = "addon-${addon.id}-${cat.type}-${cat.id}",
                                title = cat.name,
                                categoryKey = catMediaKey,
                                items = items,
                                sourceBadge = addon.name,
                                browseKey = "addon:${addon.id}|${cat.type}|${cat.id}"
                            )
                        )
                    }.getOrNull()
                }
            }
        }.awaitAll().filterNotNull()
    }

    // -------------------------------------------------------------------------
    // 7. PROGRESSIVE HOME & CATEGORY ORCHESTRATOR (never blocks on slow APIs!)
    // -------------------------------------------------------------------------
    private fun shelfCacheKey(
        categoryKey: String,
        settings: AppSettings,
        extensions: List<ExtensionEntity>,
        library: List<LibraryEntity>,
        history: List<HistoryEntity>
    ): String = buildString {
        append(categoryKey)
        append("|hidden=$hiddenGenres")
        append("|lang=${TsumugiI18n.forLanguage(settings.appLanguage).code}")
        append("|c=${settings.discoverCinemeta}")
        append("|a=${settings.discoverAniList}")
        append("|m=${settings.discoverMal}")
        append("|k=${settings.discoverKitsu}")
        append("|historyPresent=${history.isNotEmpty()}")
        append("|r=${settings.discoverRecommended}")
        append("|s=${settings.discoverStremioCatalogs}")
        append("|lib=${library.hashCode()}")
        if (settings.discoverRecommended) append("|history=${history.hashCode()}")
        append("|ext=${extensions.hashCode()}")
    }

    fun getCachedCategoryShelves(
        categoryKey: String,
        settings: AppSettings,
        extensions: List<ExtensionEntity>,
        library: List<LibraryEntity>,
        history: List<HistoryEntity>
    ): List<CatalogShelf>? = shelfCache[shelfCacheKey(categoryKey, settings, extensions, library, history)]

    suspend fun loadHomeShelves(force: Boolean = false): List<CatalogShelf> {
        var latest = emptyList<CatalogShelf>()
        loadCategoryShelvesProgressive(
            categoryKey = "all",
            settings = AppSettings(),
            extensions = emptyList(),
            stremioService = null,
            library = emptyList(),
            history = emptyList(),
            force = force,
            onUpdate = { latest = it }
        )
        return latest
    }

    /**
     * Progressive loader: emits shelves via [onUpdate] as fast as each provider finishes
     * (keeping deterministic visual priority order), uses 1 batched GraphQL request for AniList,
     * and enforces strict timeouts on secondary providers (Jikan/Addons/Letterboxd) so tabs NEVER hang.
     */
    suspend fun loadCategoryShelvesProgressive(
        categoryKey: String,
        settings: AppSettings,
        extensions: List<ExtensionEntity>,
        stremioService: StremioService?,
        library: List<LibraryEntity>,
        history: List<HistoryEntity>,
        force: Boolean = false,
        onUpdate: (List<CatalogShelf>) -> Unit
    ): List<CatalogShelf> = coroutineScope {
        val key = shelfCacheKey(categoryKey, settings, extensions, library, history)
        val previous = shelfCache[key].orEmpty()
        val now = System.currentTimeMillis()
        if (!force) {
            shelfCache[key]?.let { cached ->
                onUpdate(cached)
                return@coroutineScope cached
            }
        } else if (previous.isNotEmpty() && now - (shelfFetchedAt[key] ?: 0L) < 20_000L) {
            // Cooldown guard: avoid hammering AniList/Jikan on rapid back-to-back pull-to-refresh bursts (prevents HTTP 429 lockout!)
            delay(280L)
            onUpdate(previous)
            return@coroutineScope previous
        }

        val str = TsumugiI18n.forLanguage(settings.appLanguage)
        val curSeason = currentAnimeSeason()
        val nxtSeason = nextAnimeSeason()

        val buckets = LinkedHashMap<Int, List<CatalogShelf>>()
        val lock = Mutex()

        val roots = HashMap<String, String>()
        var finalShelves = emptyList<CatalogShelf>()
        suspend fun publish(slot: Int, items: List<CatalogShelf>) {
            if (items.isEmpty()) return
            lock.withLock {
                buckets[slot] = items
                val raw = buckets.entries.sortedBy { it.key }.flatMap { it.value }
                    .map { shelf -> shelf.copy(items = shelf.items.filter(::discoverable)) }.filter { it.items.isNotEmpty() }
                finalShelves = withContext(Dispatchers.Default) { deduplicateAcrossShelves(raw, library, roots) }
                if (!force || previous.isEmpty()) {
                    onUpdate(finalShelves)
                }
            }
        }

        val jobs = buildList {
            // Slot 0: Personalized
            val recommend = settings.discoverRecommended && history.isNotEmpty()
            if (recommend) {
                add(launch {
                    withTimeoutOrNull(6_000) {
                        fetchPersonalizedShelf(
                            categoryKey = categoryKey,
                            library = library,
                            history = history,
                            allowCinemeta = settings.discoverCinemeta,
                            allowAniList = settings.discoverAniList,
                            allowMal = settings.discoverMal,
                            strings = str
                        )?.let { publish(0, listOf(it)) }
                    }
                })
            }

            when (categoryKey) {
                "all" -> {
                    // Slot 1: AniList Batch (Season + Trending Manga + Acclaimed Manga in 1 HTTP call!)
                    if (settings.discoverAniList) {
                        add(launch {
                            withTimeoutOrNull(9_000) {
                                runCatching {
                                    fetchAniListBatchShelves(
                                        listOf(
                                            AniListBatchSpec(
                                                alias = "sSeason",
                                                shelfId = "al-anime-season",
                                                title = str.seasonTitle(curSeason.apiSeason),
                                                mediaKind = "ANIME",
                                                categoryKey = "anime",
                                                browseKey = "anilist:anime:season",
                                                filterArgs = """type: ANIME, sort: [POPULARITY_DESC, SCORE_DESC], isAdult: false, genre_not_in: ["Ecchi", "Hentai"], season: ${curSeason.apiSeason}, seasonYear: ${curSeason.year}, format: TV""",
                                                subtitle = curSeason.year.toString()
                                            ),
                                            AniListBatchSpec(
                                                alias = "sMangaTrend",
                                                shelfId = "al-manga-trending",
                                                title = str.shelfMangaTrending,
                                                mediaKind = "MANGA",
                                                categoryKey = "manga",
                                                browseKey = "anilist:manga:trending",
                                                filterArgs = """type: MANGA, countryOfOrigin: JP, format: MANGA, sort: [TRENDING_DESC, POPULARITY_DESC], isAdult: false, genre_not_in: ["Ecchi", "Hentai"], status: RELEASING, popularity_greater: 12000, averageScore_greater: 72"""
                                            ),
                                            AniListBatchSpec(
                                                alias = "sMangaTop",
                                                shelfId = "al-manga-top",
                                                title = str.shelfMangaAcclaimed,
                                                mediaKind = "MANGA",
                                                categoryKey = "manga",
                                                browseKey = "anilist:manga:top",
                                                filterArgs = """type: MANGA, countryOfOrigin: JP, format: MANGA, sort: [SCORE_DESC, POPULARITY_DESC], isAdult: false, genre_not_in: ["Ecchi", "Hentai"], popularity_greater: 30000, averageScore_greater: 78"""
                                            )
                                        )
                                    )
                                }.getOrNull()?.let { list ->
                                    val season = list.filter { it.id == "al-anime-season" }
                                    val manga = list.filter { it.id != "al-anime-season" }
                                    if (season.isNotEmpty()) publish(1, season)
                                    if (manga.isNotEmpty()) publish(4, manga)
                                }
                            }
                        })
                    }

                    // Slots 2, 3, 5, 6: IMDb / Cinemeta Movies & Series
                    if (settings.discoverCinemeta) {
                        add(launch {
                            withTimeoutOrNull(8_500) {
                                shelfFromCinemeta("cm-movie-top", str.shelfMoviesTrending, "movie", "top", null, "cinemeta:movie:top")
                                    ?.let { publish(2, listOf(it)) }
                            }
                        })
                        add(launch {
                            withTimeoutOrNull(8_500) {
                                shelfFromCinemeta("cm-series-top", str.shelfSeriesTrending, "series", "top", null, "cinemeta:series:top")
                                    ?.let { publish(3, listOf(it)) }
                            }
                        })
                        add(launch {
                            withTimeoutOrNull(8_500) {
                                shelfFromCinemeta("cm-movie-rated", str.shelfMoviesAcclaimed, "movie", "imdbRating", null, "cinemeta:movie:imdbRating")
                                    ?.let { publish(5, listOf(it)) }
                            }
                        })
                        add(launch {
                            withTimeoutOrNull(8_500) {
                                shelfFromCinemeta("cm-series-rated", str.shelfSeriesAcclaimed, "series", "imdbRating", null, "cinemeta:series:imdbRating")
                                    ?.let { publish(6, listOf(it)) }
                            }
                        })
                    }

                    // Slot 7: MyAnimeList (non-blocking 4.5s timeout!)
                    if (settings.discoverMal) {
                        add(launch {
                            withTimeoutOrNull(4_500) {
                                runCatching {
                                    val res = fetchMalFeed("anime", "top", page = 1, limit = 25)
                                    res.items.takeIf { it.isNotEmpty() }?.let {
                                        publish(7, listOf(rememberShelf(CatalogShelf("mal-anime-top", str.shelfTopMal, "anime", it, sourceBadge = "MAL", browseKey = "mal:anime:top"))))
                                    }
                                }
                            }
                        })
                    }
                }

                "movie" -> {
                    if (settings.discoverCinemeta) {
                        val specs = listOf(
                            Triple(1, "cm-movie-top" to str.shelfTrending, Triple("top", null as String?, "cinemeta:movie:top")),
                            Triple(2, "cm-movie-rated" to str.shelfTopRated, Triple("imdbRating", null, "cinemeta:movie:imdbRating")),
                            Triple(3, "cm-movie-year" to str.shelfRecentReleases, Triple("year", null, "cinemeta:movie:year")),
                            Triple(4, "cm-movie-scifi" to str.shelfSciFi, Triple("top", "Sci-Fi", "cinemeta:movie:genre:Sci-Fi")),
                            Triple(5, "cm-movie-thriller" to str.shelfThrillerCrime, Triple("top", "Thriller", "cinemeta:movie:genre:Thriller")),
                            Triple(6, "cm-movie-comedy" to str.shelfComedy, Triple("top", "Comedy", "cinemeta:movie:genre:Comedy")),
                            Triple(7, "cm-movie-horror" to str.shelfHorrorMystery, Triple("top", "Horror", "cinemeta:movie:genre:Horror"))
                        )
                        specs.forEach { (slot, idTitle, cfg) ->
                            add(launch {
                                withTimeoutOrNull(8_500) {
                                    shelfFromCinemeta(idTitle.first, idTitle.second, "movie", cfg.first, cfg.second, cfg.third)
                                        ?.let { publish(slot, listOf(it)) }
                                }
                            })
                        }
                        add(launch {
                            withTimeoutOrNull(6_000) {
                                runCatching {
                                    val res = fetchAppleTvMovies(limit = 24)
                                    res.items.takeIf { it.isNotEmpty() }?.let {
                                        publish(8, listOf(rememberShelf(CatalogShelf("appletv-movie-top", str.sortPopular, "movie", it, sourceBadge = "Apple TV", browseKey = "appletv:movie:top"))))
                                    }
                                }
                            }
                        })
                    }
                }

                "series" -> {
                    if (settings.discoverCinemeta) {
                        val specs = listOf(
                            Triple(1, "cm-series-top" to str.shelfTrending, Triple("top", null as String?, "cinemeta:series:top")),
                            Triple(2, "cm-series-rated" to str.shelfTopRated, Triple("imdbRating", null, "cinemeta:series:imdbRating")),
                            Triple(3, "cm-series-year" to str.shelfRecentReleases, Triple("year", null, "cinemeta:series:year")),
                            Triple(4, "cm-series-scifi" to str.shelfSciFi, Triple("top", "Sci-Fi", "cinemeta:series:genre:Sci-Fi")),
                            Triple(5, "cm-series-crime" to str.shelfCrime, Triple("top", "Crime", "cinemeta:series:genre:Crime")),
                            Triple(6, "cm-series-comedy" to str.shelfComedy, Triple("top", "Comedy", "cinemeta:series:genre:Comedy")),
                            Triple(7, "cm-series-mystery" to str.shelfMystery, Triple("top", "Mystery", "cinemeta:series:genre:Mystery"))
                        )
                        specs.forEach { (slot, idTitle, cfg) ->
                            add(launch {
                                withTimeoutOrNull(8_500) {
                                    shelfFromCinemeta(idTitle.first, idTitle.second, "series", cfg.first, cfg.second, cfg.third)
                                        ?.let { publish(slot, listOf(it)) }
                                }
                            })
                        }
                        add(launch {
                            withTimeoutOrNull(6_000) {
                                runCatching {
                                    val res = fetchAppleTvSeries(limit = 24)
                                    res.items.takeIf { it.isNotEmpty() }?.let {
                                        publish(8, listOf(rememberShelf(CatalogShelf("appletv-series-top", str.sortPopular, "series", it, sourceBadge = "Apple TV", browseKey = "appletv:series:top"))))
                                    }
                                }
                            }
                        })
                    }
                }

                "anime" -> {
                    if (settings.discoverAniList) {
                        add(launch {
                            withTimeoutOrNull(10_000) {
                                runCatching {
                                    fetchAniListBatchShelves(
                                        listOf(
                                            AniListBatchSpec(
                                                "aSeason", "al-anime-season", str.seasonTitle(curSeason.apiSeason), "ANIME", "anime", "anilist:anime:season",
                                                """type: ANIME, sort: [POPULARITY_DESC, SCORE_DESC], isAdult: false, genre_not_in: ["Ecchi", "Hentai"], season: ${curSeason.apiSeason}, seasonYear: ${curSeason.year}, format: TV""",
                                                subtitle = curSeason.year.toString()
                                            ),
                                            AniListBatchSpec(
                                                "aTrend", "al-anime-trending", str.shelfTrending, "ANIME", "anime", "anilist:anime:trending",
                                                """type: ANIME, sort: [TRENDING_DESC, POPULARITY_DESC], isAdult: false, genre_not_in: ["Ecchi", "Hentai"], popularity_greater: 20000"""
                                            ),
                                            AniListBatchSpec(
                                                "aTop", "al-anime-top", str.shelfTopRated, "ANIME", "anime", "anilist:anime:top",
                                                """type: ANIME, sort: [SCORE_DESC, POPULARITY_DESC], isAdult: false, genre_not_in: ["Ecchi", "Hentai"], format: TV, popularity_greater: 80000, averageScore_greater: 78"""
                                            ),
                                            AniListBatchSpec(
                                                "aMovie", "al-anime-movies", str.shelfAnimeMovies, "ANIME", "anime", "anilist:anime:movie",
                                                """type: ANIME, sort: [FAVOURITES_DESC, SCORE_DESC], isAdult: false, genre_not_in: ["Ecchi", "Hentai"], format: MOVIE, popularity_greater: 35000, averageScore_greater: 74"""
                                            ),
                                            AniListBatchSpec(
                                                "aNext", "al-anime-upcoming", str.shelfUpcoming, "ANIME", "anime", "anilist:anime:upcoming",
                                                """type: ANIME, sort: [POPULARITY_DESC], isAdult: false, genre_not_in: ["Ecchi", "Hentai"], season: ${nxtSeason.apiSeason}, seasonYear: ${nxtSeason.year}, format: TV""",
                                                subtitle = "${str.seasonTitle(nxtSeason.apiSeason)} ${nxtSeason.year}"
                                            ),
                                            AniListBatchSpec(
                                                "aPsych", "al-anime-psych", str.shelfSeinenPsych, "ANIME", "anime", "anilist:anime:genre:Psychological",
                                                """type: ANIME, sort: [FAVOURITES_DESC, SCORE_DESC], isAdult: false, genre_not_in: ["Ecchi", "Hentai"], genre: "Psychological", format: TV, popularity_greater: 35000, averageScore_greater: 74"""
                                            ),
                                            AniListBatchSpec(
                                                "aGems", "al-anime-gems", str.shelfHiddenGems, "ANIME", "anime", "anilist:anime:gems",
                                                """type: ANIME, sort: [SCORE_DESC, FAVOURITES_DESC], isAdult: false, genre_not_in: ["Ecchi", "Hentai"], format: TV, popularity_greater: 10000, popularity_lesser: 65000, averageScore_greater: 77""",
                                                subtitle = str.shelfHiddenGemsSub
                                            )
                                        )
                                    )
                                }.getOrNull()?.let { publish(1, it) }
                            }
                        })
                    }

                    if (settings.discoverMal) {
                        add(launch {
                            withTimeoutOrNull(7_000) {
                                runCatching {
                                    val res = fetchMalFeed("anime", "top", page = 1, limit = 25)
                                    res.items.takeIf { it.isNotEmpty() }?.let {
                                        publish(5, listOf(rememberShelf(CatalogShelf("mal-anime-top", str.shelfTopMal, "anime", it, sourceBadge = "MyAnimeList", browseKey = "mal:anime:top"))))
                                    }
                                }
                            }
                        })
                        if (recommend) add(launch {
                            withTimeoutOrNull(7_000) {
                                runCatching {
                                    val res = fetchMalFeed("anime", "recs", page = 1, limit = 20)
                                    res.items.takeIf { it.isNotEmpty() }?.let {
                                        publish(7, listOf(rememberShelf(CatalogShelf("mal-anime-recs", str.shelfRecommendedForYou, "anime", it, sourceBadge = "MyAnimeList", browseKey = "mal:anime:recs"))))
                                    }
                                }
                            }
                        })
                    }

                    // Slot 6: Kitsu Trending Anime (fast zero-key reference catalog)
                    if (settings.discoverKitsu) add(launch {
                        withTimeoutOrNull(6_500) {
                            runCatching {
                                val res = fetchKitsuFeed("anime", "trending", page = 1, limit = 20)
                                res.items.takeIf { it.isNotEmpty() }?.let {
                                    publish(6, listOf(rememberShelf(CatalogShelf("kitsu-anime-trending", str.shelfTrending, "anime", it, sourceBadge = "Kitsu", browseKey = "kitsu:anime:trending"))))
                                }
                            }
                        }
                    })
                }

                "manga" -> {
                    // Slot 1: AniList Curated Japanese Manga + Top Manhwa shelf
                    if (settings.discoverAniList) {
                        add(launch {
                            withTimeoutOrNull(10_000) {
                                runCatching {
                                    val specs = listOf(
                                        AniListBatchSpec(
                                            "mTrend", "al-manga-trending", str.shelfTrending, "MANGA", "manga", "anilist:manga:trending",
                                            """type: MANGA, countryOfOrigin: JP, format: MANGA, sort: [TRENDING_DESC, POPULARITY_DESC], isAdult: false, genre_not_in: ["Ecchi", "Hentai"], status: RELEASING, popularity_greater: 12000, averageScore_greater: 72""",
                                            subtitle = str.shelfOngoingSub
                                        ),
                                        AniListBatchSpec(
                                            "mNewGen", "al-manga-newgen", str.shelfMangaNewGen, "MANGA", "manga", "anilist:manga:newgen",
                                            """type: MANGA, countryOfOrigin: JP, format: MANGA, sort: [POPULARITY_DESC, TRENDING_DESC], isAdult: false, genre_not_in: ["Ecchi", "Hentai"], status: RELEASING, startDate_greater: 20210000, popularity_greater: 6000, averageScore_greater: 73""",
                                            subtitle = str.shelfMangaNewGenSub
                                        ),
                                        AniListBatchSpec(
                                            "mTop", "al-manga-top", str.shelfTopRated, "MANGA", "manga", "anilist:manga:top",
                                            """type: MANGA, countryOfOrigin: JP, format: MANGA, sort: [SCORE_DESC, POPULARITY_DESC], isAdult: false, genre_not_in: ["Ecchi", "Hentai"], popularity_greater: 30000, averageScore_greater: 78"""
                                        ),
                                        AniListBatchSpec(
                                            "mDone", "al-manga-completed", str.shelfClassics, "MANGA", "manga", "anilist:manga:completed",
                                            """type: MANGA, countryOfOrigin: JP, format: MANGA, sort: [FAVOURITES_DESC, SCORE_DESC], isAdult: false, genre_not_in: ["Ecchi", "Hentai"], status: FINISHED, popularity_greater: 25000, averageScore_greater: 76""",
                                            subtitle = str.shelfCompletedSub
                                        ),
                                        AniListBatchSpec(
                                            "mPsych", "al-manga-psych", str.shelfSeinenPsych, "MANGA", "manga", "anilist:manga:genre:Psychological",
                                            """type: MANGA, countryOfOrigin: JP, format: MANGA, sort: [POPULARITY_DESC, SCORE_DESC], isAdult: false, genre_not_in: ["Ecchi", "Hentai"], genre: "Psychological", popularity_greater: 15000, averageScore_greater: 74"""
                                        ),
                                        AniListBatchSpec(
                                            "mComedy", "al-manga-comedy", str.shelfComedy, "MANGA", "manga", "anilist:manga:genre:Comedy",
                                            """type: MANGA, countryOfOrigin: JP, format: MANGA, sort: [SCORE_DESC, POPULARITY_DESC], isAdult: false, genre_in: ["Comedy", "Slice of Life"], genre_not_in: ["Action", "Ecchi", "Hentai"], popularity_greater: 15000, averageScore_greater: 74"""
                                        ),
                                        AniListBatchSpec(
                                            "mGems", "al-manga-gems", str.shelfHiddenGems, "MANGA", "manga", "anilist:manga:gems",
                                            """type: MANGA, countryOfOrigin: JP, format: MANGA, sort: [SCORE_DESC, FAVOURITES_DESC], isAdult: false, genre_not_in: ["Ecchi", "Hentai"], popularity_greater: 4500, popularity_lesser: 35000, averageScore_greater: 78""",
                                            subtitle = str.shelfHiddenGemsSub
                                        ),
                                    )
                                    fetchAniListBatchShelves(specs)
                                }.getOrNull()?.let { list ->
                                    val topShelves = list.filter { it.id == "al-manga-trending" || it.id == "al-manga-newgen" }
                                    val coreShelves = list.filter { it.id != "al-manga-trending" && it.id != "al-manga-newgen" }
                                    if (topShelves.isNotEmpty()) publish(1, topShelves)
                                    if (coreShelves.isNotEmpty()) publish(4, coreShelves)
                                }
                            }
                        })
                    }

                    // Slot 2: MyAnimeList Publishing JP Manga (serialized via jikanMutex so 2 calls never self-429)
                    if (settings.discoverMal) {
                        add(launch {
                            withTimeoutOrNull(8_000) {
                                runCatching {
                                    val res = fetchMalFeed("manga", "publishing", page = 1, limit = 25)
                                    res.items.takeIf { it.isNotEmpty() }?.let {
                                        publish(2, listOf(rememberShelf(CatalogShelf("mal-manga-publishing", str.shelfTopManga, "manga", it, subtitle = str.shelfOngoingSub, sourceBadge = "MyAnimeList", browseKey = "mal:manga:publishing"))))
                                    }
                                }
                            }
                        })
                        add(launch {
                            withTimeoutOrNull(8_000) {
                                runCatching {
                                    val res = fetchMalFeed("manga", "popular", page = 1, limit = 25)
                                    res.items.takeIf { it.isNotEmpty() }?.let {
                                        publish(6, listOf(rememberShelf(CatalogShelf("mal-manga-popular", str.sortPopular, "manga", it, sourceBadge = "MyAnimeList", browseKey = "mal:manga:popular"))))
                                    }
                                }
                            }
                        })
                    }

                    // Slot 5: Kitsu Trending Manga (fast zero-key reference catalog)
                    if (settings.discoverKitsu) add(launch {
                        withTimeoutOrNull(6_500) {
                            runCatching {
                                val res = fetchKitsuFeed("manga", "trending", page = 1, limit = 20)
                                res.items.takeIf { it.isNotEmpty() }?.let {
                                    publish(5, listOf(rememberShelf(CatalogShelf("kitsu-manga-trending", str.shelfTrending, "manga", it, sourceBadge = "Kitsu", browseKey = "kitsu:manga:trending"))))
                                }
                            }
                        }
                    })
                }
            }

            // Discovery addon catalogs — ONLY on core video tabs, NEVER cluttering "Tudo" or reading tabs!
            if (settings.discoverStremioCatalogs && stremioService != null && categoryKey in setOf("movie", "series", "anime")) {
                add(launch {
                    withTimeoutOrNull(7_000) {
                        val addonShelves = fetchStremioAddonShelves(
                            categoryKey = categoryKey,
                            extensions = extensions,
                            stremioService = stremioService,
                            maxShelves = 5
                        )
                        if (addonShelves.isNotEmpty()) publish(20, addonShelves)
                    }
                })
            }
        }

        jobs.forEach { it.join() }

        if (categoryKey == "anime" && settings.discoverAniList && buckets[1].isNullOrEmpty() && previous.none { it.id.startsWith("al-anime-") }) {
            withTimeoutOrNull(4_000) {
                val fallback = runCatching { fetchAniListFeed("ANIME", "trending", perPage = 18).items }.getOrDefault(emptyList())
                if (fallback.isNotEmpty()) publish(1, listOf(rememberShelf(CatalogShelf("al-anime-trending", str.shelfTrending, "anime", fallback, sourceBadge = "AniList", browseKey = "anilist:anime:trending"))))
            }
        }
        // Merge refreshed shelves with previous shelves so transient 429 / slow timeouts NEVER wipe healthy shelves!
        val merged = if (force && previous.isNotEmpty()) {
            val freshById = finalShelves.associateBy { it.id }
            val preservedOrder = previous.map { prev -> freshById[prev.id] ?: prev }
            val existingIds = previous.map { it.id }.toSet()
            val brandNew = finalShelves.filter { it.id !in existingIds }
            val combined = (preservedOrder + brandNew)
                .map { shelf -> shelf.copy(items = shelf.items.filter(::discoverable)) }
                .filter { it.items.isNotEmpty() }
            withContext(Dispatchers.Default) { deduplicateAcrossShelves(combined, library, HashMap()) }
        } else {
            finalShelves.ifEmpty { previous }
        }
        if (merged.isNotEmpty()) {
            shelfCache[key] = merged
            shelfFetchedAt[key] = System.currentTimeMillis()
            if (force && previous.isNotEmpty()) onUpdate(merged)
        }
        merged
    }

    private suspend fun shelfFromCinemeta(
        id: String,
        title: String,
        kind: String,
        catalogId: String,
        genre: String?,
        browseKey: String
    ): CatalogShelf? = runCatching {
        val items = fetchCinemetaCatalog(kind, catalogId = catalogId, genre = genre, limit = 40)
        items.takeIf { it.isNotEmpty() }?.let {
            rememberShelf(CatalogShelf(id, title, kind, it, sourceBadge = "IMDb", browseKey = browseKey))
        }
    }.getOrNull()

    // -------------------------------------------------------------------------
    // 8. UNIFIED PAGINATED LOADER FOR "VER TUDO" (CategoryBrowseScreen)
    // -------------------------------------------------------------------------
    suspend fun loadBrowsePage(
        browseKey: String,
        page: Int,
        sortMode: String = "default",
        genreFilter: String? = null,
        stremioService: StremioService,
        extensions: List<ExtensionEntity>,
        letterboxdLists: List<LetterboxdListConfig>,
        library: List<LibraryEntity>,
        history: List<HistoryEntity>
    ): BrowsePageResult {
        val parts = browseKey.split(":")
        val engine = parts.firstOrNull().orEmpty()

        return when (engine) {
            "cinemeta" -> {
                val kind = parts.getOrNull(1) ?: "movie"
                val sub = parts.getOrNull(2) ?: "top"
                val baseGenre = if (sub == "genre") parts.getOrNull(3) else null
                val effectiveGenre = genreFilter ?: baseGenre
                val effectiveCatalog = when (sortMode) {
                    "score" -> "imdbRating"
                    "recent" -> "year"
                    "popular" -> "top"
                    else -> if (sub == "genre") "top" else sub
                }
                val skip = (page - 1) * 40
                val items = fetchCinemetaCatalog(
                    kind = kind,
                    catalogId = effectiveCatalog,
                    genre = effectiveGenre,
                    skip = skip,
                    limit = 36
                )
                BrowsePageResult(
                    items = items,
                    hasMore = items.size >= 12,
                    availableGenres = if (kind == "series") SERIES_GENRES else MOVIE_GENRES
                )
            }

            "anilist" -> {
                val mediaKind = (parts.getOrNull(1) ?: "anime").uppercase(Locale.ROOT)
                val mode = parts.getOrNull(2) ?: "top"
                val baseGenre = if (mode == "genre") parts.getOrNull(3) else null
                val effectiveGenre = genreFilter ?: baseGenre
                val effectiveMode = if (effectiveGenre != null && mode != "season" && mode != "upcoming") {
                    if (mode == "top" || mode == "trending" || mode == "completed" || mode == "movie") mode else "genre"
                } else {
                    mode
                }
                fetchAniListFeed(
                    mediaKind = mediaKind,
                    mode = effectiveMode,
                    genre = effectiveGenre,
                    sortOverride = sortMode,
                    page = page,
                    perPage = 24,
                    dedupe = false
                )
            }

            "mal" -> {
                val mediaKind = parts.getOrNull(1) ?: "anime"
                val baseMode = parts.getOrNull(2) ?: "top"
                val effectiveMode = when {
                    baseMode == "recs" -> "recs"
                    sortMode == "popular" -> "popular"
                    sortMode == "score" -> "top"
                    else -> baseMode
                }
                fetchMalFeed(mediaKind = mediaKind, mode = effectiveMode, page = page, limit = 24)
            }

            "kitsu" -> {
                val mediaKind = parts.getOrNull(1) ?: "anime"
                val baseMode = parts.getOrNull(2) ?: "trending"
                val isSubtypeKey = baseMode in setOf("manhwa", "manhua", "manga")
                val subtypeFilter = if (isSubtypeKey) baseMode else null
                val effectiveMode = when (sortMode) {
                    "score" -> "top"
                    "popular" -> "popular"
                    else -> if (isSubtypeKey || (page > 1 && baseMode == "trending")) "popular" else baseMode
                }
                fetchKitsuFeed(mediaKind = mediaKind, mode = effectiveMode, page = page, limit = 20, subtypeFilter = subtypeFilter)
            }

            "appletv" -> {
                if (page > 1) return BrowsePageResult(emptyList(), false)
                val kind = parts.getOrNull(1) ?: "movie"
                if (kind == "series") fetchAppleTvSeries(limit = 30) else fetchAppleTvMovies(limit = 30)
            }

            "letterboxd" -> {
                val listId = browseKey.removePrefix("letterboxd:")
                val cfg = letterboxdLists.firstOrNull { it.id == listId }
                    ?: return BrowsePageResult(emptyList(), false)
                fetchLetterboxdListPage(cfg, page = page, pageSize = 15)
            }

            "personalized" -> {
                if (page > 1) return BrowsePageResult(emptyList(), false)
                val cat = parts.getOrNull(1) ?: "all"
                val shelf = fetchPersonalizedShelf(cat, library, history, allowCinemeta = true, allowAniList = true)
                BrowsePageResult(items = shelf?.items.orEmpty(), hasMore = false)
            }

            "addon" -> {
                val payload = browseKey.removePrefix("addon:").split("|")
                val extId = payload.getOrNull(0).orEmpty()
                val catType = payload.getOrNull(1) ?: "movie"
                val catId = payload.getOrNull(2).orEmpty()
                val addon = extensions.firstOrNull { it.id == extId }
                    ?: return BrowsePageResult(emptyList(), false)
                val catalogs = addonCatalogsCache[addon.url] ?: runCatching {
                    stremioService.fetchAddonCatalogs(addon.url)
                }.getOrDefault(emptyList()).also {
                    if (it.isNotEmpty()) addonCatalogsCache[addon.url] = it
                }
                val desc = catalogs.firstOrNull { it.type == catType && it.id == catId }
                    ?: StremioCatalogDescriptor(catType, catId, addon.name)
                val skip = (page - 1) * 24
                val items = stremioService.fetchCatalogItems(
                    manifestUrl = addon.url,
                    addonName = addon.name,
                    catalog = desc,
                    genre = genreFilter,
                    skip = skip
                )
                remember(items)
                BrowsePageResult(
                    items = items,
                    hasMore = desc.supportsSkip && items.size >= 10,
                    availableGenres = desc.genres
                )
            }

            else -> BrowsePageResult(emptyList(), false)
        }.let { result -> result.copy(items = result.items.filter(::discoverable)) }
    }

    // -------------------------------------------------------------------------
    // 9. SEARCH ALL
    // -------------------------------------------------------------------------
    internal suspend fun searchAddon(
        stremioService: StremioService, addon: ExtensionEntity, query: String, scope: String
    ): List<CatalogItem> {
        val catalogs = addonCatalogsCache[addon.url] ?: stremioService.fetchAddonCatalogs(addon.url).also {
            addonCatalogsCache[addon.url] = it
        }
        val hits = mutableListOf<CatalogItem>()
        var failure: Exception? = null
        for (catalog in catalogs.filter { it.acceptsSearch(scope) }) {
            try {
                hits += stremioService.fetchCatalogItems(addon.url, addon.name, catalog, search = query)
                    .filter(::allowed)
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (error: Exception) {
                failure = error
            }
        }
        if (hits.isEmpty()) failure?.let { throw it }
        return hits.distinctBy { it.id }
    }

    suspend fun searchAll(query: String): List<CatalogShelf> = coroutineScope {
        val q = query.trim()
        if (q.length < 2) return@coroutineScope emptyList()

        val moviesDef = async { runCatching { fetchCinemetaCatalog("movie", q) }.getOrDefault(emptyList()) }
        val seriesDef = async { runCatching { fetchCinemetaCatalog("series", q) }.getOrDefault(emptyList()) }
        val animeDef = async { runCatching { fetchAniListCatalog("ANIME", q) }.getOrDefault(emptyList()) }
        val mangaDef = async { runCatching { fetchAniListCatalog("MANGA", q) }.getOrDefault(emptyList()) }

        buildList {
            moviesDef.await().takeIf { it.isNotEmpty() }?.let { add(CatalogShelf("s-movie", "Filmes", "movie", it)) }
            seriesDef.await().takeIf { it.isNotEmpty() }?.let { add(CatalogShelf("s-series", "Séries", "series", it)) }
            animeDef.await().takeIf { it.isNotEmpty() }?.let { add(CatalogShelf("s-anime", "Animes", "anime", it)) }
            mangaDef.await().takeIf { it.isNotEmpty() }?.let { add(CatalogShelf("s-manga", "Mangás", "manga", it)) }
        }
    }
}


// Restrict discovery only. Direct search and saved titles remain available.
internal fun CatalogItem.matchesExploreFormat(): Boolean {
    if (type != MediaType.MANGA) return true
    if (readingSubtype != ReadingSubtype.MANGA || !format.equals("manga", true)) return false
    return countryOfOrigin == "JP" || (countryOfOrigin == null && source in setOf("myanimelist", "kitsu"))
}

internal fun isKitsuManga(subtype: String?, locales: Set<String>) =
    subtype.equals("manga", true) && "ja_jp" in locales &&
        locales.none { it.startsWith("ko_") || it.startsWith("zh_") }
