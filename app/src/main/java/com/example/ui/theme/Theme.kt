package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Immutable
data class CivicSemanticColors(
    val confirmedBg: Color,
    val confirmedFg: Color,
    val pendingBg: Color,
    val pendingFg: Color,
    val partialBg: Color,
    val partialFg: Color,
    val overdueBg: Color,
    val overdueFg: Color,
    val neutralBg: Color,
    val neutralFg: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val isDark: Boolean
)

private val LightCivicSemanticColors = CivicSemanticColors(
    confirmedBg = StatusConfirmedBg,
    confirmedFg = StatusConfirmedFg,
    pendingBg = StatusPendingBg,
    pendingFg = StatusPendingFg,
    partialBg = StatusPartialBg,
    partialFg = StatusPartialFg,
    overdueBg = StatusOverdueBg,
    overdueFg = StatusOverdueFg,
    neutralBg = StatusNeutralBg,
    neutralFg = StatusNeutralFg,
    heroStart = DarkGreen,
    heroEnd = BrandGreen,
    isDark = false
)

private val DarkCivicSemanticColors = CivicSemanticColors(
    confirmedBg = DarkStatusConfirmedBg,
    confirmedFg = DarkStatusConfirmedFg,
    pendingBg = DarkStatusPendingBg,
    pendingFg = DarkStatusPendingFg,
    partialBg = DarkStatusPartialBg,
    partialFg = DarkStatusPartialFg,
    overdueBg = DarkStatusOverdueBg,
    overdueFg = DarkStatusOverdueFg,
    neutralBg = DarkStatusNeutralBg,
    neutralFg = DarkStatusNeutralFg,
    heroStart = Color(0xFF082215),
    heroEnd = Color(0xFF0F4C2B),
    isDark = true
)

private val LocalCivicColors = staticCompositionLocalOf { LightCivicSemanticColors }

object CivicTheme {
    val colors: CivicSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalCivicColors.current
}

private val LightColorScheme = lightColorScheme(
    primary = BrandGreen,
    onPrimary = Color.White,
    primaryContainer = PaleGreen,
    onPrimaryContainer = DarkGreen,
    secondary = DarkGreen,
    onSecondary = Color.White,
    secondaryContainer = PaleGreen,
    onSecondaryContainer = DarkGreen,
    tertiary = WarningAmber,
    onTertiary = Color.White,
    tertiaryContainer = StatusPendingBg,
    onTertiaryContainer = StatusPendingFg,
    background = PageBackground,
    onBackground = MainText,
    surface = SurfaceCard,
    onSurface = MainText,
    surfaceVariant = MutedSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = SurfaceCard,
    surfaceContainerLow = SurfaceCard,
    surfaceContainer = SurfaceCard,
    surfaceContainerHigh = MutedSurface,
    surfaceContainerHighest = MutedSurface,
    outline = BorderColor,
    outlineVariant = BorderColor,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = StatusOverdueBg,
    onErrorContainer = StatusOverdueFg
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkGreen,
    onPrimaryContainer = PaleGreen,
    secondary = Color(0xFF8CD9AB),
    onSecondary = DarkOnPrimary,
    secondaryContainer = Color(0xFF163825),
    onSecondaryContainer = PaleGreen,
    tertiary = Color(0xFFF6AD55),
    onTertiary = Color(0xFF3B2004),
    tertiaryContainer = Color(0xFF4A2E07),
    onTertiaryContainer = StatusPendingBg,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = DarkSurface,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceContainerHighest = DarkSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutline,
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF5C0E0E),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = StatusOverdueBg
)

val CivicShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(0.dp),
    large = RoundedCornerShape(0.dp),
    extraLarge = RoundedCornerShape(0.dp)
)

@Composable
fun CivicTaxTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val semanticColors = if (darkTheme) DarkCivicSemanticColors else LightCivicSemanticColors

    CompositionLocalProvider(LocalCivicColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CivicTypography,
            shapes = CivicShapes,
            content = content
        )
    }
}

