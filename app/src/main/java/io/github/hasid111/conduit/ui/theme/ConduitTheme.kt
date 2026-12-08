package io.github.hasid111.conduit.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class ThemeMode {
    System,
    Dark,
    Light,
}

object ConduitRadii {
    val UserBubble: Dp = 21.dp
    val Card: Dp = 20.dp
    val Composer: Dp = 26.dp
    val SelectedRow: Dp = 14.dp
    val CodeBlock: Dp = 13.dp
    val MosaicOuter: Dp = 14.dp
    val MosaicInner: Dp = 3.dp
    val Chip: Dp = 13.dp
    val Badge: Dp = 6.dp
    const val BotSquircleFraction: Float = 0.2857f
}

val ConduitShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val ConduitTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp,
    ),
)

val ConduitCodeTextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Normal,
    fontSize = 13.sp,
    lineHeight = 19.sp,
)

@Composable
fun ConduitTheme(
    themeMode: ThemeMode = ThemeMode.System,
    accentPreset: ConduitAccentPreset = ConduitAccentPreset.Amber,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Dark -> true
        ThemeMode.Light -> false
    }

    val palette = if (useDark) {
        conduitDarkPalette(accentPreset)
    } else {
        conduitLightPalette(accentPreset)
    }

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.bubbleInk,
            primaryContainer = palette.accentContainer,
            onPrimaryContainer = palette.accentSoft,
            secondary = palette.auraGlow,
            onSecondary = Color.White,
            background = palette.backdrop,
            onBackground = palette.textPrimary,
            surface = palette.composerSurface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.menuSurface,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.lineStrong,
            outlineVariant = palette.line,
            error = palette.danger,
            onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            primaryContainer = palette.accentContainer,
            onPrimaryContainer = palette.accent,
            secondary = palette.auraGlow,
            onSecondary = Color.White,
            background = palette.backdrop,
            onBackground = palette.textPrimary,
            surface = palette.composerSurface,
            onSurface = palette.textPrimary,
            surfaceVariant = Color(0xFFE8EBF3),
            onSurfaceVariant = palette.textSecondary,
            outline = palette.lineStrong,
            outlineVariant = palette.line,
            error = palette.danger,
            onError = Color.White,
        )
    }

    CompositionLocalProvider(LocalConduitPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ConduitTypography,
            shapes = ConduitShapes,
            content = content,
        )
    }
}
