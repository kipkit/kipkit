package dev.kipkit.launcher.runtime

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

// docs/specs/sdk-api.md#key-value-storage
internal const val MAX_KEY_BYTES = 256
internal const val MAX_VALUE_BYTES = 256 * 1024

internal class StorageEntry(
    val key: String,
    val jsonValue: String,
)

// Every parser throws BridgeException(E_INVALID_ARGUMENT) for anything outside its schema (SEC-RT-16).

internal fun parseKeyParams(params: JsonElement?): String = keyOf(objectOf(params, setOf("key")))

internal fun parseSetParams(params: JsonElement?): StorageEntry {
    val fields = objectOf(params, setOf("key", "value"))
    val value = fields["value"] ?: throw invalid("value is required")
    val json = value.toString()
    if (json.toByteArray().size > MAX_VALUE_BYTES) throw invalid("value exceeds $MAX_VALUE_BYTES bytes")
    return StorageEntry(keyOf(fields), json)
}

internal fun parsePrefixParams(params: JsonElement?): String {
    if (params == null || params is JsonNull) return ""
    val fields = objectOf(params, setOf("prefix"))
    if (!fields.containsKey("prefix")) return ""
    val prefix = fields.stringOrNull("prefix") ?: throw invalid("prefix must be a string")
    if (prefix.toByteArray().size > MAX_KEY_BYTES) throw invalid("prefix exceeds $MAX_KEY_BYTES bytes")
    return prefix
}

private fun keyOf(fields: JsonObject): String {
    if (!fields.containsKey("key")) throw invalid("key is required")
    val key = fields.stringOrNull("key") ?: throw invalid("key must be a string")
    if (key.isEmpty()) throw invalid("key must not be empty")
    if (key.toByteArray().size > MAX_KEY_BYTES) throw invalid("key exceeds $MAX_KEY_BYTES bytes")
    return key
}

internal fun objectOf(
    params: JsonElement?,
    allowedFields: Set<String>,
): JsonObject {
    val fields = params as? JsonObject ?: throw invalid("params must be an object")
    if ((fields.keys - allowedFields).isNotEmpty()) throw invalid("unknown parameter")
    return fields
}

internal fun invalid(message: String) = BridgeException(HostErrorCode.E_INVALID_ARGUMENT, message)
