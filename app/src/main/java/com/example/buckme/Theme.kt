package com.example.buckme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.core.view.WindowCompat

/** Theme choices stored in Bank.themeMode. */
const val THEME_SYSTEM = 0
const val THEME_LIGHT = 1
const val THEME_AMOLED = 2

/** Splash and PIN screens keep the brand purple in every theme. */
val BrandPurple = Color(0xFF6A2BD9)
val BrandLavender = Color(0xFFEDE6FA)

class Palette(
    val purple: Color,    // accent: buttons, links, progress
    val lavender: Color,  // cards and tonal surfaces
    val ink: Color,       // main text
    val cream: Color,
    val warn: Color,      // warning banners
    val green: Color,
    val red: Color,
    val bg: Color,        // screen background
    val hero: Color,      // the dark balance card
    val outline: Color,
)

val LightPalette = Palette(
    purple = Color(0xFF6A2BD9), lavender = Color(0xFFEDE6FA), ink = Color(0xFF16121C),
    cream = Color(0xFFF6E7EE), warn = Color(0xFFFFE8C2), green = Color(0xFF1E8E3E),
    red = Color(0xFFC62828), bg = Color.White, hero = Color(0xFF16121C), outline = Color(0xFFCFC4E6),
)

/** True black background so OLED pixels switch off; cards are only slightly lighter. */
val AmoledPalette = Palette(
    purple = Color(0xFF9566F0), lavender = Color(0xFF1B1724), ink = Color(0xFFF2EEF8),
    cream = Color(0xFF261C22), warn = Color(0xFF33270F), green = Color(0xFF4CC26D),
    red = Color(0xFFEF6B6B), bg = Color.Black, hero = Color(0xFF211C2B), outline = Color(0xFF3A3248),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

@Composable
fun AppTheme(mode: Int, content: @Composable () -> Unit) {
    val dark = when (mode) {
        THEME_LIGHT -> false
        THEME_AMOLED -> true
        else -> isSystemInDarkTheme()
    }
    val p = if (dark) AmoledPalette else LightPalette
    val scheme = if (dark) darkColorScheme(
        primary = p.purple, onPrimary = Color.White, background = p.bg, surface = p.bg,
        onBackground = p.ink, onSurface = p.ink, onSurfaceVariant = Color(0xFFA79FB5),
        surfaceVariant = p.lavender, outline = p.outline, error = p.red,
    ) else lightColorScheme(
        primary = p.purple, onPrimary = Color.White, background = p.bg, surface = p.bg,
        onBackground = p.ink, onSurface = p.ink, surfaceVariant = p.lavender,
        outline = p.outline, error = p.red,
    )
    // Status-bar and navigation-bar icons must contrast with the background.
    val view = LocalView.current
    SideEffect {
        (view.context as? Activity)?.window?.let { w ->
            WindowCompat.getInsetsController(w, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography) {
            Surface(Modifier.fillMaxSize(), color = p.bg, contentColor = p.ink) {
                ProvideTextStyle(TextStyle(fontFamily = GoogleSans)) { content() }
            }
        }
    }
}
