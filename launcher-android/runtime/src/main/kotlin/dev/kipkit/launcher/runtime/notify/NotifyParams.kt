package dev.kipkit.launcher.runtime.notify

import dev.kipkit.launcher.runtime.invalid
import dev.kipkit.launcher.runtime.objectOf
import dev.kipkit.launcher.runtime.stringOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

// docs/specs/sdk-api.md#notifications
internal const val MAX_TITLE_CHARS = 80
internal const val MAX_BODY_CHARS = 240
internal const val MAX_TAG_CHARS = 64
private const val MAX_AT_TEXT_CHARS = 64
private const val MAX_EPOCH_MILLIS = 253_402_300_799_999L
private val SCHEDULE_ID = Regex("^[a-z0-9-]{1,64}$")

internal class NotifyContent(
    val title: String,
    val body: String,
    val tag: String?,
)

// Every parser throws BridgeException(E_INVALID_ARGUMENT) for anything outside its schema (SEC-RT-16).

internal fun parseNotifyParams(params: JsonElement?): NotifyContent {
    val fields = objectOf(params, setOf("title", "body", "tag"))
    return NotifyContent(
        title = requiredText(fields, "title", MAX_TITLE_CHARS),
        body = optionalText(fields, "body", MAX_BODY_CHARS).orEmpty(),
        tag = optionalText(fields, "tag", MAX_TAG_CHARS)?.also { if (it.isEmpty()) throw invalid("tag must not be empty") },
    )
}

internal fun parseCancelParams(params: JsonElement?): String = scheduleIdOf(objectOf(params, setOf("id")))

internal fun parseScheduleParams(
    params: JsonElement?,
    time: DeviceTime,
): ScheduleRequest {
    val fields = objectOf(params, setOf("id", "at", "title", "body", "repeat"))
    val repeat =
        optionalText(fields, "repeat", MAX_TAG_CHARS)?.let {
            Repeat.fromWireName(it)
                ?: throw invalid("repeat must be daily or weekly")
        }
    val requestedAt = parseAt(fields["at"], time.zone())
    return ScheduleRequest(
        id = scheduleIdOf(fields),
        atMillis = resolveAt(requestedAt, repeat, time),
        repeat = repeat,
        title = requiredText(fields, "title", MAX_TITLE_CHARS),
        body = optionalText(fields, "body", MAX_BODY_CHARS).orEmpty(),
    )
}

/** A one-off in the past (over 60 s) or over 366 days ahead is invalid; a repeating one in the past moves to its next occurrence. */
private fun resolveAt(
    atMillis: Long,
    repeat: Repeat?,
    time: DeviceTime,
): Long {
    val now = time.nowMillis()
    if (repeat != null) return firstOccurrenceAfter(atMillis, repeat, now, time.zone())
    if (atMillis < now - MAX_PAST_MILLIS) throw invalid("at is in the past")
    if (atMillis - now > MAX_AHEAD_MILLIS) throw invalid("at is more than 366 days ahead")
    return atMillis
}

private fun parseAt(
    value: JsonElement?,
    zone: java.time.ZoneId,
): Long {
    val primitive = value as? JsonPrimitive ?: throw invalid("at is required")
    val millis = if (primitive.isString) parseIsoAt(primitive.content, zone) else primitive.longOrNull ?: throw invalid("at must be a time")
    if (millis !in 0..MAX_EPOCH_MILLIS) throw invalid("at is out of range")
    return millis
}

private fun parseIsoAt(
    text: String,
    zone: java.time.ZoneId,
): Long {
    if (text.length > MAX_AT_TEXT_CHARS) throw invalid("at is not an ISO 8601 time")
    return try {
        when (val parsed = DateTimeFormatter.ISO_DATE_TIME.parseBest(text, OffsetDateTime::from, LocalDateTime::from)) {
            is OffsetDateTime -> parsed.toInstant().toEpochMilli()
            is LocalDateTime -> parsed.atZone(zone).toInstant().toEpochMilli()
            else -> throw invalid("at is not an ISO 8601 time")
        }
    } catch (_: DateTimeParseException) {
        throw invalid("at is not an ISO 8601 time")
    } catch (_: DateTimeException) {
        throw invalid("at is out of range")
    } catch (_: ArithmeticException) {
        throw invalid("at is out of range")
    }
}

private fun scheduleIdOf(fields: JsonObject): String {
    val id = fields.stringOrNull("id") ?: throw invalid("id must be a string")
    if (!SCHEDULE_ID.matches(id)) throw invalid("id must match [a-z0-9-]{1,64}")
    return id
}

private fun requiredText(
    fields: JsonObject,
    name: String,
    maxChars: Int,
): String {
    val text = optionalText(fields, name, maxChars) ?: throw invalid("$name is required")
    if (text.isEmpty()) throw invalid("$name must not be empty")
    return text
}

private fun optionalText(
    fields: JsonObject,
    name: String,
    maxChars: Int,
): String? {
    if (!fields.containsKey(name)) return null
    val text = fields.stringOrNull(name) ?: throw invalid("$name must be a string")
    if (text.codePointCount(0, text.length) > maxChars) throw invalid("$name exceeds $maxChars characters")
    return text
}
