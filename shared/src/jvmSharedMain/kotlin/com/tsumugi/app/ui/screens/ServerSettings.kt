package com.tsumugi.app.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

val LocalServerSettings = staticCompositionLocalOf<(@Composable () -> Unit)?> { null }
