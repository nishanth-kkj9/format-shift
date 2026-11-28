package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class FormatShiftExtraColors(
    val isDark: Boolean,
    val scaffoldBg: Color,
    val glassCardBg: Color,
    val surfaceElevated: Color,
    val glassCardBorder: Color,
    val glassInputBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val headerBg: Color,
    val navBarBg: Color,
    val accentIndigo: Color,
    val orbIndigo: Color,
    val orbViolet: Color,
    val codeTerminalBg: Color,
    val codeTerminalText: Color,
)

private val DarkExtraColors = FormatShiftExtraColors(
    isDark = true,
    scaffoldBg = Slate950,
    glassCardBg = Color(0xFF121A2D),
    surfaceElevated = Color(0xFF19233B),
    glassCardBorder = Color.White.copy(alpha = 0.09f),
    glassInputBg = Slate900,
    textPrimary = Slate50,
    textSecondary = Slate300,
    textMuted = Slate400,
    headerBg = Slate950,
    navBarBg = Color(0xFF0C1324),
    accentIndigo = Indigo400,
    orbIndigo = Indigo500.copy(alpha = 0.16f),
    orbViolet = Violet500.copy(alpha = 0.11f),
    codeTerminalBg = Color(0xFF070B14),
    codeTerminalText = Emerald400,
)

private val LightExtraColors = FormatShiftExtraColors(
    isDark = false,
    scaffoldBg = Color(0xFFF4F6FB),
    glassCardBg = Color.White,
    surfaceElevated = Color(0xFFEEF2FA),
    glassCardBorder = Slate200,
    glassInputBg = Slate50,
    textPrimary = Slate900,
    textSecondary = Slate700,
    textMuted = Slate500,
    headerBg = Color(0xFFF4F6FB),
    navBarBg = Color.White,
    accentIndigo = Indigo600,
    orbIndigo = Indigo500.copy(alpha = 0.09f),
    orbViolet = Violet500.copy(alpha = 0.07f),
    codeTerminalBg = Slate900,
    codeTerminalText = Emerald400,
)

val LocalFormatShiftColors = staticCompositionLocalOf { DarkExtraColors }

private val DarkColorScheme = darkColorScheme(
    primary = Indigo500,
    onPrimary = Color.White,
    primaryContainer = Indigo700.copy(alpha = 0.35f),
    onPrimaryContainer = Indigo300,
    secondary = Slate700,
    onSecondary = Slate50,
    secondaryContainer = Color(0xFF1D2842),
    onSecondaryContainer = Indigo300,
    background = Slate950,
    onBackground = Slate50,
    surface = Color(0xFF121A2D),
    onSurface = Slate50,
    surfaceVariant = Slate850,
    onSurfaceVariant = Slate300,
    surfaceContainerLow = Color(0xFF0E1526),
    surfaceContainer = Color(0xFF121A2D),
    surfaceContainerHigh = Color(0xFF19233B),
    outline = Color.White.copy(alpha = 0.12f),
    outlineVariant = Color.White.copy(alpha = 0.08f),
    error = Rose500,
    onError = Color.White,
)

private val LightColorScheme = lightColorScheme(
    primary = Indigo600,
    onPrimary = Color.White,
    primaryContainer = Indigo300.copy(alpha = 0.30f),
    onPrimaryContainer = Indigo700,
    secondary = Slate200,
    onSecondary = Slate900,
    secondaryContainer = Color(0xFFE4E8F8),
    onSecondaryContainer = Indigo700,
    background = Color(0xFFF4F6FB),
    onBackground = Slate900,
    surface = Color.White,
    onSurface = Slate900,
    surfaceVariant = Slate50,
    onSurfaceVariant = Slate700,
    surfaceContainerLow = Color(0xFFF8FAFF),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEEF2FA),
    outline = Slate300,
    outlineVariant = Slate200,
    error = Rose600,
    onError = Color.White,
)

private val FormatShiftShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FormatShiftTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extraColors = if (darkTheme) DarkExtraColors else LightExtraColors

    CompositionLocalProvider(LocalFormatShiftColors provides extraColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FormatShiftTypography,
            shapes = FormatShiftShapes,
            content = content,
        )
    }
}
