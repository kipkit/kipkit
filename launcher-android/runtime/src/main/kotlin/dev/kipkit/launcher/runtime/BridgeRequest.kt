package dev.kipkit.launcher.runtime

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

internal class BridgeRequest(
    val id: String,
    val method: String,
    val params: JsonElement?,
)

internal sealed interface ParsedMessage {
    data class Request(
        val request: BridgeRequest,
    ) : ParsedMessage

    /** Well enough formed to answer with an error. */
    data class Malformed(
        val id: String,
        val reason: String,
    ) : ParsedMessage

    /** Not even an `id` to answer to: ignored. */
    data object Unanswerable : ParsedMessage
}

private val LEADING_ID = Regex("\"id\"\\s*:\\s*\"([^\"\\\\]{1,$MAX_REQUEST_ID_LENGTH})\"")
private const val ID_SEARCH_WINDOW = 512

/** Cheap `id` extraction for messages we refuse to parse (too large, queue full). */
internal fun extractRequestId(message: String): String? = LEADING_ID.find(message.take(ID_SEARCH_WINDOW))?.groupValues?.get(1)

internal fun isTooLarge(message: String): Boolean = message.length > MAX_MESSAGE_BYTES || message.toByteArray().size > MAX_MESSAGE_BYTES

internal fun parseBridgeMessage(message: String): ParsedMessage {
    val root =
        try {
            Json.parseToJsonElement(message)
        } catch (_: SerializationException) {
            return ParsedMessage.Unanswerable
        } catch (_: IllegalArgumentException) {
            return ParsedMessage.Unanswerable
        }
    val envelope = root as? JsonObject ?: return ParsedMessage.Unanswerable
    val id = envelope.stringOrNull("id")?.takeIf { it.length in 1..MAX_REQUEST_ID_LENGTH } ?: return ParsedMessage.Unanswerable
    val version = (envelope["v"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
    val method = envelope.stringOrNull("m")
    return when {
        version != PROTOCOL_VERSION -> ParsedMessage.Malformed(id, "unsupported protocol version")
        method == null -> ParsedMessage.Malformed(id, "method missing")
        else -> ParsedMessage.Request(BridgeRequest(id, method, envelope["p"]))
    }
}
