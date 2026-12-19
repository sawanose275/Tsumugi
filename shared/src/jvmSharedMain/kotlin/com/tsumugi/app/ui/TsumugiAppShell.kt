package com.tsumugi.app.ui

import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.data.model.MediaType
import com.tsumugi.app.platform.LocalAppContext
import com.tsumugi.app.platform.PlatformVideoPlayerScreen
import com.tsumugi.app.ui.screens.CatalogExplorerScreen
import com.tsumugi.app.ui.screens.CategoryBrowseScreen
import com.tsumugi.app.ui.screens.DetailsScreen
import com.tsumugi.app.ui.screens.DownloadsScreen
import com.tsumugi.app.ui.screens.ExtensionsScreen
import com.tsumugi.app.ui.screens.HistoryScreen
import com.tsumugi.app.ui.screens.HomeScreen
import com.tsumugi.app.ui.screens.LibraryScreen
import com.tsumugi.app.ui.screens.MangaReaderScreen
import com.tsumugi.app.ui.screens.SearchScreen
import com.tsumugi.app.ui.screens.SettingsScreen
import com.tsumugi.app.ui.screens.AboutScreen
import com.tsumugi.app.ui.screens.UpdatesScreen
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.LocalTsumugiStrings
import com.tsumugi.app.ui.theme.TsumugiMotion
import com.tsumugi.app.ui.theme.TsumugiType
import kotlinx.coroutines.channels.ReceiveChannel

