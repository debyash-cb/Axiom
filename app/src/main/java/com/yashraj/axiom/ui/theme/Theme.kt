package com.yashraj.axiom.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.yashraj.axiom.data.AppThemeMode

private val DarkColors = darkColorScheme(
    primary = AxiomIndigo,
    onPrimary = Color.White,
    secondary = AxiomCyan,
    onSecondary = Color(0xFF06131F),
    tertiary = AxiomEmerald,
    background = ObsidianBg,
    onBackground = ObsidianText,
    surface = ObsidianSurface,
    onSurface = ObsidianText,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianTextMuted,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1F293B),
    error = AxiomRose
)

private val LightColors = lightColorScheme(
    primary = AxiomIndigo,
    onPrimary = Color.White,
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    tertiary = Color(0xFF059669),
    background = IvoryBg,
    onBackground = IvoryText,
    surface = IvorySurface,
    onSurface = IvoryText,
    surfaceVariant = IvorySurfaceHigh,
    onSurfaceVariant = IvoryTextMuted,
    outline = IvoryOutline,
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFE11D48)
)

@Composable
fun AxiomTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    MaterialTheme(
        colorScheme = if (useDark) DarkColors else LightColors,
        typography = AxiomTypography,
        content = content
    )
}
