package com.tsumugi.app.data.model

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

@Serializable
enum class MediaType { VIDEO, MANGA }

@Serializable
enum class VideoSubtype { MOVIE, SERIES, ANIME }

@Serializable
enum class ReadingSubtype(val label: String) {
    MANGA("Mangá"),
    MANHWA("Manhwa"),
    MANHUA("Manhua");

    companion object {
        fun fromCountryOrFormat(
            country: String? = null,
            format: String? = null,
            genres: List<String> = emptyList(),
            language: String? = null,
            source: String? = null,
            title: String? = null
        ): ReadingSubtype {
            val fmt = format?.trim()?.lowercase().orEmpty()
            val c = country?.trim()?.uppercase().orEmpty()
            val lang = language?.trim()?.lowercase().orEmpty()
            val gLower = genres.map { it.lowercase() }

            if (fmt == "manhwa" || c == "KR" || lang == "ko") return MANHWA
            if (fmt == "manhua" || c == "CN" || c == "TW" || c == "HK" || lang == "zh" || lang == "zh-hk") return MANHUA
            if (gLower.any { it.contains("manhwa") || it.contains("korean") }) return MANHWA
            if (gLower.any { it.contains("manhua") || it.contains("chinese") }) return MANHUA
            return MANGA
        }

        fun isWebtoonLike(
            subtype: ReadingSubtype?,
            genres: List<String> = emptyList(),
            format: String? = null,
            subtitle: String? = null
        ): Boolean {
            if (subtype == MANHWA || subtype == MANHUA) return true
            val gLower = genres.map { it.lowercase() }
            if (gLower.any { it.contains("long strip") || it.contains("webtoon") || it.contains("full color") }) return true
            val f = format?.lowercase().orEmpty()
            if (f.contains("webtoon") || f.contains("long strip")) return true
            val s = subtitle?.lowercase().orEmpty()
            if (s.contains("webtoon") || s.contains("long strip")) return true
            return false
        }
    }
}

object MediaTabs {
    const val ALL = "all"
    const val MOVIE = "movie"
    const val SERIES = "series"
    const val ANIME = "anime"
    const val MANGA = "manga"

    val ALL_TABS: List<String> = listOf(ALL, MOVIE, SERIES, ANIME, MANGA)
}

@Serializable
enum class LibraryStatus(val label: String) {
    IN_PROGRESS("Em andamento"),
    PLAN("Planejado"),
    PAUSED("Pausado"),
    COMPLETED("Concluído")
}

@Serializable
enum class LibraryGroupBy(val label: String) {
    MEDIA("Por mídia"),
    STATUS("Por status"),
    CATEGORY("Por categoria"),
    NONE("Sem separar")
}

@Serializable
enum class LibrarySortBy(val label: String) {
    MANUAL("Manual"),
    RECENT("Atualizado"),
    LAST_OPENED("Última leitura"),
    ADDED("Adicionado"),
    TITLE("A–Z"),
    NEW_UNITS("Novidades"),
    PROGRESS("Progresso"),
    RATING("Nota"),
    YEAR("Ano")
}

@Serializable
enum class LibraryViewMode(val label: String) {
    GRID("Grade"),
    COMPACT("Compacta"),
    LIST("Lista"),
    STACK("Pilha")
}

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("Sistema"),
    DARK("Escuro"),
    LIGHT("Claro"),
    AMOLED("AMOLED")
}

@Serializable
enum class AppThemePreset(
    val displayName: String,
    val darkSubtitle: String,
    val lightSubtitle: String
) {
    @OptIn(ExperimentalSerializationApi::class)
    @JsonNames("BESAID_BOTANICAL")
    TSUMUGI_BOTANICAL("Tsumugi Botanical", "Charcoal", "Sage"),
    CATPPUCCIN("Catppuccin", "Mocha", "Latte"),
    TOKYO_NIGHT("Tokyo Night", "Night", "Day"),
    ROSE_PINE("Rosé Pine", "Main", "Dawn"),
    GRUVBOX_RETRO("Gruvbox Retro", "Dark", "Light"),
    DECAY_GREEN("Decay Green", "Decay", "Mint"),
    MATERIAL_SAKURA("Material Sakura", "Night", "Blossom"),
    NORDIC_BLUE("Nordic Blue", "Polar Night", "Snow Storm"),
    GRAPHITE_MONO("Graphite Mono", "Obsidian", "Porcelain"),
    SYNTH_WAVE("Synth Wave", "Outrun", "Pastel"),
    BAD_BLOOD("Bad Blood", "Crimson", "Ruby"),
    TIDAL("Tidal Blue", "Deep Sea", "Seafoam"),
    AMBER("Amber Dusk", "Espresso", "Honey"),
    EVERFOREST("Everforest", "Forest", "Parchment")
}

@Serializable
enum class AppLanguage(val nativeName: String) {
    SYSTEM("Sistema"),
    PT_BR("Português (BR)"),
    EN("English"),
    ES("Español"),
    FR("Français"),
    DE("Deutsch"),
    JA("日本語"),
    ZH("中文 (简体)")
}

@Serializable
enum class MangaReadingMode(val label: String) {
    RTL("Mangá (D→E)"),
    LTR("Padrão (E→D)"),
    VERTICAL("Vertical"),
    WEBTOON("Webtoon")
}