private val DockHeight = 60.dp
private val DockInset = 10.dp
private val PRIMARY_ROUTES = setOf("archive", "updates", "history", "discover")
private val PRIMARY_ORDER = mapOf("archive" to 0, "updates" to 1, "history" to 2, "discover" to 3)

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun TsumugiAppShell(
    container: TsumugiContainer,
    installs: ReceiveChannel<String>? = null,
    onRouteChanged: ((route: String?, immersive: Boolean) -> Unit)? = null
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val haptics = LocalHapticFeedback.current
    val navController = rememberNavController()
    val linkError by rememberUpdatedState(s.invalidLink)
    val appContext = LocalAppContext.current

    if (installs != null) {
        LaunchedEffect(navController, installs) {
            for (raw in installs) {
                if (raw.isBlank()) {
                    android.widget.Toast.makeText(appContext, linkError, android.widget.Toast.LENGTH_SHORT).show()
                    continue
                }
                if (navController.currentDestination?.route != "extensions") navController.navigate("extensions")
                navController.currentBackStackEntry?.savedStateHandle?.set("installLink", raw)
            }
        }
    }

    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val immersive = currentRoute == "reader/manga" || currentRoute == "player/video"

    LaunchedEffect(currentRoute, immersive) {
        onRouteChanged?.invoke(currentRoute, immersive)
    }

    val showPrimaryChrome = currentRoute in PRIMARY_ROUTES
    val updatesList by container.updatesState.collectAsState()
    val unseenUpdatesCount = remember(updatesList) { updatesList.count { !it.seen } }

    fun navigateTab(route: String) {
        if (currentRoute == route) return
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openDetails(type: MediaType, id: String) {
        val encId = Base64.encodeToString(id.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP)
        navController.navigate("details/${type.name}/$encId")
    }


    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .then(
                if (showPrimaryChrome) Modifier.background(
                    Brush.verticalGradient(
                        colors = listOf(
                            palette.accent.copy(alpha = if (palette.isDark) 0.13f else 0.09f),
                            Color.Transparent
                        ),
                        endY = with(LocalDensity.current) { 260.dp.toPx() }
                    )
                ) else Modifier
            )
            .then(
                if (immersive) Modifier
                else Modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            )
    ) {
        val useSidebar = maxWidth >= 840.dp && !immersive

        Row(modifier = Modifier.fillMaxSize()) {
            if (useSidebar) {
                WideNavigationSidebar(
                    currentRoute = currentRoute ?: "archive",
                    unseenUpdatesCount = unseenUpdatesCount,
                    onSelectTab = { navigateTab(it) },
                    onNavigate = { route ->
                        if (currentRoute != route) navController.navigate(route) { launchSingleTop = true }
                    }
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                NavHost(
                    navController = navController,
                    startDestination = "archive",
                    enterTransition = {
                        val fromIdx = PRIMARY_ORDER[initialState.destination.route]
                        val toIdx = PRIMARY_ORDER[targetState.destination.route]
                        if (fromIdx != null && toIdx != null && fromIdx != toIdx) {
                            TsumugiMotion.navTabEnter(forward = toIdx > fromIdx)
                        } else {
                            TsumugiMotion.navPushEnter()
                        }
                    },
                    exitTransition = {
                        val fromIdx = PRIMARY_ORDER[initialState.destination.route]
                        val toIdx = PRIMARY_ORDER[targetState.destination.route]
                        if (fromIdx != null && toIdx != null && fromIdx != toIdx) {
                            TsumugiMotion.navTabExit(forward = toIdx > fromIdx)
                        } else {
                            TsumugiMotion.navPushExit()
                        }
                    },
                    popEnterTransition = {
                        val fromIdx = PRIMARY_ORDER[initialState.destination.route]
                        val toIdx = PRIMARY_ORDER[targetState.destination.route]
                        if (fromIdx != null && toIdx != null && fromIdx != toIdx) {
                            TsumugiMotion.navTabEnter(forward = toIdx > fromIdx)
                        } else {
                            TsumugiMotion.navPopEnter()
                        }
                    },
                    popExitTransition = {
                        val fromIdx = PRIMARY_ORDER[initialState.destination.route]
                        val toIdx = PRIMARY_ORDER[targetState.destination.route]
                        if (fromIdx != null && toIdx != null && fromIdx != toIdx) {
                            TsumugiMotion.navTabExit(forward = toIdx > fromIdx)
                        } else {
                            TsumugiMotion.navPopExit()
                        }
                    },
                    modifier = Modifier.fillMaxSize().clipToBounds()
                ) {
                    composable("archive") {
                        LibraryScreen(
                            container = container,
                            onOpenDetails = ::openDetails,
                            onOpenMangaReader = { navController.navigate("reader/manga") },
                            onOpenDownloads = { navController.navigate("downloads") },
                            onOpenExplorer = { navController.navigate("explorer") },
                            onOpenSearch = { navController.navigate("search") },
                            onOpenSettings = { navController.navigate("settings") }
                        )
                    }
                    composable("updates") {
                        UpdatesScreen(
                            container = container,
                            onOpenSettings = { navController.navigate("settings") },
                            onOpenDetails = ::openDetails
                        )
                    }
                    composable("history") {
                        HistoryScreen(
                            container = container,
                            onOpenDiscover = { navigateTab("discover") },
                            onOpenSettings = { navController.navigate("settings") },
                            onOpenDetails = ::openDetails,
                            onResumeItem = { type, id ->
                                openDetails(type, id)
                                navController.currentBackStackEntry?.savedStateHandle?.set("homeAction", "resume")
                            }
                        )
                    }
                    composable("discover") {
                        HomeScreen(
                            container = container,
                            onOpenSearch = { navController.navigate("search") },
                            onOpenSettings = { navController.navigate("settings") },
                            onOpenExplorer = { navController.navigate("explorer") },
                            onOpenRecents = { navigateTab("history") },
                            onOpenDetails = ::openDetails,
                            onOpenCategory = { browseKey, title ->
                                val encKey = Base64.encodeToString(browseKey.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP)
                                val encTitle = Base64.encodeToString(title.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP)
                                navController.navigate("category/$encKey/$encTitle")
                            }
                        )
                    }
                    composable(
                        route = "category/{browseKey}/{title}",
                        arguments = listOf(
                            navArgument("browseKey") { type = NavType.StringType },
                            navArgument("title") { type = NavType.StringType }
                        )
                    ) { entry ->
                        val rawKey = entry.savedStateHandle.get<String>("browseKey").orEmpty()
                        val rawTitle = entry.savedStateHandle.get<String>("title").orEmpty()
                        val decodedKey = runCatching { String(Base64.decode(rawKey, Base64.URL_SAFE), Charsets.UTF_8) }.getOrDefault(rawKey)
                        val decodedTitle = runCatching { String(Base64.decode(rawTitle, Base64.URL_SAFE), Charsets.UTF_8) }.getOrDefault(rawTitle)
                        CategoryBrowseScreen(
                            container = container,
                            browseKey = decodedKey,
                            title = decodedTitle,
                            onBack = { navController.popBackStack() },
                            onOpenDetails = ::openDetails
                        )
                    }
                    composable("settings") {
                        SettingsScreen(
                            container = container,
                            onOpenAbout = { navController.navigate("about") },
                            onBack = { navController.popBackStack() },
                            onOpenExtensions = { navController.navigate("extensions") },
                            onOpenDownloads = { navController.navigate("downloads") },
                            onOpenExplorer = { navController.navigate("explorer") }
                        )
                    }
                    composable("about") {
                        AboutScreen(onBack = { navController.popBackStack() })
                    }
                    composable("search") {
                        SearchScreen(
                            container = container,
                            onBack = { navController.popBackStack() },
                            onOpenDetails = ::openDetails
                        )
                    }
                    composable("extensions") { entry ->
                        val link by remember(entry) { entry.savedStateHandle.getStateFlow<String?>("installLink", null) }.collectAsState()
                        ExtensionsScreen(
                            installLink = link,
                            clearLink = { entry.savedStateHandle.set<String?>("installLink", null) },
                            container = container,
                            onBack = { navController.popBackStack() },
                            onOpenExplorer = { extId ->
                                if (extId.isNullOrBlank()) {
                                    navController.navigate("explorer")
                                } else {
                                    val enc = Base64.encodeToString(extId.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP)
                                    navController.navigate("explorer/$enc")
                                }
                            }
                        )
                    }
                    composable("downloads") {
                        DownloadsScreen(
                            container = container,
                            onBack = { navController.popBackStack() },
                            onOpenDetails = ::openDetails
                        )
                    }
                    composable("explorer") {
                        CatalogExplorerScreen(
                            container = container,
                            initialExtensionId = null,
                            onBack = { navController.popBackStack() },
                            onOpenExtensions = { navController.navigate("extensions") },
                            onOpenDetails = ::openDetails
                        )
                    }
                    composable(
                        route = "explorer/{extId}",
                        arguments = listOf(navArgument("extId") { type = NavType.StringType })
                    ) { entry ->
                        val raw = entry.savedStateHandle.get<String>("extId").orEmpty()
                        val decoded = runCatching { String(Base64.decode(raw, Base64.URL_SAFE), Charsets.UTF_8) }.getOrDefault(raw)
                        CatalogExplorerScreen(
                            container = container,
                            initialExtensionId = decoded,
                            onBack = { navController.popBackStack() },
                            onOpenExtensions = { navController.navigate("extensions") },
                            onOpenDetails = ::openDetails
                        )
                    }
                    composable(
                        route = "details/{type}/{id}",
                        arguments = listOf(
                            navArgument("type") { type = NavType.StringType },
                            navArgument("id") { type = NavType.StringType }
                        )
                    ) { entry ->
                        val typeName = entry.savedStateHandle.get<String>("type") ?: MediaType.VIDEO.name
                        val rawId = entry.savedStateHandle.get<String>("id").orEmpty()
                        val decodedId = runCatching { String(Base64.decode(rawId, Base64.URL_SAFE), Charsets.UTF_8) }.getOrDefault(rawId)
                        val mediaType = runCatching { MediaType.valueOf(typeName) }.getOrDefault(MediaType.VIDEO)
                        DetailsScreen(
                            container = container,
                            mediaType = mediaType,
                            mediaId = decodedId,
                            homeAction = entry.savedStateHandle.get<String>("homeAction"),
                            onBack = { navController.popBackStack() },
                            onOpenExtensions = { navController.navigate("extensions") },
                            onOpenVideoPlayer = { navController.navigate("player/video") },
                            onOpenMangaReader = { navController.navigate("reader/manga") },
                            onOpenDetails = ::openDetails
                        )
                    }
                    composable("player/video") {
                        PlatformVideoPlayerScreen(
                            container = container,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable("reader/manga") {
                        MangaReaderScreen(
                            container = container,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }

                // Bottom floating dock only when compact width (phone)
                androidx.compose.animation.AnimatedVisibility(
                    visible = showPrimaryChrome && !useSidebar,
                    enter = TsumugiMotion.DockEnter,
                    exit = TsumugiMotion.DockExit,
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.42f to palette.bg.copy(alpha = 0.86f),
                                    1.0f to palette.bg
                                )
                            )
                            .padding(top = 18.dp, start = 14.dp, end = 14.dp, bottom = DockInset),
                        contentAlignment = Alignment.Center
                    ) {
                        ErgonomicDockCapsule(
                            currentRoute = currentRoute ?: "archive",
                            unseenUpdatesCount = unseenUpdatesCount,
                            onSelect = { route ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                navigateTab(route)
                            }
                        )
                    }
                }
            }
        }
    }
}

private data class DockTabSpec(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val showDot: Boolean = false
)

@Composable
private fun WideNavigationSidebar(
    currentRoute: String,
    unseenUpdatesCount: Int,
    onSelectTab: (String) -> Unit,
    onNavigate: (String) -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val primaryTabs = remember(s, unseenUpdatesCount) {
        listOf(
            DockTabSpec("archive", s.navArchive, Icons.Filled.CollectionsBookmark, Icons.Outlined.CollectionsBookmark),
            DockTabSpec("updates", s.updates, Icons.Filled.NewReleases, Icons.Outlined.NewReleases, showDot = unseenUpdatesCount > 0),
            DockTabSpec("history", s.history, Icons.Filled.History, Icons.Outlined.History),
            DockTabSpec("discover", s.navDiscover, Icons.Filled.Explore, Icons.Outlined.Explore)
        )
    }

    Row(modifier = Modifier.fillMaxHeight()) {
        Column(
            modifier = Modifier
                .width(224.dp)
                .fillMaxHeight()
                .background(palette.surface)
                .padding(horizontal = 12.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Text("T", color = palette.accentText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Column {
                    Text("Tsumugi", style = TsumugiType.headline, color = palette.label)
                    Text("Android", style = TsumugiType.micro, color = palette.labelSecondary)
                }
            }

            Spacer(Modifier.height(10.dp))

            primaryTabs.forEach { tab ->
                val selected = currentRoute == tab.route
                SidebarItem(
                    label = tab.label,
                    icon = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    selected = selected,
                    badgeCount = if (tab.route == "updates") unseenUpdatesCount else 0,
                    onClick = { onSelectTab(tab.route) }
                )
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = palette.separator, modifier = Modifier.padding(horizontal = 8.dp))
            Spacer(Modifier.height(10.dp))

            SidebarItem(label = s.search, icon = Icons.Outlined.Search, selected = currentRoute == "search", onClick = { onNavigate("search") })
            SidebarItem(label = s.explore, icon = Icons.Outlined.Public, selected = currentRoute.startsWith("explorer"), onClick = { onNavigate("explorer") })
            SidebarItem(label = s.downloadsTitle, icon = Icons.Outlined.Download, selected = currentRoute == "downloads", onClick = { onNavigate("downloads") })
            SidebarItem(label = s.sources, icon = Icons.Outlined.Extension, selected = currentRoute == "extensions", onClick = { onNavigate("extensions") })

            Spacer(Modifier.weight(1f))
            SidebarItem(label = s.settingsTitle, icon = Icons.Outlined.Settings, selected = currentRoute == "settings", onClick = { onNavigate("settings") })
        }
        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.separator))
    }
}

@Composable
private fun SidebarItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val bg = if (selected) palette.accent.copy(alpha = 0.16f) else Color.Transparent
    val ink = if (selected) palette.accent else palette.labelSecondary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            style = TsumugiType.subheadMedium.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = if (selected) palette.label else palette.labelSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(palette.accent)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                    style = TsumugiType.micro,
                    color = palette.accentText
                )
            }
        }
    }
}

