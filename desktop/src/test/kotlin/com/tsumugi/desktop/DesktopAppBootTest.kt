package com.tsumugi.desktop

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.use
import com.tsumugi.app.TsumugiContainer
import com.tsumugi.app.platform.LocalAppContext
import com.tsumugi.app.ui.TsumugiAppShell
import com.tsumugi.app.ui.theme.TsumugiTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import javax.swing.SwingUtilities

class DesktopAppBootTest {

    @Test
    fun desktopAppRendersWideSidebarAndCompactDockFramesWithoutCrashing() {
        val dir = Files.createTempDirectory("tsumugi-desktop-ui-boot").toFile()
        var failure: Throwable? = null
        try {
            val app = Application(dir)
            val container = TsumugiContainer(app)

            SwingUtilities.invokeAndWait {
                try {
                    // 1. Wide Desktop layout (1280x800 -> Navigation Sidebar)
                    ImageComposeScene(width = 1280, height = 800) {
                        val settings by container.settingsStore.settings.collectAsState()
                        CompositionLocalProvider(LocalAppContext provides app) {
                            TsumugiTheme(
                                mode = settings.themeMode,
                                preset = settings.themePreset,
                                language = settings.appLanguage
                            ) {
                                TsumugiAppShell(container = container)
                            }
                        }
                    }.use { scene ->
                        val img = scene.render(nanoTime = 0L)
                        assertTrue(img.width == 1280 && img.height == 800)
                    }

                    // 2. Compact window layout (540x800 -> Floating Bottom Capsule Dock)
                    ImageComposeScene(width = 540, height = 800) {
                        val settings by container.settingsStore.settings.collectAsState()
                        CompositionLocalProvider(LocalAppContext provides app) {
                            TsumugiTheme(
                                mode = settings.themeMode,
                                preset = settings.themePreset,
                                language = settings.appLanguage
                            ) {
                                TsumugiAppShell(container = container)
                            }
                        }
                    }.use { scene ->
                        val img = scene.render(nanoTime = 0L)
                        assertTrue(img.width == 540 && img.height == 800)
                    }
                } catch (t: Throwable) {
                    failure = t
                }
            }
            failure?.let { throw it }
            container.database.close()
        } finally {
            dir.deleteRecursively()
        }
    }
}