@Serializable
enum class MangaScaleType(val label: String) {
    FIT_SCREEN("Tela"),
    FIT_WIDTH("Largura"),
    FIT_HEIGHT("Altura"),
    ORIGINAL("Original")
}

@Serializable
enum class MangaReaderBg(val label: String) {
    BLACK("Preto"),
    DARK_GRAY("Cinza"),
    WHITE("Branco")
}

@Serializable
enum class MangaOrientation(val label: String) {
    AUTO("Auto"),
    PORTRAIT("Retrato"),
    LANDSCAPE("Paisagem")
}

@Serializable
enum class ExtensionKind(val label: String, val group: String) {
    PARSER_JAR("Pacote de Parsers (.jar)", "MANGA"),
    MIHON_REPO("Repo Mihon / Komikku", "MANGA"),
    ANIKKU_REPO("Repo Anikku / Aniyomi", "VIDEO"),
    STREMIO("Extensão de vídeo", "VIDEO"),
    NUVIO_JS("Plugin Nuvio JS", "VIDEO")
}

@Serializable
data class LetterboxdListConfig(
    val id: String,
    val name: String,
    val url: String,
    val enabled: Boolean = true
)

@Serializable
data class FavoriteLayout(
    val sort: LibrarySortBy = LibrarySortBy.RECENT,
    val ascending: Boolean = false,
    val order: List<String> = emptyList(),
    val mode: LibraryViewMode = LibraryViewMode.GRID,
    val columns: Int = 3,
    val rows: Int = 2
)

@Serializable
data class AppSettings(
    val homeOrder: List<String> = listOf("books", "videos", "updates", "activity", "links"),
    val homeHidden: Set<String> = emptySet(),
    val homeDismissed: Map<String, Long> = emptyMap(),
    val homeSize: Int = 1,
    val homeDepth: Boolean = false,
    val homeMotion: Int = 1,
    val homeGoal: Int = 5,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val themePreset: AppThemePreset = AppThemePreset.TSUMUGI_BOTANICAL,
    val defaultMangaMode: MangaReadingMode = MangaReadingMode.RTL,
    val mangaScaleType: MangaScaleType = MangaScaleType.FIT_SCREEN,
    val mangaReaderBg: MangaReaderBg = MangaReaderBg.BLACK,
    val mangaOrientation: MangaOrientation = MangaOrientation.AUTO,
    val mangaDoublePage: Boolean = false,
    val mangaDoublePageShift: Boolean = true,
    val mangaSidePadding: Int = 0,
    val mangaShowPageIndicator: Boolean = true,
    val mangaKeepScreenOn: Boolean = true,
    val mangaTapNavigation: Boolean = true,
    val mangaInvertTapZones: Boolean = false,
    val mangaPageTransitions: Boolean = true,
    val mangaCustomBrightness: Boolean = false,
    val mangaBrightnessLevel: Float = 0.7f,
    val mangaWarmFilter: Boolean = false,
    val mangaGrayscale: Boolean = false,
    val preferExternalVideoPlayer: Boolean = false,
    val libraryGroupBy: LibraryGroupBy = LibraryGroupBy.MEDIA,
    val librarySortBy: LibrarySortBy = LibrarySortBy.RECENT,
    val librarySortAscending: Boolean = false,
    val libraryViewMode: LibraryViewMode = LibraryViewMode.GRID,
    val libraryColumns: Int = 1,
    val libraryRows: Int = 2,
    val libraryManualOrder: List<String> = emptyList(),
    val libraryShowNewBadge: Boolean = true,
    val libraryShowDownloadBadge: Boolean = true,
    val libraryShowCategoryTabs: Boolean = true,
    val libraryShowDefaultTab: Boolean = true,
    val favoriteExtraTabs: Set<String> = emptySet(),
    val favoriteLayouts: Map<String, FavoriteLayout> = emptyMap(),
    val favoriteCounts: Boolean = false,
    val hideEmptyFavorites: Boolean = false,
    val favoriteProgress: Boolean = true,
    val favoriteDefault: Long? = null,
    val favoriteLast: String = "",
    /** Background check for new chapters / episodes. 0 = disabled. */
    val libraryUpdateIntervalHours: Int = 12,
    val libraryUpdateWifiOnly: Boolean = false,
    val downloadWifiOnly: Boolean = false,
    val downloadConcurrency: Int = 2,
    val downloadMangaAsCbz: Boolean = false,
    val downloadDeleteAfterFinish: Boolean = false,
    val downloadSubtitles: Boolean = true,
    // Discovery & Home recommendations
    val discoverCinemeta: Boolean = true,
    val discoverAniList: Boolean = true,
    val discoverMal: Boolean = true,
    val discoverKitsu: Boolean = true,
    val discoverRecommended: Boolean = true,
    val discoverStremioCatalogs: Boolean = true,
    val letterboxdLists: List<LetterboxdListConfig> = emptyList(),
    /** Selected language codes for extension filtering (empty = all languages). */
    val sourceLayout: Int = 0,
    val extensionLanguages: List<String> = listOf("pt", "all"),
    val hideNsfwExtensions: Boolean = true,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM
)
