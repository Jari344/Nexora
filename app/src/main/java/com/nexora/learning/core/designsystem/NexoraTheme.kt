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
    val accent: Color,
    val accentMuted: Color,
    val onAccent: Color,
    val cyan: Color,
    val cyanMuted: Color,
    val success: Color,
    val successMuted: Color,
    val warning: Color,
    val warningMuted: Color,
    val error: Color,
    val errorMuted: Color,
    val navBarBg: Color,
    val codeBg: Color,
)

private val DarkNexoraColors = NexoraColors(
    isDark = true,
    background = Color(0xFF080A0F),
    surface = Color(0xFF0F1219),
    surfaceElevated = Color(0xFF161B26),
    surfaceInset = Color(0xFF0B0E14),
    border = Color(0xFF232836),
    borderSubtle = Color(0xFF181C27),
    textPrimary = Color(0xFFF3F5FA),
    textSecondary = Color(0xFF9EA6B8),
    textTertiary = Color(0xFF6B7487),
    accent = Color(0xFF8E7FFF),
    accentMuted = Color(0xFF1C1936),
    onAccent = Color(0xFFFFFFFF),
    cyan = Color(0xFF32C5D2),
    cyanMuted = Color(0xFF10242A),
    success = Color(0xFF2DB87E),
    successMuted = Color(0xFF10261E),
    warning = Color(0xFFE0A33A),
    warningMuted = Color(0xFF2A2112),
    error = Color(0xFFE4646A),
    errorMuted = Color(0xFF2A1618),
    navBarBg = Color(0xFF0B0D13),
    codeBg = Color(0xFF0B0E14),
)

private val LightNexoraColors = NexoraColors(
    isDark = false,
    background = Color(0xFFF5F6F9),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFEEF0F5),
    surfaceInset = Color(0xFFF0F2F6),
    border = Color(0xFFDDE1EA),
    borderSubtle = Color(0xFFEAECEF),
    textPrimary = Color(0xFF111318),
    textSecondary = Color(0xFF525969),
    textTertiary = Color(0xFF7B8394),
    accent = Color(0xFF5B4CE6),
    accentMuted = Color(0xFFECEAFE),
    onAccent = Color(0xFFFFFFFF),
    cyan = Color(0xFF0E8A98),
    cyanMuted = Color(0xFFE2F4F6),
    success = Color(0xFF158A5B),
    successMuted = Color(0xFFE2F4EC),
    warning = Color(0xFFB37714),
    warningMuted = Color(0xFFFAF0DE),
    error = Color(0xFFC93E45),
    errorMuted = Color(0xFFFCE8E9),
    navBarBg = Color(0xFFFFFFFF),
    codeBg = Color(0xFF12151C),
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
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.6).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp,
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
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.05).sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 23.sp,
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
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.5.sp,
    ),
)

private val NexoraShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp),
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
            onPrimaryContainer = palette.accent,
            secondary = palette.cyan,
            onSecondary = Color(0xFF061619),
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
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentMuted,
            onPrimaryContainer = palette.accent,
            secondary = palette.cyan,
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
