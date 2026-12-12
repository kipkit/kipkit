package dev.kipkit.launcher.storage

// docs/specs/sdk-api.md#key-value-storage
internal const val MAX_KEY_BYTES = 256
internal const val MAX_VALUE_BYTES = 256 * 1024
internal const val MAX_TOTAL_BYTES = 10L * 1024 * 1024

internal fun utf8Size(text: String): Int = text.toByteArray(Charsets.UTF_8).size

/** Bytes a pair counts against the app quota. */
internal fun entryBytes(
    key: String,
    jsonValue: String,
): Int = utf8Size(key) + utf8Size(jsonValue)

/** True if writing [key] with [jsonValue] stays inside every limit, given the bytes the app uses in its other keys. */
internal fun isWithinLimits(
    key: String,
    jsonValue: String,
    otherKeysBytes: Long,
): Boolean =
    utf8Size(key) <= MAX_KEY_BYTES &&
        utf8Size(jsonValue) <= MAX_VALUE_BYTES &&
        otherKeysBytes + entryBytes(key, jsonValue) <= MAX_TOTAL_BYTES
