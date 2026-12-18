package com.tsumugi.app.ui.screens

import androidx.compose.runtime.Composable

data class AboutInfo(
    val version: String,
    val code: Int,
    val debug: Boolean,
    val projectUrl: String,
    val checking: Boolean,
    val status: String,
    val checkNow: () -> Unit,
    val automatic: Boolean,
    val background: Boolean,
    val setAutomatic: (Boolean) -> Unit,
    val setBackground: (Boolean) -> Unit,
    val logo: @Composable () -> Unit
)

val LocalAboutInfo = androidx.compose.runtime.compositionLocalOf<AboutInfo> {
    error("AboutInfo must be supplied by the Android app")
}
