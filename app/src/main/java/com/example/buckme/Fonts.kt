package com.example.buckme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

/**
 * Google Sans (SIL Open Font License, see licenses/GoogleSans-OFL.txt), bundled as one
 * variable font. Weights are picked with the variable-font weight axis (Android 8+);
 * older phones show the regular weight.
 */
@OptIn(ExperimentalTextApi::class)
val GoogleSans = FontFamily(
    listOf(
        FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold,
    ).map { w ->
        Font(R.font.googlesans, w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)))
    }
)

/** Material typography with Google Sans applied to every text style. */
val AppTypography: Typography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.copy(fontFamily = GoogleSans),
        displayMedium = t.displayMedium.copy(fontFamily = GoogleSans),
        displaySmall = t.displaySmall.copy(fontFamily = GoogleSans),
        headlineLarge = t.headlineLarge.copy(fontFamily = GoogleSans),
        headlineMedium = t.headlineMedium.copy(fontFamily = GoogleSans),
        headlineSmall = t.headlineSmall.copy(fontFamily = GoogleSans),
        titleLarge = t.titleLarge.copy(fontFamily = GoogleSans),
        titleMedium = t.titleMedium.copy(fontFamily = GoogleSans),
        titleSmall = t.titleSmall.copy(fontFamily = GoogleSans),
        bodyLarge = t.bodyLarge.copy(fontFamily = GoogleSans),
        bodyMedium = t.bodyMedium.copy(fontFamily = GoogleSans),
        bodySmall = t.bodySmall.copy(fontFamily = GoogleSans),
        labelLarge = t.labelLarge.copy(fontFamily = GoogleSans),
        labelMedium = t.labelMedium.copy(fontFamily = GoogleSans),
        labelSmall = t.labelSmall.copy(fontFamily = GoogleSans),
    )
}
