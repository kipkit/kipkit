package dev.kipkit.launcher.corepackage

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

internal fun decodeStrictUtf8(bytes: ByteArray): String? {
    val decoder =
        Charsets.UTF_8
            .newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
    return try {
        decoder.decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: CharacterCodingException) {
        null
    }
}

internal fun parseJson(content: ByteArray): JsonElement? {
    val text = decodeStrictUtf8(content) ?: return null
    return try {
        Json.parseToJsonElement(text)
    } catch (_: SerializationException) {
        null
    }
}
