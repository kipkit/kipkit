package dev.kipkit.launcher.ui

import androidx.compose.ui.graphics.Color
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.pow

private const val AA_TEXT = 4.5
private const val AA_UI = 3.0

private fun channel(value: Float): Double = value.toDouble().let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }

private fun luminance(color: Color): Double = 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)

private fun contrast(
    a: Color,
    b: Color,
): Double {
    val (light, dark) = luminance(a).coerceAtLeast(luminance(b)) to luminance(a).coerceAtMost(luminance(b))
    return (light + 0.05) / (dark + 0.05)
}

/** The brand palette has to stay readable in both modes: WCAG AA is 4.5:1 for text and 3:1 for icons and borders. */
class ThemeContrastTest {
    private fun textPairs(colors: KipkitColors) =
        listOf(
            "ink on background" to (colors.ink to colors.background),
            "ink on surface" to (colors.ink to colors.surface),
            "ink on surfaceHigh" to (colors.ink to colors.surfaceHigh),
            "muted on background" to (colors.muted to colors.background),
            "muted on surface" to (colors.muted to colors.surface),
            "muted on surfaceHigh" to (colors.muted to colors.surfaceHigh),
            "primary on background" to (colors.primary to colors.background),
            "primary on surface" to (colors.primary to colors.surface),
            "onPrimary on primary" to (colors.onPrimary to colors.primary),
            "onPrimaryTint on primaryTint" to (colors.onPrimaryTint to colors.primaryTint),
            "danger on background" to (colors.danger to colors.background),
            "danger on surface" to (colors.danger to colors.surface),
        )

    @Test
    fun `light mode text pairs meet WCAG AA`() {
        textPairs(LightColors).forEach { (name, pair) -> assertTrue(contrast(pair.first, pair.second) >= AA_TEXT, name) }
    }

    @Test
    fun `dark mode text pairs meet WCAG AA`() {
        textPairs(DarkColors).forEach { (name, pair) -> assertTrue(contrast(pair.first, pair.second) >= AA_TEXT, name) }
    }

    @Test
    fun `the brand blue is the primary colour in light mode and the dark background is a blue-grey`() {
        assertTrue(LightColors.primary == Brand.blue)
        assertTrue(LightColors.background == Color.White)
        assertTrue(DarkColors.background.blue > DarkColors.background.red)
    }

    @Test
    fun `the primary colour stands out from their background in both modes`() {
        listOf(LightColors, DarkColors).forEach {
            assertTrue(contrast(it.primary, it.background) >= AA_UI)
        }
    }
}
