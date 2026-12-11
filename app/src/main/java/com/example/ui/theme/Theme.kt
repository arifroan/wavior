package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.data.AppThemeMode

@Immutable
data class WaviorExtendedColors(
    val canvas: Color,
    val frostedSurface: Color,
    val hairline: Color,
    val accentCyan: Color,
    val accentIndigo: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color
)

val LocalWaviorColors = staticCompositionLocalOf {
    WaviorExtendedColors(
        canvas = WaviorBlack,
        frostedSurface = WaviorFrostedSurface,
        hairline = WaviorHairline,
        accentCyan = WaviorCyan,
        accentIndigo = WaviorIndigo,
        textPrimary = WaviorTextPrimary,
        textSecondary = WaviorTextSecondary,
        textMuted = WaviorTextMuted
    )
}

private val AmoledColorScheme = darkColorScheme(
    primary = WaviorCyan,
    onPrimary = WaviorBlack,
    primaryContainer = WaviorCyanContainer,
    onPrimaryContainer = WaviorCyan,
    secondary = WaviorIndigo,
    onSecondary = WaviorBlack,
    secondaryContainer = WaviorIndigoContainer,
    onSecondaryContainer = WaviorIndigo,
    tertiary = WaviorIndigo,
    background = WaviorBlack,
    onBackground = WaviorTextPrimary,
    surface = WaviorBlack,
    onSurface = WaviorTextPrimary,
    surfaceVariant = WaviorElevatedSolid,
    onSurfaceVariant = WaviorTextSecondary,
    surfaceContainerLowest = WaviorBlack,
    surfaceContainerLow = WaviorBlack,
    surfaceContainer = WaviorBlack,
    surfaceContainerHigh = WaviorElevatedSolid,
    surfaceContainerHighest = WaviorSurfaceHigh,
    outline = WaviorTextMuted,
    outlineVariant = WaviorHairline,
    error = WaviorError,
    onError = WaviorBlack
)

private val LightFallbackColorScheme = lightColorScheme(
    primary = WaviorLightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0369A1),
    secondary = WaviorLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = Color(0xFF3730A3),
    background = WaviorLightBg,
    onBackground = WaviorLightTextPrimary,
    surface = WaviorLightSurface,
    onSurface = WaviorLightTextPrimary,
    surfaceVariant = WaviorLightElevated,
    onSurfaceVariant = WaviorLightTextSecondary,
    outlineVariant = WaviorLightHairline
)

@Composable
fun WaviorTheme(
    themeMode: AppThemeMode = AppThemeMode.AMOLED,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()

    val isDark = when (themeMode) {
        AppThemeMode.AMOLED -> true
        AppThemeMode.DYNAMIC -> systemDark
        AppThemeMode.SYSTEM -> systemDark
    }

    val colorScheme = when (themeMode) {
        AppThemeMode.AMOLED -> AmoledColorScheme
        AppThemeMode.DYNAMIC -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (systemDark) dynamicDarkColorScheme(context).copy(
                    background = WaviorBlack,
                    surface = WaviorBlack,
                    surfaceContainerLowest = WaviorBlack,
                    surfaceContainerLow = WaviorBlack,
                    surfaceContainer = WaviorBlack
                ) else dynamicLightColorScheme(context)
            } else {
                if (systemDark) AmoledColorScheme else LightFallbackColorScheme
            }
        }
        AppThemeMode.SYSTEM -> if (systemDark) AmoledColorScheme else LightFallbackColorScheme
    }

    val extendedColors = if (isDark) {
        WaviorExtendedColors(
            canvas = if (themeMode == AppThemeMode.AMOLED) WaviorBlack else colorScheme.background,
            frostedSurface = if (themeMode == AppThemeMode.AMOLED) WaviorFrostedSurface else colorScheme.surfaceVariant.copy(alpha = 0.88f),
            hairline = WaviorHairline,
            accentCyan = if (themeMode == AppThemeMode.DYNAMIC) colorScheme.primary else WaviorCyan,
            accentIndigo = if (themeMode == AppThemeMode.DYNAMIC) colorScheme.secondary else WaviorIndigo,
            textPrimary = colorScheme.onBackground,
            textSecondary = colorScheme.onSurfaceVariant,
            textMuted = WaviorTextMuted
        )
    } else {
        WaviorExtendedColors(
            canvas = colorScheme.background,
            frostedSurface = colorScheme.surface.copy(alpha = 0.90f),
            hairline = WaviorLightHairline,
            accentCyan = colorScheme.primary,
            accentIndigo = colorScheme.secondary,
            textPrimary = colorScheme.onBackground,
            textSecondary = colorScheme.onSurfaceVariant,
            textMuted = Color(0xFF94A3B8)
        )
    }

    CompositionLocalProvider(LocalWaviorColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WaviorTypography,
            content = content
        )
    }
}