@Composable
private fun ErgonomicDockCapsule(
    currentRoute: String,
    unseenUpdatesCount: Int,
    onSelect: (String) -> Unit
) {
    val palette = LocalTsumugiPalette.current
    val s = LocalTsumugiStrings.current
    val tabs = remember(s, unseenUpdatesCount) {
        listOf(
            DockTabSpec("archive", s.navArchive, Icons.Filled.CollectionsBookmark, Icons.Outlined.CollectionsBookmark),
            DockTabSpec("updates", s.updates, Icons.Filled.NewReleases, Icons.Outlined.NewReleases, showDot = unseenUpdatesCount > 0),
            DockTabSpec("history", s.history, Icons.Filled.History, Icons.Outlined.History),
            DockTabSpec("discover", s.navDiscover, Icons.Filled.Explore, Icons.Outlined.Explore)
        )
    }
    val selectedIndex = tabs.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)

    BoxWithConstraints(
        modifier = Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .height(DockHeight)
            .shadow(elevation = if (palette.isDark) 10.dp else 6.dp, shape = CircleShape, clip = false)
            .clip(CircleShape)
            .background(palette.tabBar)
            .padding(5.dp)
    ) {
        val tabWidth = maxWidth / tabs.size
        val measurer = rememberTextMeasurer()
        val labelStyle = TsumugiType.micro.copy(
            fontSize = 12.sp, letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold
        )
        // Keep all tabs at the same size, including when the widest label is selected.
        val widest = tabs.maxOf { measurer.measure(it.label, labelStyle, maxLines = 1).size.width }
        val available = with(LocalDensity.current) { (tabWidth - 8.dp).toPx() }
        val labelSize = (12f * available / widest.coerceAtLeast(1)).coerceIn(10f, 12f).sp
        val indicatorOffset by animateDpAsState(
            targetValue = tabWidth * selectedIndex,
            animationSpec = TsumugiMotion.SnapDpSpring,
            label = "ergonomicDockIndicator"
        )

        Box(
            modifier = Modifier
                .offset { androidx.compose.ui.unit.IntOffset(indicatorOffset.roundToPx(), 0) }
                .width(tabWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(palette.surfaceElevated)
        )

        Row(modifier = Modifier.fillMaxSize().selectableGroup()) {
            tabs.forEach { tab ->
                val selected = currentRoute == tab.route
                val inkColor by animateColorAsState(
                    targetValue = if (selected) palette.accent else palette.labelSecondary,
                    animationSpec = TsumugiMotion.ColorTween,
                    label = "tabInkColor"
                )
                val interaction = remember { MutableInteractionSource() }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .selectable(
                            selected = selected,
                            role = androidx.compose.ui.semantics.Role.Tab,
                            interactionSource = interaction,
                            indication = null
                        ) { onSelect(tab.route) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                ) {
                    Box {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = null,
                            tint = inkColor,
                            modifier = Modifier.size(20.dp)
                        )
                        if (tab.showDot) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 3.dp, y = (-1).dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(palette.accent)
                            )
                        }
                    }
                    Text(
                        text = tab.label,
                        style = labelStyle.copy(
                            fontSize = labelSize,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = inkColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
