package com.tsumugi.app.ui.screens

import com.tsumugi.app.ui.theme.tsumugiSwitchColors
import com.tsumugi.app.ui.theme.TsumugiSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.tsumugi.app.platform.platformClearAllAppData
import com.tsumugi.app.platform.platformCopyToClipboard
import com.tsumugi.app.platform.platformDatabaseTransaction
import com.tsumugi.app.platform.platformOpenInputStream
import com.tsumugi.app.platform.platformReadLegalAsset
import com.tsumugi.app.platform.platformWriteOutputStream
import com.tsumugi.app.platform.rememberPlatformFileOpener
import com.tsumugi.app.platform.rememberPlatformFileSaver
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.MovieFilter
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.tsumugi.app.platform.LocalAppContext
import androidx.compose.ui.unit.dp
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.local.TsumugiBackupPayload
import com.tsumugi.app.data.model.AppLanguage
import com.tsumugi.app.data.model.AppThemePreset
import com.tsumugi.app.data.model.ExtensionKind
import com.tsumugi.app.data.model.MangaReadingMode
import com.tsumugi.app.data.model.ThemeMode
import com.tsumugi.app.data.workers.LibraryUpdateManager
import com.tsumugi.app.ui.components.TsumugiTextField
import com.tsumugi.app.ui.components.TsumugiTopBar
import com.tsumugi.app.ui.components.GroupedCard
import com.tsumugi.app.ui.components.GroupedDivider
import com.tsumugi.app.ui.components.GroupedRow
import com.tsumugi.app.ui.components.SectionHeader
import com.tsumugi.app.ui.components.SlidingSegmentedControl
import com.tsumugi.app.ui.theme.TsumugiRadius
import com.tsumugi.app.ui.theme.TsumugiType
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.LocalTsumugiStrings
import com.tsumugi.app.ui.theme.tsumugiPaletteFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: TsumugiContainer,
    onBack: (() -> Unit)? = null,
    onOpenExtensions: () -> Unit,
    onOpenDownloads: () -> Unit = {},
    onOpenExplorer: () -> Unit = {}
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val context = LocalAppContext.current
    val scope = rememberCoroutineScope()

    val settings by container.settingsStore.settings.collectAsState()
    val libraryOrNull by container.libraryState.collectAsState()
    val library = libraryOrNull.orEmpty()
    val progress by container.progressState.collectAsState()
    val extensionsOrNull by container.extensionsState.collectAsState()
    val extensions = extensionsOrNull.orEmpty()
    val enabledJarKeys by container.externalJarEngine.enabledKeys.collectAsState()
    val enabledRepoKeys by container.externalRepoEngine.enabledKeys.collectAsState()
    val availableRepoExts by container.externalRepoEngine.availableExtensions.collectAsState()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    val totalActiveSources = remember(enabledJarKeys, enabledRepoKeys, availableRepoExts, extensions, settings.hideNsfwExtensions) {
        val hideNsfw = settings.hideNsfwExtensions
        val jarCount = container.externalJarEngine.getEnabledSources()
            .count { !hideNsfw || it.contentType != org.koitharu.kotatsu.parsers.model.ContentType.HENTAI }
        val repoCount = container.externalRepoEngine.getEnabledMangaExtensions(hideNsfw).size +
            container.externalRepoEngine.getEnabledAnimeExtensions(hideNsfw).size
        val addonCount = extensions.count {
            it.enabled && (it.kind == ExtensionKind.STREMIO || it.kind == ExtensionKind.NUVIO_JS)
        }
        jarCount + repoCount + addonCount
    }

    var backupMode by remember { mutableStateOf<String?>(null) }
    var backupJson by remember { mutableStateOf("") }
    var backupError by remember { mutableStateOf<String?>(null) }
    var backupStatus by remember { mutableStateOf<String?>(null) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var confirmErase by remember { mutableStateOf(false) }
    var showLegalSheet by remember { mutableStateOf(false) }
    val json = remember { Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true } }

    val defaultBackupName = remember {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        "tsumugi-backup-$stamp.json"
    }
    val saveBackupFile = rememberPlatformFileSaver(
        defaultFileName = defaultBackupName,
        mimeType = "application/json"
    ) { targetPath ->
        if (targetPath == null) return@rememberPlatformFileSaver
        val content = backupJson
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    platformWriteOutputStream(context, targetPath)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Não foi possível gravar o arquivo.")
                }
            }.onSuccess {
                backupError = null
                backupStatus = s.backupFileSaved
            }.onFailure {
                backupStatus = null
                backupError = it.message ?: "Erro ao salvar arquivo."
            }
        }
    }

    val openBackupFile = rememberPlatformFileOpener(
        mimeTypes = arrayOf("application/json", "text/plain", "*/*"),
        extensions = listOf("json")
    ) { pickedPath ->
        if (pickedPath == null) return@rememberPlatformFileOpener
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    platformOpenInputStream(context, pickedPath)?.use { input ->
                        val bytes = input.readBytes()
                        require(bytes.size <= 15 * 1024 * 1024) { "Arquivo muito grande." }
                        bytes.toString(Charsets.UTF_8)
                    } ?: error("Não foi possível abrir o arquivo.")
                }
            }.onSuccess { text ->
                backupJson = text
                backupError = null
                backupStatus = s.backupFileLoaded
            }.onFailure {
                backupStatus = null
                backupError = it.message ?: "Erro ao ler arquivo."
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        if (onBack != null) {
            TsumugiTopBar(
                title = s.settingsTitle,
                onBack = onBack
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .then(if (onBack == null) Modifier.statusBarsPadding() else Modifier),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = if (onBack == null) 16.dp else 8.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            if (onBack == null) {
                item {
                    Text(text = s.settingsTitle, style = TsumugiType.largeTitle, color = palette.label)
                }
            }

        item(key = "desktop-server") { LocalServerSettings.current?.invoke() }

        // Sources & Extensions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = s.secSources, grouped = true)
                GroupedCard {
                    GroupedRow(
                        title = s.rowSourcesTitle,
                        icon = Icons.Outlined.Extension,
                        value = "$totalActiveSources ${s.activeCount}",
                        showChevron = true,
                        onClick = onOpenExtensions
                    )
                    GroupedDivider()
                    GroupedRow(
                        title = s.rowExploreTitle,
                        icon = Icons.Outlined.Explore,
                        showChevron = true,
                        onClick = onOpenExplorer
                    )
                    GroupedDivider()
                    GroupedRow(
                        title = s.rowDownloadsTitle,
                        icon = Icons.Outlined.DownloadForOffline,
                        showChevron = true,
                        onClick = onOpenDownloads
                    )
                }
            }
        }

        // Discovery & Home recommendations
        item {
            val switchColors = tsumugiSwitchColors()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = s.secDiscovery, grouped = true)
                GroupedCard {
                    GroupedRow(
                        title = s.rowRecTitle,
                        subtitle = s.rowRecSub,
                        trailing = {
                            Switch(
                                checked = settings.discoverRecommended,
                                onCheckedChange = { v ->
                                    container.settingsStore.update { it.copy(discoverRecommended = v) }
                                    container.catalogRepo.clearShelfCache()
                                },
                                colors = switchColors
                            )
                        }
                    )
                    GroupedDivider()
                    GroupedRow(
                        title = s.rowCinemetaTitle,
                        subtitle = s.rowCinemetaSub,
                        trailing = {
                            Switch(
                                checked = settings.discoverCinemeta,
                                onCheckedChange = { v ->
                                    container.settingsStore.update { it.copy(discoverCinemeta = v) }
                                    container.catalogRepo.clearShelfCache()
                                },
                                colors = switchColors
                            )
                        }
                    )
                    GroupedDivider()
                    GroupedRow(
                        title = s.rowAniListTitle,
                        subtitle = s.rowAniListSub,
                        trailing = {
                            Switch(
                                checked = settings.discoverAniList,
                                onCheckedChange = { v ->
                                    container.settingsStore.update { it.copy(discoverAniList = v) }
                                    container.catalogRepo.clearShelfCache()
                                },
                                colors = switchColors
                            )
                        }
                    )
                    GroupedDivider()
                    GroupedRow(
                        title = s.rowMalTitle,
                        subtitle = s.rowMalSub,
                        trailing = {
                            Switch(
                                checked = settings.discoverMal,
                                onCheckedChange = { v ->
                                    container.settingsStore.update { it.copy(discoverMal = v) }
                                    container.catalogRepo.clearShelfCache()
                                },
                                colors = switchColors
                            )
                        }
                    )
                    GroupedDivider()
                    GroupedRow(
                        title = s.rowAddonCatalogsTitle,
                        subtitle = s.rowAddonCatalogsSub,
                        trailing = {
                            Switch(
                                checked = settings.discoverStremioCatalogs,
                                onCheckedChange = { v ->
                                    container.settingsStore.update { it.copy(discoverStremioCatalogs = v) }
                                    container.catalogRepo.clearShelfCache()
                                },
                                colors = switchColors
                            )
                        }
                    )
                }
            }
        }

        // Background library updates
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = s.secUpdates, grouped = true)
                GroupedCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = s.checkNewUnitsLabel,
                            style = TsumugiType.subheadMedium,
                            color = palette.labelSecondary
                        )
                        SettingsChoices(
                            options = listOf(0 to s.manualLabel, 6 to "6h", 12 to "12h", 24 to "24h"),
                            selected = settings.libraryUpdateIntervalHours,
                            onSelect = { hours ->
                                container.settingsStore.update { it.copy(libraryUpdateIntervalHours = hours) }
                                LibraryUpdateManager.schedulePeriodic(context, hours, settings.libraryUpdateWifiOnly)
                            }
                        )
                    }
                    GroupedDivider()
                    GroupedRow(
                        title = s.wifiOnlyTitle,
                        subtitle = s.wifiOnlySub,
                        trailing = {
                            Switch(
                                checked = settings.libraryUpdateWifiOnly,
                                onCheckedChange = { wifi ->
                                    container.settingsStore.update { it.copy(libraryUpdateWifiOnly = wifi) }
                                    LibraryUpdateManager.schedulePeriodic(context, settings.libraryUpdateIntervalHours, wifi)
                                },
                                colors = tsumugiSwitchColors()
                            )
                        }
                    )
                }
            }
        }

        // Appearance & Language
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = s.secAppearance, grouped = true)
                GroupedCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsChoices(
                            options = ThemeMode.entries.map { it to s.label(it) },
                            selected = settings.themeMode,
                            onSelect = { m -> container.settingsStore.update { it.copy(themeMode = m) } }
                        )
                    }
                    GroupedDivider()
                    GroupedRow(
                        title = s.themeStyleTitle,
                        icon = Icons.Outlined.Palette,
                        value = settings.themePreset.displayName,
                        showChevron = true,
                        onClick = { showThemeSheet = true }
                    )
                    GroupedDivider()
                    GroupedRow(
                        title = s.languageTitle,
                        icon = Icons.Outlined.Language,
                        value = if (settings.appLanguage == AppLanguage.SYSTEM) s.systemDefault else settings.appLanguage.nativeName,
                        showChevron = true,
                        onClick = { showLanguageSheet = true }
                    )
                }
            }
        }

        // Readers & Player
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = s.secPlayback, grouped = true)
                GroupedCard {
                    GroupedRow(
                        title = s.externalPlayerTitle,
                        subtitle = s.externalPlayerSub,
                        trailing = {
                            Switch(
                                checked = settings.preferExternalVideoPlayer,
                                onCheckedChange = { v ->
                                    container.settingsStore.update { it.copy(preferExternalVideoPlayer = v) }
                                },
                                colors = tsumugiSwitchColors()
                            )
                        }
                    )
                    GroupedDivider()
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = s.mangaReadingLabel,
                            style = TsumugiType.subheadMedium,
                            color = palette.labelSecondary
                        )
                        SettingsChoices(
                            options = MangaReadingMode.entries.map { it to s.label(it) },
                            selected = settings.defaultMangaMode,
                            onSelect = { m -> container.settingsStore.update { it.copy(defaultMangaMode = m) } },
                            compact = true
                        )
                    }
                }
            }
        }

        // Local Data
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = s.secLocalData, grouped = true)
                GroupedCard {
                    GroupedRow(title = s.localDbLabel, value = "Room SQLite")
                    GroupedDivider()
                    GroupedRow(title = s.navLibrary, value = library.size.toString())
                    GroupedDivider()
                    GroupedRow(title = s.navRecents, value = progress.size.toString())
                }
            }
        }

        item { LibraryTools(container, extensions) }

        // Backup
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = s.secBackup, grouped = true)
                GroupedCard {
                    GroupedRow(
                        title = s.exportJson,
                        icon = Icons.Outlined.Download,
                        showChevron = true,
                        onClick = {
                            scope.launch {
                                val payload = TsumugiBackupPayload(
                                    library = container.database.libraryDao().getAll(),
                                    progress = container.database.progressDao().getAll(),
                                    extensions = container.database.extensionDao().getAll(),
                                    settings = settings,
                                    categories = container.database.categoryDao().getAll(),
                                    libraryCategories = container.database.categoryDao().getLinks(),
                                    history = container.database.historyDao().getAll(),
                                    unitStates = container.database.unitStateDao().getAll(),
                                    enabledRepoKeys = container.externalRepoEngine.enabledKeys.value,
                                    enabledJarKeys = container.externalJarEngine.enabledKeys.value
                                )
                                backupJson = json.encodeToString(payload)
                                backupError = null
                                backupStatus = null
                                backupMode = "export"
                            }
                        }
                    )
                    GroupedDivider()
                    GroupedRow(
                        title = s.importJson,
                        icon = Icons.Outlined.Upload,
                        showChevron = true,
                        onClick = {
                            backupJson = ""
                            backupError = null
                            backupStatus = null
                            backupMode = "import"
                        }
                    )
                    GroupedDivider()
                    GroupedRow(
                        title = s.clearAllData,
                        icon = Icons.Outlined.DeleteOutline,
                        destructive = true,
                        onClick = { confirmErase = true }
                    )
                }
            }
        }

        // Legal, Disclaimer & Open-Source Licenses
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = s.about, grouped = true)
                GroupedCard {
                    GroupedRow(
                        title = s.licenses,
                        value = "GPLv3",
                        icon = Icons.Outlined.Info,
                        showChevron = true,
                        onClick = { showLegalSheet = true }
                    )
                }
            }
        }
        }
    }

    if (confirmErase) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmErase = false },
            title = { Text(s.clearAllData) },
            text = { Text(s.eraseNotice) },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmErase = false }) { Text(s.cancel) }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmErase = false
                    platformClearAllAppData(context, container)
                }) { Text(s.deleteLabel, color = palette.destructive) }
            }
        )
    }

    if (showLegalSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLegalSheet = false },
            containerColor = palette.surface,
            contentColor = palette.label
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = TsumugiSpacing.sheet, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(s.licenses, style = TsumugiType.headline, color = palette.label)
                Text(s.sourceNotice, style = TsumugiType.caption, color = palette.labelSecondary)
                var document by remember { mutableStateOf<String?>(null) }
                val docs = listOf(s.privacyDoc + " (PT-BR)" to "DISCLAIMER.md", s.creditsDoc + " (PT-BR)" to "NOTICE.md",
                    "GNU GPL v3" to "LICENSE", s.dependenciesDoc to "dependencies.txt")
                docs.forEach { (label, file) ->
                    GroupedRow(title = label, showChevron = document != file, onClick = {
                        document = if (document == file) null else file
                    })
                }
                document?.let { file ->
                    val chunks by androidx.compose.runtime.produceState<List<String>>(emptyList(), file) {
                        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            (platformReadLegalAsset(context, file) ?: "Documento não disponível nesta compilação.")
                                .lines()
                                .chunked(35)
                                .map { it.joinToString("\n") }
                        }
                    }
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Column {
                            chunks.forEach { Text(it, style = TsumugiType.caption, color = palette.labelSecondary) }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (backupMode != null) {
        ModalBottomSheet(
            onDismissRequest = { backupMode = null; backupJson = ""; backupStatus = null; backupError = null },
            containerColor = palette.surface,
            contentColor = palette.label
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = TsumugiSpacing.sheet, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (backupMode == "export") s.exportJson else s.importJson,
                    style = TsumugiType.headline,
                    color = palette.label
                )
                Text(s.backupNotice, style = TsumugiType.caption, color = palette.labelSecondary)
                TsumugiTextField(
                    value = backupJson,
                    onValueChange = { if (backupMode == "import") backupJson = it },
                    placeholder = if (s.code == "pt") "Cole aqui o JSON exportado..." else "Paste exported JSON here...",
                    singleLine = false,
                    minHeight = 190.dp
                )
                if (!backupStatus.isNullOrBlank()) {
                    Text(backupStatus!!, style = TsumugiType.caption, color = palette.accent)
                }
                if (!backupError.isNullOrBlank()) {
                    Text(backupError!!, style = TsumugiType.caption, color = palette.destructive)
                }
                if (backupMode == "export") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(palette.accent)
                                .clickable {
                                    saveBackupFile()
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, tint = palette.accentText, modifier = Modifier.size(18.dp))
                            Text(s.saveBackupFile, style = TsumugiType.subheadMedium, color = palette.accentText)
                        }
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.surfaceElevated)
                                .border(1.dp, palette.separator, CircleShape)
                                .clickable {
                                    platformCopyToClipboard(context, "Tsumugi backup JSON", backupJson)
                                    backupError = null
                                    backupStatus = s.backupCopied
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = palette.label, modifier = Modifier.size(18.dp))
                            Text(s.copyBackupJson, style = TsumugiType.subheadMedium, color = palette.label)
                        }
                    }
                }
                if (backupMode == "import") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(palette.surfaceElevated)
                            .border(1.dp, palette.separator, CircleShape)
                            .clickable {
                                openBackupFile()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Upload, contentDescription = null, tint = palette.label, modifier = Modifier.size(18.dp))
                        Text(s.openBackupFile, style = TsumugiType.subheadMedium, color = palette.label)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(palette.accent)
                            .clickable {
                                scope.launch {
                                    runCatching {
                                        val parsed = json.decodeFromString<TsumugiBackupPayload>(backupJson)
                                        require(parsed.schemaVersion in 1..TsumugiBackupPayload.CURRENT_SCHEMA_VERSION)
                                        val safeExtensions = parsed.extensions.filter { ext ->
                                            runCatching { com.tsumugi.app.data.extensions.requireSecureSource(ext.url) }.isSuccess
                                        }
                                        platformDatabaseTransaction(container.database) {
                                            container.database.libraryDao().clearAll()
                                            container.database.progressDao().clearAll()
                                            container.database.extensionDao().clearAll()
                                            parsed.library.forEach { container.database.libraryDao().upsert(it) }
                                            parsed.progress.forEach { container.database.progressDao().upsert(it) }
                                            safeExtensions.forEach { container.database.extensionDao().upsert(it) }
                                            parsed.categories.forEach { container.database.categoryDao().upsert(it) }
                                            container.database.categoryDao().insertLinks(parsed.libraryCategories)
                                            parsed.history.forEach { container.database.historyDao().upsert(it) }
                                            container.database.unitStateDao().upsertAll(parsed.unitStates)
                                        }
                                        if (parsed.enabledRepoKeys.isNotEmpty()) {
                                            container.externalRepoEngine.restoreEnabledKeys(parsed.enabledRepoKeys)
                                        }
                                        if (parsed.enabledJarKeys.isNotEmpty()) {
                                            container.externalJarEngine.restoreEnabledKeys(parsed.enabledJarKeys)
                                        }
                                        container.settingsStore.update { parsed.settings }
                                        container.catalogRepo.clearShelfCache()
                                        container.reloadExternalSources(safeExtensions)
                                        backupJson = ""
                                        backupStatus = null
                                        backupMode = null
                                    }.onFailure {
                                        backupStatus = null
                                        backupError = it.message ?: "JSON inválido."
                                    }
                                }
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(s.restoreBackup, style = TsumugiType.subheadMedium, color = palette.accentText)
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    // HyDE-style 2-Column Visual Theme Gallery Sheet
    if (showThemeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showThemeSheet = false },
            containerColor = palette.surface,
            contentColor = palette.label
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = TsumugiSpacing.sheet, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(s.themeStyleTitle, style = TsumugiType.headline, color = palette.label)
                    Text(s.themeStyleSub, style = TsumugiType.caption, color = palette.labelSecondary)
                }
                SettingsChoices(
                    options = ThemeMode.entries.map { it to s.label(it) },
                    selected = settings.themeMode,
                    onSelect = { m -> container.settingsStore.update { it.copy(themeMode = m) } }
                )
                AppThemePreset.entries.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { preset ->
                            HydeThemeMiniCard(
                                preset = preset,
                                isDark = palette.isDark,
                                selected = settings.themePreset == preset,
                                onClick = {
                                    container.settingsStore.update { it.copy(themePreset = preset) }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    // 7-Language App Picker Sheet (instant live switch, zero restart!)
    if (showLanguageSheet) {
        ModalBottomSheet(
            sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
            onDismissRequest = { showLanguageSheet = false },
            containerColor = palette.surface,
            contentColor = palette.label
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = TsumugiSpacing.sheet, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(s.languageTitle, style = TsumugiType.headline, color = palette.label)
                AppLanguage.entries.forEach { lang ->
                    val selected = settings.appLanguage == lang
                    val displayName = if (lang == AppLanguage.SYSTEM) s.systemDefault else lang.nativeName
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(TsumugiRadius.md))
                            .background(if (selected) palette.accentSoft else palette.fill)
                            .border(
                                1.dp,
                                if (selected) palette.accent.copy(alpha = 0.5f) else palette.border,
                                RoundedCornerShape(TsumugiRadius.md)
                            )
                            .clickable {
                                container.settingsStore.update { it.copy(appLanguage = lang) }
                                container.catalogRepo.clearShelfCache()
                                showLanguageSheet = false
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = displayName,
                            style = TsumugiType.bodyMedium,
                            color = if (selected) palette.accent else palette.label
                        )
                        if (selected) {
                            Icon(Icons.Outlined.Check, null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun HydeThemeMiniCard(
    preset: AppThemePreset,
    isDark: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preview = tsumugiPaletteFor(preset = preset, dark = isDark)
    val cardShape = RoundedCornerShape(18.dp)
    val innerShape = RoundedCornerShape(10.dp)

    Column(
        modifier = modifier
            .clip(cardShape)
            .background(preview.bg)
            .then(
                if (selected) Modifier.border(2.dp, preview.accent, cardShape)
                else Modifier.border(1.dp, preview.borderStrong, cardShape)
            )
            .clickable { onClick() }
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Mini Forma 2 Bento preview inside the card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(innerShape)
                .background(preview.surface)
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(preview.accent))
                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(preview.label))
                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(preview.labelSecondary))
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(preview.accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = preview.accentText,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
            // Mini progress bar + elevated pill bar
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(preview.accent)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(preview.resumeBarBg)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(preview.resumeBarMuted)
                )
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(preview.accent)
                )
            }
        }

        Text(preset.displayName, style = TsumugiType.caption, color = preview.label)
    }
}

@Composable
internal fun <T> SettingsChoices(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    compact: Boolean = false
) {
    val palette = LocalTsumugiPalette.current
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val style = if (compact) TsumugiType.caption else TsumugiType.subheadMedium
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val widest = options.maxOf { measure.measure(it.second, style, softWrap = false).size.width }
        val slot = with(androidx.compose.ui.platform.LocalDensity.current) { widest.toDp() + 20.dp }
        if (slot * options.size <= maxWidth && with(androidx.compose.ui.platform.LocalDensity.current) { fontScale } <= 1.15f) {
            SlidingSegmentedControl(options, selected, onSelect, compact = compact, onSurface = true)
        } else {
            val columns = if (options.size == 4 && slot * 2 <= maxWidth) 2 else 1
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                options.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { (key, label) ->
                            val active = key == selected
                            Box(Modifier.weight(1f).heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) palette.accentSoft else palette.fill)
                                .selectable(active, role = androidx.compose.ui.semantics.Role.RadioButton) { onSelect(key) }
                                .padding(horizontal = 8.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                                Text(label, style = style, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    color = if (active) palette.accent else palette.labelSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}
