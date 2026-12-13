package dev.kipkit.launcher.runtime

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// docs/specs/sdk-api.md#bridge-protocol
internal const val PROTOCOL_VERSION = 1
internal const val MAX_MESSAGE_BYTES = 1024 * 1024
internal const val MAX_REQUEST_ID_LENGTH = 128

/** Wire names are the enum names; docs/specs/sdk-api.md#error-codes. */
internal enum class HostErrorCode {
    E_NOT_SUPPORTED,
    E_PERMISSION_DENIED,
    E_INVALID_ARGUMENT,
    E_QUOTA_EXCEEDED,
    E_RATE_LIMITED,
    E_CANCELLED,
    E_INTERNAL,
}

internal class BridgeException(
    val code: HostErrorCode,
    message: String,
) : Exception(message)

internal fun successReply(
    id: String,
    result: JsonElement?,
): String =
    buildJsonObject {
        put("v", PROTOCOL_VERSION)
        put("id", id)
        put("ok", true)
        if (result != null) put("r", result)
    }.toString()

internal fun errorReply(
    id: String,
    code: HostErrorCode,
    message: String,
): String =
    buildJsonObject {
        put("v", PROTOCOL_VERSION)
        put("id", id)
        put("ok", false)
        put(
            "e",
            buildJsonObject {
                put("code", code.name)
                put("message", message)
            },
        )
    }.toString()

internal fun JsonObject.stringOrNull(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

/** A host-to-app event (`resume`, `pause`); docs/specs/sdk-api.md#bridge-protocol. */
internal fun eventMessage(name: String): String =
    buildJsonObject {
        put("v", PROTOCOL_VERSION)
        put("ev", name)
    }.toString()
