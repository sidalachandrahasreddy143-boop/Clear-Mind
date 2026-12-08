package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class BridgeExtendedColors(
    val cardBorder: Color,
    val translucentCard: Color,
    val strawberryGradient: Brush,
    val softBlushGradient: Brush,
    val urgencyLowBg: Color,
    val urgencyLowFg: Color,
    val urgencyMediumBg: Color,
    val urgencyMediumFg: Color,
    val urgencyHighBg: Color,
    val urgencyHighFg: Color,
    val demoBadgeBg: Color,
    val demoBadgeFg: Color,
    val glowAccent: Color,
    val berryLeaf: Color
)

private val LightBridgeColors = BridgeExtendedColors(
    cardBorder = StrawberryBorder,
    translucentCard = SilkCream.copy(alpha = 0.94f),
    strawberryGradient = Brush.linearGradient(
        colors = listOf(StrawberryDeep, StrawberryPrimary, StrawberryBright)
    ),
    softBlushGradient = Brush.linearGradient(
        colors = listOf(SilkCream, SoftBlushCard, StrawberryMilk.copy(alpha = 0.65f))
    ),
    urgencyLowBg = UrgencyLowBg,
    urgencyLowFg = UrgencyLowFg,
    urgencyMediumBg = UrgencyMediumBg,
    urgencyMediumFg = UrgencyMediumFg,
    urgencyHighBg = UrgencyHighBg,
    urgencyHighFg = UrgencyHighFg,
    demoBadgeBg = DemoBadgeBg,
    demoBadgeFg = DemoBadgeFg,
    glowAccent = StrawberryBright,
    berryLeaf = BerryLeaf
)

private val DarkBridgeColors = BridgeExtendedColors(
    cardBorder = DarkVelvetBorder,
    translucentCard = DarkVelvetSurface.copy(alpha = 0.95f),
    strawberryGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF5A3118), Color(0xFF834E2B), Color(0xFFB87A4D))
    ),
    softBlushGradient = Brush.linearGradient(
        colors = listOf(DarkVelvetSurface, DarkVelvetSurfaceVariant, DarkStrawberryWash)
    ),
    urgencyLowBg = Color(0xFF1C3325),
    urgencyLowFg = Color(0xFF9AD0AE),
    urgencyMediumBg = Color(0xFF3D2A15),
    urgencyMediumFg = Color(0xFFF3C685),
    urgencyHighBg = Color(0xFF49221C),
    urgencyHighFg = Color(0xFFF7ACA1),
    demoBadgeBg = Color(0xFF37271C),
    demoBadgeFg = Color(0xFFEAD4C0),
    glowAccent = DarkStrawberryPrimary,
    berryLeaf = Color(0xFF9AD0AE)
)

val LocalBridgeColors = staticCompositionLocalOf { LightBridgeColors }

private val LightColorScheme = lightColorScheme(
    primary = StrawberryPrimary,
    onPrimary = Color.White,
    primaryContainer = StrawberryMilk,
    onPrimaryContainer = StrawberryMilkDeep,
    secondary = BerryLeaf,
    onSecondary = Color.White,
    secondaryContainer = BerryLeafWash,
    onSecondaryContainer = BerryLeaf,
    tertiary = WarmCaramel,
    onTertiary = Color.White,
    tertiaryContainer = WarmCaramelWash,
    onTertiaryContainer = InkPlum,
    background = CreamyWhite,
    onBackground = InkPlum,
    surface = SilkCream,
    onSurface = InkPlum,
    surfaceVariant = StrawberryCreamWash,
    onSurfaceVariant = InkPlumMuted,
    outline = StrawberryBorder,
    error = ErrorInk,
    onError = Color.White,
    errorContainer = ErrorSurface,
    onErrorContainer = ErrorInk
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkStrawberryPrimary,
    onPrimary = DarkOnStrawberry,
    primaryContainer = DarkStrawberryWash,
    onPrimaryContainer = DarkCreamInk,
    secondary = Color(0xFF9AD0AE),
    onSecondary = Color(0xFF102A1B),
    secondaryContainer = Color(0xFF1C3325),
    onSecondaryContainer = DarkCreamInk,
    tertiary = Color(0xFFE7BC86),
    onTertiary = Color(0xFF38210A),
    background = DarkVelvetBackground,
    onBackground = DarkCreamInk,
    surface = DarkVelvetSurface,
    onSurface = DarkCreamInk,
    surfaceVariant = DarkVelvetSurfaceVariant,
    onSurfaceVariant = DarkCreamMuted,
    outline = DarkVelvetBorder,
    error = Color(0xFFF7ACA1),
    onError = Color(0xFF4B140E),
    errorContainer = Color(0xFF49221C),
    onErrorContainer = Color(0xFFFFCAC2)
)

val BridgeShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun BridgeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkBridgeColors else LightBridgeColors

    CompositionLocalProvider(LocalBridgeColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BridgeTypography,
            shapes = BridgeShapes,
            content = content
        )
    }
}
