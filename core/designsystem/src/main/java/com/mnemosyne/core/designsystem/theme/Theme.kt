package com.mnemosyne.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = Violet80,
    onPrimary = Violet20,
    primaryContainer = Violet40,
    onPrimaryContainer = Violet90,
    secondary = Teal80,
    onSecondary = Color(0xFF003730),
    secondaryContainer = Teal40,
    onSecondaryContainer = Teal90,
    tertiary = Amber80,
    onTertiary = Amber20,
    tertiaryContainer = Amber40,
    onTertiaryContainer = Color(0xFFFFEFD0),
    error = ErrorRed80,
    onError = ErrorRed20,
    errorContainer = Color(0xFF93000A),
    onErrorContainer = ErrorRed90,
    background = NightBackground,
    onBackground = Color(0xFFE7E1F0),
    surface = NightSurface,
    onSurface = Color(0xFFE7E1F0),
    surfaceVariant = NightSurfaceHigh,
    onSurfaceVariant = Color(0xFFCBC4DB),
    surfaceContainerLowest = Color(0xFF0D0B13),
    surfaceContainerLow = NightSurfaceLow,
    surfaceContainer = NightSurface,
    surfaceContainerHigh = NightSurfaceHigh,
    surfaceContainerHighest = NightSurfaceHighest,
    outline = NightOutline,
    outlineVariant = NightOutlineVariant,
    inversePrimary = Violet40,
    inverseSurface = Color(0xFFE7E1F0),
    inverseOnSurface = Color(0xFF1C1A24),
    scrim = Color(0xFF000000),
)

private val LightColorScheme = lightColorScheme(
    primary = Violet40,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Violet80,
    onPrimaryContainer = Violet10,
    secondary = Teal40,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Teal80,
    onSecondaryContainer = Teal20,
    tertiary = Amber40,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Amber80,
    onTertiaryContainer = Amber20,
    error = ErrorRed40,
    onError = Color(0xFFFFFFFF),
    errorContainer = ErrorRed90,
    onErrorContainer = ErrorRed20,
    background = DayBackground,
    onBackground = Color(0xFF1C1A24),
    surface = DaySurface,
    onSurface = Color(0xFF1C1A24),
    surfaceVariant = DaySurfaceHigh,
    onSurfaceVariant = Color(0xFF49454F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = DaySurfaceLow,
    surfaceContainer = DaySurface,
    surfaceContainerHigh = DaySurfaceHigh,
    surfaceContainerHighest = DaySurfaceHighest,
    outline = DayOutline,
    outlineVariant = DayOutlineVariant,
    inversePrimary = Violet80,
    inverseSurface = Color(0xFF312F38),
    inverseOnSurface = Color(0xFFF4EFF7),
    scrim = Color(0xFF000000),
)

@Composable
fun MnemosyneTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MnemosyneTypography,
        shapes = MnemosyneShapes,
        content = content,
    )
}
