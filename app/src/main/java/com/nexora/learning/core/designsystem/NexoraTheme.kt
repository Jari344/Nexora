package com.nexora.learning.core.designsystem

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

@Immutable
data class NexoraColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceInset: Color,
    val border: Color,
    val borderSubtle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,          // Primary orange (#FF7900)
    val accentSecondary: Color, // Secondary orange (#FF9D32)
    val accentMuted: Color,
    val onAccent: Color,
    val cyan: Color,            // Harmonized secondary orange highlight
    val cyanMuted: Color,
    val success: Color,
    val successMuted: Color,
    val warning: Color,
    val warningMuted: Color,
    val error: Color,
    val errorMuted: Color,
    val navBarBg: Color,
    val codeBg: Color,
    val info: Color = Color(0xFF4FB0E8),
)

/**
 * NEXORA 2.0 Signature Obsidian + Luminous Orange palette matching nex.png.
 */
private val DarkNexoraColors = NexoraColors(
    isDark = true,
    background = Color(0xFF08090B),
    surface = Color(0xFF121316),
    surfaceElevated = Color(0xFF17191D),
    surfaceInset = Color(0xFF0C0D10),
    border = Color(0xFF262930),
    borderSubtle = Color(0xFF1C1E24),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFB4B9C4),
    textTertiary = Color(0xFF757B89),
    accent = Color(0xFFFF7900),
    accentSecondary = Color(0xFFFF9D32),
    accentMuted = Color(0xFF2B1809),
    onAccent = Color(0xFF090A0C),
    cyan = Color(0xFFFF9D32),
    cyanMuted = Color(0xFF2A1B0C),
    success = Color(0xFF2FD17C),
    successMuted = Color(0xFF0E261A),
    warning = Color(0xFFFFB648),
    warningMuted = Color(0xFF2A1F0E),
    error = Color(0xFFFF5E63),
    errorMuted = Color(0xFF2B1416),
    navBarBg = Color(0xFF0C0D10),
    codeBg = Color(0xFF0B0C0F),
    info = Color(0xFF4FB0E8),
)

private val LightNexoraColors = NexoraColors(
    isDark = false,
    background = Color(0xFFF6F6F8),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFEFF0F3),
    surfaceInset = Color(0xFFF2F3F6),
    border = Color(0xFFDDE0E6),
    borderSubtle = Color(0xFFE9EBEF),
    textPrimary = Color(0xFF101216),
    textSecondary = Color(0xFF4E5462),
    textTertiary = Color(0xFF788091),
    accent = Color(0xFFE06400),
    accentSecondary = Color(0xFFFF881C),
    accentMuted = Color(0xFFFFEFE0),
    onAccent = Color(0xFFFFFFFF),
    cyan = Color(0xFFC75B00),
    cyanMuted = Color(0xFFFFF2E6),
    success = Color(0xFF158A52),
    successMuted = Color(0xFFE2F5EB),
    warning = Color(0xFFB5720C),
    warningMuted = Color(0xFFFDF2DF),
    error = Color(0xFFC9383E),
    errorMuted = Color(0xFFFCE8E9),
    navBarBg = Color(0xFFFFFFFF),
    codeBg = Color(0xFF121316),
    info = Color(0xFF0B78B8),
)

@Immutable
data class NexoraSpacing(
    val xxs: Dp = 4.dp,
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 16.dp,
    val lg: Dp = 20.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
)

val LocalNexoraColors = staticCompositionLocalOf { DarkNexoraColors }
val LocalNexoraSpacing = staticCompositionLocalOf { NexoraSpacing() }

object NexoraTheme {
    val colors: NexoraColors
        @Composable get() = LocalNexoraColors.current
    val spacing: NexoraSpacing
        @Composable get() = LocalNexoraSpacing.current
}

private val NexoraTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.7).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 25.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.45).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.25).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.15).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.05).sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.1.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.35.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.45.sp,
    ),
)

private val NexoraShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

enum class ThemeMode { DARK, LIGHT, SYSTEM }

@Composable
fun NexoraAppTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (useDark) DarkNexoraColors else LightNexoraColors

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentMuted,
            onPrimaryContainer = palette.accentSecondary,
            secondary = palette.accentSecondary,
            onSecondary = palette.onAccent,
            secondaryContainer = palette.cyanMuted,
            onSecondaryContainer = palette.accentSecondary,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            outlineVariant = palette.borderSubtle,
            error = palette.error,
            onError = Color.White,
            errorContainer = palette.errorMuted,
            onErrorContainer = palette.error,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentMuted,
            onPrimaryContainer = palette.accent,
            secondary = palette.accentSecondary,
            onSecondary = Color.White,
            secondaryContainer = palette.cyanMuted,
            onSecondaryContainer = palette.cyan,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            outlineVariant = palette.borderSubtle,
            error = palette.error,
            onError = Color.White,
            errorContainer = palette.errorMuted,
            onErrorContainer = palette.error,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDark
            controller.isAppearanceLightNavigationBars = !useDark
        }
    }

    CompositionLocalProvider(
        LocalNexoraColors provides palette,
        LocalNexoraSpacing provides NexoraSpacing(),
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NexoraTypography,
            shapes = NexoraShapes,
            content = content,
        )
    }
}
