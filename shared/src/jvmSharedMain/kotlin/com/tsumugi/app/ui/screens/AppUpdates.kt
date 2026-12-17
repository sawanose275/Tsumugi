package com.tsumugi.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

val LocalAppUpdates = staticCompositionLocalOf<(@Composable () -> Unit)?> { null }
