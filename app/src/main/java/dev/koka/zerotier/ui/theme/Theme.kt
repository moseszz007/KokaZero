package dev.koka.zerotier.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Brand and surface colours, resolved per theme.
 *
 * Screens use `Koka.surface` / `Koka.muted` / `Koka.mint` instead of the raw
 * MaterialTheme slots because the brand needs a few extra tones. Because the
 * object is backed by a CompositionLocal it switches with the light/dark theme
 * automatically.
 */
@Immutable
data class KokaPalette(
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val outline: Color,
    val onSurface: Color,
    val muted: Color,
    val mint: Color,
    val periwinkle: Color,
    val danger: Color,
    val warning: Color,
    val isDark: Boolean,
)

val DarkKokaPalette = KokaPalette(
    background = Color(0xFF070A0F),
    surface = Color(0xFF10161F),
    surfaceHigh = Color(0xFF18212D),
    outline = Color(0xFF25313F),
    onSurface = Color(0xFFE9F1F7),
    muted = Color(0xFF8CA0B3),
    mint = Color(0xFF34E5A8),
    periwinkle = Color(0xFF7C8CFF),
    danger = Color(0xFFFF6B6B),
    warning = Color(0xFFFFC46B),
    isDark = true,
)

val LightKokaPalette = KokaPalette(
    background = Color(0xFFF3F7F5),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFE9EFEC),
    outline = Color(0xFFC7D3CE),
    onSurface = Color(0xFF11161A),
    muted = Color(0xFF5A6864),
    mint = Color(0xFF0B8F66),
    periwinkle = Color(0xFF4F5AD1),
    danger = Color(0xFFB3261E),
    warning = Color(0xFF8A5A00),
    isDark = false,
)

val LocalKokaPalette = staticCompositionLocalOf { DarkKokaPalette }

object Koka {
    val isDark: Boolean
        @Composable @ReadOnlyComposable get() = LocalKokaPalette.current.isDark

    val background: Color
        @Composable @ReadOnlyComposable get() = LocalKokaPalette.current.background

    val surface: Color
        @Composable @ReadOnlyComposable get() = LocalKokaPalette.current.surface

    val surfaceHigh: Color
        @Composable @ReadOnlyComposable get() = LocalKokaPalette.current.surfaceHigh

    val outline: Color
        @Composable @ReadOnlyComposable get() = LocalKokaPalette.current.outline

    val onSurface: Color
        @Composable @ReadOnlyComposable get() = LocalKokaPalette.current.onSurface

    val muted: Color
        @Composable @ReadOnlyComposable get() = LocalKokaPalette.current.muted

    val mint: Color
        @Composable @ReadOnlyComposable get() = LocalKokaPalette.current.mint

    val periwinkle: Color
        @Composable @ReadOnlyComposable get() = LocalKokaPalette.current.periwinkle

    val danger: Color
        @Composable @ReadOnlyComposable get() = LocalKokaPalette.current.danger

    val warning: Color
        @Composable @ReadOnlyComposable get() = LocalKokaPalette.current.warning
}

private val DarkScheme = darkColorScheme(
    primary = DarkKokaPalette.mint,
    onPrimary = Color(0xFF00261A),
    primaryContainer = Color(0xFF0F3D2E),
    onPrimaryContainer = Color(0xFFB8FFE4),
    secondary = DarkKokaPalette.periwinkle,
    onSecondary = Color(0xFF0B1030),
    secondaryContainer = Color(0xFF232A4D),
    onSecondaryContainer = Color(0xFFDDE2FF),
    background = DarkKokaPalette.background,
    onBackground = DarkKokaPalette.onSurface,
    surface = DarkKokaPalette.surface,
    onSurface = DarkKokaPalette.onSurface,
    surfaceVariant = DarkKokaPalette.surfaceHigh,
    onSurfaceVariant = DarkKokaPalette.muted,
    outline = DarkKokaPalette.outline,
    outlineVariant = Color(0xFF1B2430),
    error = DarkKokaPalette.danger,
    onError = Color(0xFF2A0505),
    errorContainer = Color(0xFF44110F),
    onErrorContainer = Color(0xFFFFD9D6),
)

private val LightScheme = lightColorScheme(
    primary = LightKokaPalette.mint,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC7F5E3),
    onPrimaryContainer = Color(0xFF00281B),
    secondary = LightKokaPalette.periwinkle,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE0FF),
    onSecondaryContainer = Color(0xFF0B1030),
    background = LightKokaPalette.background,
    onBackground = LightKokaPalette.onSurface,
    surface = LightKokaPalette.surface,
    onSurface = LightKokaPalette.onSurface,
    surfaceVariant = LightKokaPalette.surfaceHigh,
    onSurfaceVariant = LightKokaPalette.muted,
    outline = LightKokaPalette.outline,
    outlineVariant = Color(0xFFDDE5E1),
    error = LightKokaPalette.danger,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD5),
    onErrorContainer = Color(0xFF410002),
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
    SystemBars(darkTheme)
    CompositionLocalProvider(
        LocalKokaPalette provides if (darkTheme) DarkKokaPalette else LightKokaPalette,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = KokaTypography,
            shapes = KokaShapes,
            content = content,
        )
    }
}

@Composable
fun KokaTvTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    SystemBars(darkTheme)
    CompositionLocalProvider(
        LocalKokaPalette provides if (darkTheme) DarkKokaPalette else LightKokaPalette,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = TvTypography,
            shapes = KokaShapes,
            content = content,
        )
    }
}

/** Keeps status/navigation bar icons readable when the app theme changes. */
@Composable
private fun SystemBars(darkTheme: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = view.context.findActivity()?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Monospace style used for network IDs and addresses. */
val MonoStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium,
    fontSize = 14.sp,
    letterSpacing = 0.8.sp,
)
