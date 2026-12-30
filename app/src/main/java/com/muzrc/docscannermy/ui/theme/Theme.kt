package com.muzrc.docscannermy.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.muzrc.docscannermy.data.AppThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF042F2E),
    primaryContainer = Color(0xFF115E59),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF082F49),
    secondaryContainer = Color(0xFF0C4A6E),
    onSecondaryContainer = Color(0xFFE0F2FE),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF451A03),
    background = Color(0xFF081216),
    onBackground = Color(0xFFE6F4F6),
    surface = Color(0xFF0E1B20),
    onSurface = Color(0xFFE6F4F6),
    surfaceVariant = Color(0xFF172830),
    onSurfaceVariant = Color(0xFF9AB4BF),
    outline = Color(0xFF2B434E),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0F766E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = Color(0xFF042F2E),
    secondary = Color(0xFF0284C7),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF082F49),
    tertiary = Color(0xFFD97706),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF3F9FA),
    onBackground = Color(0xFF0D1E24),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0D1E24),
    surfaceVariant = Color(0xFFE3EFF2),
    onSurfaceVariant = Color(0xFF425B63),
    outline = Color(0xFFBDD0D6),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

object DocScannerColors {
    val EmeraldOk = Color(0xFF10B981)
    val CyanAccent = Color(0xFF06B6D4)
    val AmberWarn = Color(0xFFD97706)
    val RedAlert = Color(0xFFDC2626)
}

@Composable
fun DocScannerTheme(
    themeMode: AppThemeMode = AppThemeMode.GELAP,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.GELAP -> true
        AppThemeMode.CERAH -> false
        AppThemeMode.SISTEM -> isSystemInDarkTheme()
    }

    MaterialTheme(
        colorScheme = if (useDark) DarkColorScheme else LightColorScheme,
        typography = Typography(),
        content = content
    )
}
