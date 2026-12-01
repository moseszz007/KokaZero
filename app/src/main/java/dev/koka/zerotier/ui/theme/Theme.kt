package dev.koka.zerotier.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Koka {
    val Background = Color(0xFF070A0F)
    val Surface = Color(0xFF10161F)
    val SurfaceHigh = Color(0xFF18212D)
    val Outline = Color(0xFF25313F)

    val Mint = Color(0xFF34E5A8)
    val MintDeep = Color(0xFF0E7C57)
    val Periwinkle = Color(0xFF7C8CFF)

    val OnSurface = Color(0xFFE9F1F7)
    val Muted = Color(0xFF8CA0B3)
    val Danger = Color(0xFFFF6B6B)
    val Warning = Color(0xFFFFC46B)

    val heroGradient = Brush.linearGradient(
        listOf(Color(0xFF0E2A2A), Color(0xFF111E33), Color(0xFF1A1533)),
    )

    val accentGradient = Brush.linearGradient(listOf(Mint, Color(0xFF63D6FF), Periwinkle))
}

private val DarkScheme = darkColorScheme(
    primary = Koka.Mint,
    onPrimary = Color(0xFF00261A),
    primaryContainer = Color(0xFF0F3D2E),
    onPrimaryContainer = Color(0xFFB8FFE4),
    secondary = Koka.Periwinkle,
    onSecondary = Color(0xFF0B1030),
    secondaryContainer = Color(0xFF232A4D),
    onSecondaryContainer = Color(0xFFDDE2FF),
    background = Koka.Background,
    onBackground = Koka.OnSurface,
    surface = Koka.Surface,
    onSurface = Koka.OnSurface,
    surfaceVariant = Koka.SurfaceHigh,
    onSurfaceVariant = Koka.Muted,
    outline = Koka.Outline,
    outlineVariant = Color(0xFF1B2430),
    error = Koka.Danger,
    onError = Color(0xFF2A0505),
    errorContainer = Color(0xFF44110F),
    onErrorContainer = Color(0xFFFFD9D6),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF0B8F66),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC7F5E3),
    onPrimaryContainer = Color(0xFF00281B),
    secondary = Color(0xFF5560D6),
    onSecondary = Color.White,
    background = Color(0xFFF3F7F5),
    onBackground = Color(0xFF11161A),
    surface = Color.White,
    onSurface = Color(0xFF11161A),
    surfaceVariant = Color(0xFFE7EDEA),
    onSurfaceVariant = Color(0xFF53605C),
    outline = Color(0xFFB6C4BE),
    error = Color(0xFFB3261E),
    onError = Color.White,
)

private val KokaTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 42.sp,
        lineHeight = 48.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.2).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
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
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        letterSpacing = 0.2.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.4.sp,
    ),
)

private val KokaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

@Composable
fun KokaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = KokaTypography,
        shapes = KokaShapes,
        content = content,
    )
}

/**
 * Ten-foot typography: everything is roughly 1.4x the phone scale so text stays
 * readable from a couch.
 */
private val TvTypography = KokaTypography.copy(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 56.sp,
        lineHeight = 62.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 18.sp,
        lineHeight = 26.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        letterSpacing = 0.3.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        letterSpacing = 0.5.sp,
    ),
)

@Composable
fun KokaTvTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = TvTypography,
        shapes = KokaShapes,
        content = content,
    )
}

/** Monospace style used for network IDs and addresses. */
val MonoStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium,
    fontSize = 14.sp,
    letterSpacing = 0.8.sp,
)
