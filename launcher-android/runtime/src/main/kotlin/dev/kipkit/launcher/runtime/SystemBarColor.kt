package dev.kipkit.launcher.runtime

import kotlin.math.pow

private const val MAX_COLOR_CHARACTERS = 64
private const val MAX_SCRIPT_RESULT_CHARACTERS = 512
private const val OPAQUE = 0xFF shl 24
private const val CHANNEL_MAX = 255
private const val BYTE_BITS = 8
private const val LIGHT_LUMINANCE = 0.179
private const val CANDIDATE_SEPARATOR = '|'

private const val DARK_THEME_COLOR = 0xFF121212.toInt()
private const val LIGHT_THEME_COLOR = 0xFFFFFFFF.toInt()

/** The colour behind the system bars when the page gives none: follows the system dark or light theme. */
internal fun systemThemeColor(isNight: Boolean): Int = if (isNight) DARK_THEME_COLOR else LIGHT_THEME_COLOR

/** Candidates in priority order: `theme-color`, then the computed background of `body` and of `html`. Returns text only. */
internal const val PAGE_COLOR_SCRIPT =
    "(function(){var m=document.querySelector('meta[name=\"theme-color\"]');var c=[m?m.content:''];" +
        "[document.body,document.documentElement].forEach(function(e){c.push(e?getComputedStyle(e).backgroundColor:'')});" +
        "return c.join('|')})()"

private val HEX = Regex("^#([0-9a-fA-F]{3}|[0-9a-fA-F]{6})$")
private val NUMBER = "(\\d{1,3}(?:\\.\\d+)?)"
private val FUNCTIONAL =
    Regex(
        "^rgba?\\(\\s*$NUMBER\\s*[,\\s]\\s*$NUMBER\\s*[,\\s]\\s*$NUMBER\\s*(?:[,/]\\s*(\\d*\\.?\\d+)(%?)\\s*)?\\)$",
        RegexOption.IGNORE_CASE,
    )

/** An opaque ARGB colour from `#rgb`, `#rrggbb`, `rgb()` or `rgba()`; `null` for anything else and for fully transparent colours. */
internal fun parseCssColor(text: String): Int? {
    val value = text.trim()
    if (value.length > MAX_COLOR_CHARACTERS) return null
    return parseHex(value) ?: parseFunctional(value)
}

private fun parseHex(value: String): Int? {
    val digits = HEX.matchEntire(value)?.groupValues?.get(1) ?: return null
    val full = if (digits.length == 3) digits.map { "$it$it" }.joinToString("") else digits
    return OPAQUE or full.toInt(radix = 16)
}

private fun parseFunctional(value: String): Int? {
    val match = FUNCTIONAL.matchEntire(value) ?: return null
    val (red, green, blue, alpha, percent) = match.destructured
    if (isTransparent(alpha, percent)) return null
    return OPAQUE or (channel(red) shl 2 * BYTE_BITS) or (channel(green) shl BYTE_BITS) or channel(blue)
}

private fun isTransparent(
    alpha: String,
    percent: String,
): Boolean {
    val number = alpha.toDoubleOrNull() ?: return false
    return number == 0.0 && (percent.isEmpty() || percent == "%")
}

private fun channel(text: String): Int = text.toDouble().toInt().coerceIn(0, CHANNEL_MAX)

/** The colour for the system bars from the raw result of [PAGE_COLOR_SCRIPT] (`evaluateJavascript` hands it back JSON-quoted). */
internal fun pageColorFrom(scriptResult: String?): Int? {
    if (scriptResult == null || scriptResult.length > MAX_SCRIPT_RESULT_CHARACTERS) return null
    return scriptResult
        .removeSurrounding("\"")
        .split(CANDIDATE_SEPARATOR)
        .firstNotNullOfOrNull(::parseCssColor)
}

/** `true` for light backgrounds, which need dark bar icons. */
internal fun isLightColor(argb: Int): Boolean {
    val red = linear((argb shr 2 * BYTE_BITS) and CHANNEL_MAX)
    val green = linear((argb shr BYTE_BITS) and CHANNEL_MAX)
    val blue = linear(argb and CHANNEL_MAX)
    return 0.2126 * red + 0.7152 * green + 0.0722 * blue > LIGHT_LUMINANCE
}

private fun linear(channel: Int): Double {
    val unit = channel / CHANNEL_MAX.toDouble()
    return if (unit <= 0.04045) unit / 12.92 else ((unit + 0.055) / 1.055).pow(2.4)
}
