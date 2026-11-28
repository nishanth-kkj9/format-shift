package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class FormatShiftExtraColors(
    val isDark: Boolean,
    val scaffoldBg: Color,
    val glassCardBg: Color,
    val glassCardBorder: Color,
    val glassInputBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val headerBg: Color,
    val accentIndigo: Color,
    val orbIndigo: Color,
    val orbViolet: Color,
    val codeTerminalBg: Color,
    val codeTerminalText: Color,
)

private val DarkExtraColors = FormatShiftExtraColors(
    isDark = true,
    scaffoldBg = Slate925,
    glassCardBg = Color(0xFF141E33).copy(alpha = 0.85f),
    glassCardBorder = Color.White.copy(alpha = 0.12f),
    glassInputBg = Color(0xFF0A101E).copy(alpha = 0.72f),
    textPrimary = Slate50,
    textSecondary = Slate300,
    textMuted = Slate400,
    headerBg = Slate950.copy(alpha = 0.88f),
    accentIndigo = Indigo400,
    orbIndigo = Indigo500.copy(alpha = 0.28f),
    orbViolet = Violet500.copy(alpha = 0.22f),
    codeTerminalBg = Slate950,
    codeTerminalText = Emerald400,
)

private val LightExtraColors = FormatShiftExtraColors(
    isDark = false,
    scaffoldBg = Slate100,
    glassCardBg = Color.White.copy(alpha = 0.92f),
    glassCardBorder = Slate300.copy(alpha = 0.8f),
    glassInputBg = Slate50,
    textPrimary = Slate900,
    textSecondary = Slate700,
    textMuted = Slate500,
    headerBg = Color.White.copy(alpha = 0.92f),
    accentIndigo = Indigo600,
    orbIndigo = Indigo500.copy(alpha = 0.12f),
    orbViolet = Violet500.copy(alpha = 0.10f),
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
    background = Slate925,
    onBackground = Slate50,
    surface = Slate900,
    onSurface = Slate50,
    surfaceVariant = Slate850,
    onSurfaceVariant = Slate300,
    outline = Color.White.copy(alpha = 0.14f),
    error = Rose500,
    onError = Color.White,
)

private val LightColorScheme = lightColorScheme(
    primary = Indigo600,
    onPrimary = Color.White,
    primaryContainer = Indigo300.copy(alpha = 0.28f),
    onPrimaryContainer = Indigo700,
    secondary = Slate200,
    onSecondary = Slate900,
    background = Slate100,
    onBackground = Slate900,
    surface = Color.White,
    onSurface = Slate900,
    surfaceVariant = Slate50,
    onSurfaceVariant = Slate700,
    outline = Slate300,
    error = Rose600,
    onError = Color.White,
)

private val FormatShiftShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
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
