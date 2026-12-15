package dev.kipkit.launcher.ui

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
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/** Light, dark, or whatever the phone is set to. */
enum class ThemeMode {
    System,
    Light,
    Dark,
}

/**
 * Every colour of the launcher, from the brand (docs/specs/launcher-android.md#look-and-feel). No dynamic colour: the brand wins.
 * [ink] and [muted] are text; [paper] is the page behind cards in light mode; [tint] and [line] are fills and hairlines.
 */
@Immutable
class KipkitColors(
    val isDark: Boolean,
    val background: Color,
    /** Cards and sheets: one step off the background. */
    val surface: Color,
    /** Fields and quiet buttons: one more step. */
    val surfaceHigh: Color,
    val line: Color,
    val ink: Color,
    val muted: Color,
    val primary: Color,
    val onPrimary: Color,
    /** Soft fill of the primary colour, for icon chips and selected states. */
    val primaryTint: Color,
    /** Text and icons placed on [primaryTint]. */
    val onPrimaryTint: Color,
    /** The one warm note: the "just installed" spark. Never text. */
    val spark: Color,
    val danger: Color,
)

internal object Brand {
    val blue = Color(0xFF2E3CFF)
    val deepBlue = Color(0xFF1A23B8)
    val ink = Color(0xFF10154A)
    val muted = Color(0xFF474C78)
    val paper = Color(0xFFF4F5FF)
    val tint = Color(0xFFE6E8FF)
    val line = Color(0xFFD5D9F5)
    val spark = Color(0xFFFFC93C)
}

internal val LightColors =
    KipkitColors(
        isDark = false,
        background = Color.White,
        surface = Brand.paper,
        surfaceHigh = Brand.tint,
        line = Brand.line,
        ink = Brand.ink,
        muted = Brand.muted,
        primary = Brand.blue,
        onPrimary = Color.White,
        primaryTint = Brand.tint,
        onPrimaryTint = Brand.deepBlue,
        spark = Brand.spark,
        danger = Color(0xFFB3261E),
    )

/** Between slate and midnight: a deep blue-grey, with surfaces a step lighter and the brand blue lightened to hold contrast. */
internal val DarkColors =
    KipkitColors(
        isDark = true,
        background = Color(0xFF121A2C),
        surface = Color(0xFF1A2339),
        surfaceHigh = Color(0xFF243050),
        line = Color(0xFF34406A),
        ink = Color(0xFFEEF0FF),
        muted = Color(0xFFA7AEDA),
        primary = Color(0xFF8D98FF),
        onPrimary = Color(0xFF0B1030),
        primaryTint = Color(0xFF26346E),
        onPrimaryTint = Color(0xFFC9CEFF),
        spark = Brand.spark,
        danger = Color(0xFFFFB4AB),
    )

val LocalKipkitColors = staticCompositionLocalOf { LightColors }

/** Spacing steps: use these, not loose numbers. */
object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 16.dp
    val l = 24.dp
    val xl = 32.dp

    /** Every tap target is at least this big. */
    val touch = 48.dp
    val button = 52.dp
}

/** Corner radii. Icons use a quarter of their side so they read as the logo's tiles. */
object Corners {
    val card = 20.dp
    val control = 16.dp
    val chip = 12.dp
}

private val Sans = FontFamily.SansSerif

private fun style(
    size: Int,
    line: Int,
    weight: FontWeight,
    spacing: Double = 0.0,
) = TextStyle(fontFamily = Sans, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = spacing.sp)

/** Type scale in `sp`, so it follows the system font size. Body text is 16 sp; nothing is under 12 sp. */
internal val KipkitTypography =
    Typography(
        displaySmall = style(32, 38, FontWeight.ExtraBold, -0.5),
        headlineMedium = style(28, 34, FontWeight.Bold, -0.3),
        headlineSmall = style(24, 30, FontWeight.Bold, -0.2),
        titleLarge = style(22, 28, FontWeight.Bold),
        titleMedium = style(18, 24, FontWeight.SemiBold),
        titleSmall = style(16, 22, FontWeight.SemiBold),
        bodyLarge = style(17, 25, FontWeight.Normal),
        bodyMedium = style(16, 23, FontWeight.Normal),
        bodySmall = style(14, 20, FontWeight.Normal),
        labelLarge = style(16, 20, FontWeight.SemiBold),
        labelMedium = style(14, 18, FontWeight.Medium),
        labelSmall = style(12, 16, FontWeight.Medium, 0.2),
    )

private val KipkitShapes =
    Shapes(
        extraSmall = RoundedCornerShape(Corners.chip),
        small = RoundedCornerShape(Corners.chip),
        medium = RoundedCornerShape(Corners.control),
        large = RoundedCornerShape(Corners.card),
        extraLarge = RoundedCornerShape(28.dp),
    )

private fun KipkitColors.toMaterial() =
    if (isDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryTint,
            onPrimaryContainer = onPrimaryTint,
            secondary = primary,
            onSecondary = onPrimary,
            secondaryContainer = surfaceHigh,
            onSecondaryContainer = ink,
            tertiary = spark,
            background = background,
            onBackground = ink,
            surface = background,
            onSurface = ink,
            surfaceVariant = surface,
            onSurfaceVariant = muted,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHigh,
            outline = muted,
            outlineVariant = line,
            error = danger,
            inverseSurface = ink,
            inverseOnSurface = background,
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryTint,
            onPrimaryContainer = onPrimaryTint,
            secondary = primary,
            onSecondary = onPrimary,
            secondaryContainer = surfaceHigh,
            onSecondaryContainer = ink,
            tertiary = spark,
            background = background,
            onBackground = ink,
            surface = background,
            onSurface = ink,
            surfaceVariant = surface,
            onSurfaceVariant = muted,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHigh,
            outline = muted,
            outlineVariant = line,
            error = danger,
            inverseSurface = ink,
            inverseOnSurface = background,
        )
    }

/** The colours in use right now. */
val kipkit: KipkitColors
    @Composable
    @ReadOnlyComposable
    get() = LocalKipkitColors.current

@Composable
fun KipkitTheme(
    mode: ThemeMode = ThemeMode.System,
    content: @Composable () -> Unit,
) {
    val isDark =
        when (mode) {
            ThemeMode.System -> isSystemInDarkTheme()
            ThemeMode.Light -> false
            ThemeMode.Dark -> true
        }
    val colors = if (isDark) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }
    CompositionLocalProvider(LocalKipkitColors provides colors) {
        MaterialTheme(colorScheme = colors.toMaterial(), typography = KipkitTypography, shapes = KipkitShapes, content = content)
    }
}
