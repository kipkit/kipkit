package dev.kipkit.launcher.coreregistry

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal

private const val MAX_SAFE_INTEGER = 9_007_199_254_740_992L
private const val HEX_ESCAPE_WIDTH = 4

private fun canonicalNumber(literal: String): String {
    val integer =
        literal
            .toBigDecimalOrNull()
            ?.takeIf { it.stripTrailingZeros().scale() <= 0 && it.abs() < BigDecimal.valueOf(MAX_SAFE_INTEGER) }
    // Other numbers are kept as written: JSON.stringify already emits the JCS form for them.
    return integer?.toBigInteger()?.toString() ?: literal
}

private fun StringBuilder.appendString(value: String) {
    append('"')
    for (char in value) {
        when {
            char == '"' -> append("\\\"")
            char == '\\' -> append("\\\\")
            char == '\b' -> append("\\b")
            char == '\t' -> append("\\t")
            char == '\n' -> append("\\n")
            char == '\u000C' -> append("\\f")
            char == '\r' -> append("\\r")
            char < ' ' -> append("\\u").append(char.code.toString(16).padStart(HEX_ESCAPE_WIDTH, '0'))
            else -> append(char)
        }
    }
    append('"')
}

private fun StringBuilder.appendValue(element: JsonElement) {
    when (element) {
        is JsonNull -> append("null")
        is JsonPrimitive -> if (element.isString) appendString(element.content) else append(canonicalNumber(element.content))
        is JsonArray -> appendArray(element)
        is JsonObject -> appendObject(element)
    }
}

private fun StringBuilder.appendArray(array: JsonArray) {
    append('[')
    array.forEachIndexed { index, item ->
        if (index > 0) append(',')
        appendValue(item)
    }
    append(']')
}

private fun StringBuilder.appendObject(obj: JsonObject) {
    append('{')
    obj.entries.sortedBy { it.key }.forEachIndexed { index, (key, item) ->
        if (index > 0) append(',')
        appendString(key)
        append(':')
        appendValue(item)
    }
    append('}')
}

/**
 * JSON Canonicalization Scheme, https://www.rfc-editor.org/rfc/rfc8785: sorted keys (UTF-16 order),
 * no whitespace, minimal string escapes. Enough for JSON written by `JSON.stringify`.
 */
internal fun canonicalJson(element: JsonElement): String = StringBuilder().also { it.appendValue(element) }.toString()
