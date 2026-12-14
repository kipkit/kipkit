package dev.kipkit.launcher.scheduler

import dev.kipkit.launcher.runtime.TaskCallResult
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The JSON text a host call returns to the task's JavaScript: `{ok: true, value}` or `{ok: false, code, message}`. */
internal fun okEnvelope(value: JsonElement?): String =
    buildJsonObject {
        put("ok", true)
        put("value", value ?: JsonNull)
    }.toString()

internal fun errorEnvelope(
    code: String,
    message: String,
): String =
    buildJsonObject {
        put("ok", false)
        put("code", code)
        put("message", message)
    }.toString()

internal fun envelopeOf(result: TaskCallResult): String =
    if (result.isOk) {
        okEnvelope(result.valueJson?.let { Json.parseToJsonElement(it) })
    } else {
        errorEnvelope(result.code.orEmpty(), result.message)
    }
