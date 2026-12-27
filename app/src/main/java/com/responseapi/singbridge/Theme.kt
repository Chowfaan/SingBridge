package com.responseapi.singbridge

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF6742D9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE7DCFF),
    onPrimaryContainer = Color(0xFF25005F),
    inversePrimary = Color(0xFFD3BCFF),
    secondary = Color(0xFFB53A28),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDAD3),
    onSecondaryContainer = Color(0xFF400A03),
    tertiary = Color(0xFF006B5E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF9BF8E5),
    onTertiaryContainer = Color(0xFF00201B),
    background = Color(0xFFFFF7FF),
    onBackground = Color(0xFF1D1B20),
    surface = Color(0xFFFFF7FF),
    onSurface = Color(0xFF1D1B20),
    surfaceVariant = Color(0xFFE8E0EC),
    onSurfaceVariant = Color(0xFF48454F),
    surfaceTint = Color(0xFF6742D9),
    inverseSurface = Color(0xFF322F36),
    inverseOnSurface = Color(0xFFF5EFF7),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF79757F),
    outlineVariant = Color(0xFFCAC4CF),
    surfaceBright = Color(0xFFFFF7FF),
    surfaceDim = Color(0xFFDDD5E0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBF2FC),
    surfaceContainer = Color(0xFFF5ECF7),
    surfaceContainerHigh = Color(0xFFEFE6F1),
    surfaceContainerHighest = Color(0xFFE9E0EB),
)

private val DarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFD5C2FF),
    onPrimary = Color(0xFF3C1D8C),
    primaryContainer = Color(0xFF5531C7),
    onPrimaryContainer = Color(0xFFEDE0FF),
    inversePrimary = Color(0xFF6B4CDF),
    secondary = Color(0xFFFFB4A3),
    onSecondary = Color(0xFF660A00),
    secondaryContainer = Color(0xFF8A2C1B),
    onSecondaryContainer = Color(0xFFFFDAD3),
    tertiary = Color(0xFF75DECA),
    onTertiary = Color(0xFF00382F),
    tertiaryContainer = Color(0xFF005548),
    onTertiaryContainer = Color(0xFF96FCEA),
    background = Color(0xFF141018),
    onBackground = Color(0xFFE9E0EE),
    surface = Color(0xFF141018),
    onSurface = Color(0xFFE9E0EE),
    surfaceVariant = Color(0xFF494251),
    onSurfaceVariant = Color(0xFFCFC3D5),
    surfaceTint = Color(0xFFD5C2FF),
    inverseSurface = Color(0xFFE9E0EE),
    inverseOnSurface = Color(0xFF322D39),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF9A909F),
    outlineVariant = Color(0xFF4C4554),
    surfaceBright = Color(0xFF3B3444),
    surfaceDim = Color(0xFF141018),
    surfaceContainerLowest = Color(0xFF0E0B12),
    surfaceContainerLow = Color(0xFF1B1620),
    surfaceContainer = Color(0xFF201B26),
    surfaceContainerHigh = Color(0xFF2A2432),
    surfaceContainerHighest = Color(0xFF352F3E),
)

@Composable
fun SingBridgeTheme(content: @Composable () -> Unit) {
    MaterialExpressiveTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
}
