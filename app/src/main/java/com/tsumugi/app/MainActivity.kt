package com.tsumugi.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.tsumugi.app.data.extensions.parseInstallLink
import com.tsumugi.app.platform.LocalAppContext
import com.tsumugi.app.ui.TsumugiAppShell
import com.tsumugi.app.ui.theme.LocalTsumugiPalette
import com.tsumugi.app.ui.theme.TsumugiTheme
import kotlinx.coroutines.channels.Channel

class MainActivity : ComponentActivity() {
    private val installs = Channel<String>(Channel.CONFLATED)

    private fun receiveLink(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val raw = intent.dataString ?: return
        if (parseInstallLink(raw) != null) installs.trySend(raw)
        else installs.trySend("")
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receiveLink(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) receiveLink(intent)
        val container = (application as TsumugiApplication).container
        setContent {
            val settings by container.settingsStore.settings.collectAsState()
            val ctx = LocalContext.current
            CompositionLocalProvider(LocalAppContext provides ctx) {
                TsumugiTheme(
                    mode = settings.themeMode,
                    preset = settings.themePreset,
                    language = settings.appLanguage
                ) {
                    val palette = LocalTsumugiPalette.current
                    AppUpdates {
                        LaunchedEffect(palette.isDark) {
                            val controller = WindowCompat.getInsetsController(window, window.decorView)
                            controller.isAppearanceLightStatusBars = !palette.isDark
                            controller.isAppearanceLightNavigationBars = !palette.isDark
                        }
                        TsumugiAppShell(
                            container = container,
                            installs = installs,
                            onRouteChanged = { _, immersive ->
                                if (!immersive) {
                                    WindowCompat.getInsetsController(window, window.decorView).apply {
                                        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
                                        show(WindowInsetsCompat.Type.systemBars())
                                    }
                                    ViewCompat.requestApplyInsets(window.decorView)
                                }
                            }
                        )
                    }
                }
            }
        }
        ViewCompat.requestApplyInsets(window.decorView)
    }
}
