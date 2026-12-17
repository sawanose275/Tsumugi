package com.tsumugi.app.data.extensions

import com.tsumugi.app.data.local.ExtensionEntity
import com.tsumugi.app.data.model.ExtensionKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

sealed class DetectedUrlResult {
    data class SingleExtension(val entity: ExtensionEntity, val label: String) : DetectedUrlResult()
    data class MultiExtensions(val entities: List<ExtensionEntity>, val label: String) : DetectedUrlResult()
}

/**
 * Neutral URL format detector for user-provided sources (no built-in repositories or presets):
 * - External parser `.jar` packs
 * - Extension repositories v2 (`index.pb`, `repo.json`) and v1 (`index.min.json`)
 * - Catalog/stream addon manifests (`manifest.json` / `stremio://`)
 * - External JS provider lists
 */
class ApkExtensionEngine(
    private val http: OkHttpClient,
    private val repoEngine: ExternalRepoEngine
) {
    private val sourceDownloads = http.forSourceDownloads()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun detectAndBuild(rawInput: String, customName: String? = null): DetectedUrlResult =
        withContext(Dispatchers.IO) {
            var url = parseInstallLink(rawInput.trim())?.url ?: rawInput.trim()
            if (url.isBlank()) error("Informe uma URL válida.")

            if (url.startsWith("stremio://")) {
                url = "https://" + url.removePrefix("stremio://")
            } else if (!url.startsWith("http://") && !url.startsWith("https://")) {
                url = "https://$url"
            }

            requireSecureSource(url)

            // Convert standard github.com/owner/repo/raw/branch/path -> raw.githubusercontent.com
            val ghRawMatch = Regex("^https?://github\\.com/([^/]+)/([^/]+)/raw/(.+)$", RegexOption.IGNORE_CASE)
                .find(url)
            if (ghRawMatch != null) {
                val (owner, repo, rest) = ghRawMatch.destructured
                url = "https://raw.githubusercontent.com/$owner/$repo/$rest"
            }

            // Convert github.com/owner/repo/blob/branch/path -> raw.githubusercontent.com
            val ghBlobMatch = Regex("^https?://github\\.com/([^/]+)/([^/]+)/blob/(.+)$", RegexOption.IGNORE_CASE)
                .find(url)
            if (ghBlobMatch != null) {
                val (owner, repo, rest) = ghBlobMatch.destructured
                url = "https://raw.githubusercontent.com/$owner/$repo/$rest"
            }

            // 1. External parser .jar pack
            if (url.substringBefore("?").lowercase().endsWith(".jar")) {
                val fileName = url.substringBefore("?").substringAfterLast("/").removeSuffix(".jar").ifBlank { hostName(url) }
                val name = customName?.takeIf { it.isNotBlank() } ?: fileName
                val stableHash = url.lowercase().hashCode().toUInt().toString(16)
                return@withContext DetectedUrlResult.SingleExtension(
                    entity = ExtensionEntity(
                        id = "jar-${fileName.lowercase().replace(Regex("[^a-z0-9]"), "-")}-$stableHash",
                        kind = ExtensionKind.PARSER_JAR,
                        name = name,
                        description = "Pacote externo (.jar · ${hostName(url)})",
                        url = url,
                        enabled = true
                    ),
                    label = "Pacote de leitura (.jar)"
                )
            }

            // 2. Direct binary Protobuf repo (.pb) or repo.json
            val pathLower = url.substringBefore("?").lowercase()
            if (pathLower.endsWith(".pb") || pathLower.endsWith("/repo.json") || pathLower.endsWith("/index.min.json")) {
                return@withContext buildRepoResult(url, customName)
            }

            // 3. Bare github.com/owner/repo URL -> neutrally probe standard index paths
            val ghMatch = Regex("^https?://github\\.com/([^/]+)/([^/]+)/?$", RegexOption.IGNORE_CASE)
                .find(url)
            if (ghMatch != null) {
                val (owner, repo) = ghMatch.destructured
                val candidates = listOf(
                    "https://raw.githubusercontent.com/$owner/$repo/repo/index.pb",
                    "https://raw.githubusercontent.com/$owner/$repo/repo/index.min.json",
                    "https://raw.githubusercontent.com/$owner/$repo/refs/heads/main/manifest.json"
                )
                for (candidate in candidates) {
                    val res = runCatching {
                        if (candidate.endsWith(".pb") || candidate.endsWith("index.min.json")) {
                            buildRepoResult(candidate, customName)
                        } else {
                            detectJsonEndpoint(candidate, customName)
                        }
                    }.getOrNull()
                    if (res != null) return@withContext res
                }
                error("Nenhum índice compatível (index.pb, index.min.json ou manifest.json) encontrado neste repositório GitHub.")
            }

            // 4. Generic URL: inspect response bytes / JSON cleanly
            runCatching { detectJsonEndpoint(url, customName) }
                .recoverCatching { buildRepoResult(url, customName) }
                .getOrElse {
                    error("Formato não suportado. Use uma URL de repositório (index.pb / index.min.json), pacote .jar, manifest.json ou lista JS.")
                }
        }

    private suspend fun buildRepoResult(indexUrl: String, customName: String?): DetectedUrlResult.SingleExtension {
        val summary = repoEngine.fetchAndParseIndex(rawUrl = indexUrl)
        if (summary.items.isEmpty()) {
            error("O repositório não contém extensões compatíveis.")
        }
        val kind = if (summary.isAnime) ExtensionKind.ANIKKU_REPO else ExtensionKind.MIHON_REPO
        val inferredName = customName?.takeIf { it.isNotBlank() }
            ?: summary.name?.takeIf { it.isNotBlank() }
            ?: inferRepoName(summary.resolvedIndexUrl, summary.isAnime)
        val urlHash = summary.resolvedIndexUrl.lowercase().hashCode().toUInt().toString(16)
        val idPrefix = if (summary.isAnime) "extrepo-anime" else "extrepo-manga"
        val typeWord = if (summary.isAnime) "Vídeo / Anime" else "Leitura / Mangá"
        return DetectedUrlResult.SingleExtension(
            entity = ExtensionEntity(
                id = "$idPrefix-$urlHash",
                kind = kind,
                name = inferredName,
                description = "${summary.items.size} fontes ($typeWord · in-app)",
                url = summary.resolvedIndexUrl,
                enabled = true
            ),
            label = "Repositório externo (${summary.items.size} fontes)"
        )
    }

    private suspend fun detectJsonEndpoint(url: String, customName: String?): DetectedUrlResult {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Tsumugi/1.0 (Android)")
            .build()
        val body = sourceDownloads.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("HTTP ${res.code} ao acessar URL.")
            res.body.string().trimStart()
        }
        val el = json.parseToJsonElement(body)

        if (el is JsonArray) {
            val isExtRepo = el.any { it is JsonObject && it["pkg"] != null && it["apk"] != null }
            if (isExtRepo) {
                return buildRepoResult(url, customName)
            }
            val providers = parseJsProviderArray(el, url)
            if (providers.isNotEmpty()) {
                return DetectedUrlResult.MultiExtensions(
                    entities = providers,
                    label = "Lista de provedores JS (${providers.size})"
                )
            }
            error("Array JSON vazio ou não reconhecido.")
        }

        if (el is JsonObject) {
            if (el["index_v2"] != null || el["indexV2"] != null || el["extensionList"] != null || el["meta"] != null) {
                return buildRepoResult(url, customName)
            }
            val nested = (el["providers"] as? JsonArray) ?: (el["scrapers"] as? JsonArray)
            if (nested != null) {
                val providers = parseJsProviderArray(nested, url)
                if (providers.isNotEmpty()) {
                    return DetectedUrlResult.MultiExtensions(
                        entities = providers,
                        label = "Lista de provedores JS (${providers.size})"
                    )
                }
            }
            val manifestId = el["id"]?.jsonPrimitive?.contentOrNull
            val manifestName = el["name"]?.jsonPrimitive?.contentOrNull
            if (manifestId != null && manifestName != null) {
                val urlHash = url.lowercase().hashCode().toUInt().toString(16)
                repoEngine.sourceIcons.save("stremio-$manifestId-$urlHash", url, (el["logo"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull ?: (el["icon"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull)
                return DetectedUrlResult.SingleExtension(
                    entity = ExtensionEntity(
                        id = "stremio-$manifestId-$urlHash",
                        kind = ExtensionKind.STREMIO,
                        name = customName?.takeIf { it.isNotBlank() } ?: manifestName,
                        description = el["description"]?.jsonPrimitive?.contentOrNull,
                        url = url,
                        version = el["version"]?.jsonPrimitive?.contentOrNull,
                        enabled = true
                    ),
                    label = "Addon de catálogo/stream"
                )
            }
        }

        error("Formato de fonte não reconhecido.")
    }

    private fun parseJsProviderArray(arr: JsonArray, manifestUrl: String): List<ExtensionEntity> {
        val baseDir = manifestUrl.substringBeforeLast("/") + "/"
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val rawUrl = obj["url"]?.jsonPrimitive?.contentOrNull
                ?: obj["file"]?.jsonPrimitive?.contentOrNull
                ?: obj["filename"]?.jsonPrimitive?.contentOrNull
                ?: return@mapNotNull null
            val resolved = if (rawUrl.startsWith("http")) rawUrl else baseDir + rawUrl.removePrefix("./").removePrefix("/")
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: name.lowercase().replace(Regex("[^a-z0-9]"), "-")
            val version = obj["version"]?.jsonPrimitive?.contentOrNull
            val desc = obj["description"]?.jsonPrimitive?.contentOrNull ?: "Provedor JS externo"
            val urlHash = resolved.lowercase().hashCode().toUInt().toString(16)
            repoEngine.sourceIcons.save("jsprov-$id-$urlHash", manifestUrl, (obj["logo"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull ?: (obj["icon"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull)
            ExtensionEntity(
                id = "jsprov-$id-$urlHash",
                kind = ExtensionKind.NUVIO_JS,
                name = name,
                description = desc,
                url = resolved,
                version = version,
                enabled = true
            )
        }
    }

    private fun inferRepoName(indexUrl: String, isAnime: Boolean): String {
        val ghParts = Regex("raw\\.githubusercontent\\.com/([^/]+)/([^/]+)/", RegexOption.IGNORE_CASE)
            .find(indexUrl)
        if (ghParts != null) {
            val (owner, repo) = ghParts.destructured
            return "$owner / $repo"
        }
        return if (isAnime) "Repositório de Vídeo (${hostName(indexUrl)})" else "Repositório de Leitura (${hostName(indexUrl)})"
    }

    private fun hostName(url: String): String =
        url.substringAfter("://").substringBefore("/").ifBlank { "fonte" }
}
