package com.tsumugi.app.ui.theme

import android.os.Build
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.tsumugi.shared.R

// Android 7 uses the default face with Compose weight synthesis.
@OptIn(ExperimentalTextApi::class)
private fun bundledFamily(resource: Int, vararg weights: Int): FontFamily {
    if (Build.VERSION.SDK_INT < 26) return FontFamily(Font(resource))
    return FontFamily(weights.map { weight ->
        Font(
            resId = resource,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight))
        )
    })
}

internal actual val dmSans = bundledFamily(R.font.dmsans, 400, 500, 600, 700)
internal actual val newsreader = bundledFamily(R.font.newsreader, 600)
