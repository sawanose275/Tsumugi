package com.tsumugi.benchmark

import androidx.benchmark.macro.*
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val APP = "com.tsumugi.app"

private fun MacrobenchmarkScope.scrollLibrary() {
    val x = device.displayWidth / 2
    val y = device.displayHeight / 4
    repeat(3) { device.swipe(x, y * 3, x, y, 24) }
    device.waitForIdle()
}

@RunWith(AndroidJUnit4::class)
class TsumugiBenchmark {
    @get:Rule val benchmark = MacrobenchmarkRule()

    @Test fun coldStart() = benchmark.measureRepeated(
        packageName = APP, metrics = listOf(StartupTimingMetric()),
        startupMode = StartupMode.COLD, iterations = 5,
        setupBlock = { pressHome() }
    ) { startActivityAndWait() }

    @Test fun libraryScroll() = benchmark.measureRepeated(
        packageName = APP, metrics = listOf(FrameTimingMetric()),
        iterations = 5, startupMode = StartupMode.COLD,
        setupBlock = { startActivityAndWait(); device.waitForIdle() }
    ) { scrollLibrary() }
}

@RunWith(AndroidJUnit4::class)
class GenerateProfile {
    @get:Rule val profile = BaselineProfileRule()

    @Test fun launchAndScroll() = profile.collect(packageName = APP) {
        startActivityAndWait()
        device.waitForIdle()
        scrollLibrary()
    }
}
