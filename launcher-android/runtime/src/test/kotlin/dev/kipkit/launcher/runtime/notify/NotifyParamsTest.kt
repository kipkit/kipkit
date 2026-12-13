package dev.kipkit.launcher.runtime.notify

import dev.kipkit.launcher.runtime.BridgeException
import dev.kipkit.launcher.runtime.HostErrorCode
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.ZoneId

private val MADRID = ZoneId.of("Europe/Madrid")
private const val HOUR = 60L * 60 * 1000
private const val DAY = 24 * HOUR

class NotifyParamsTest {
    private val time = DeviceTime({ NOW_MILLIS }, { MADRID })

    private fun schedule(json: String): ScheduleRequest = parseScheduleParams(Json.parseToJsonElement(json), time)

    private fun notify(json: String): NotifyContent = parseNotifyParams(Json.parseToJsonElement(json))

    private fun assertInvalid(block: () -> Unit) {
        val failure = assertThrows(BridgeException::class.java, block)
        assertEquals(HostErrorCode.E_INVALID_ARGUMENT, failure.code)
    }

    private fun localMillis(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ): Long =
        LocalDateTime
            .of(year, month, day, hour, minute)
            .atZone(MADRID)
            .toInstant()
            .toEpochMilli()

    @Test
    fun `at without an offset is local time in the device zone`() {
        val request = schedule("""{"id":"workout","at":"2026-12-13T19:00:00","title":"Workout"}""")

        assertEquals(localMillis(2026, 12, 13, 19, 0), request.atMillis)
    }

    @Test
    fun `at without seconds is accepted`() {
        assertEquals(localMillis(2026, 12, 13, 19, 30), schedule("""{"id":"a","at":"2026-12-13T19:30","title":"t"}""").atMillis)
    }

    @Test
    fun `at with an offset is that instant whatever the device zone`() {
        assertEquals(NOW_MILLIS + HOUR, schedule("""{"id":"a","at":"2026-12-13T11:00:00Z","title":"t"}""").atMillis)
        assertEquals(NOW_MILLIS + HOUR, schedule("""{"id":"a","at":"2026-12-13T06:00:00-05:00","title":"t"}""").atMillis)
    }

    @Test
    fun `at as epoch milliseconds is that instant`() {
        assertEquals(NOW_MILLIS + HOUR, schedule("""{"id":"a","at":${NOW_MILLIS + HOUR},"title":"t"}""").atMillis)
    }

    @Test
    fun `at that is not a time is invalid`() {
        listOf("\"tomorrow\"", "\"2026-12-13\"", "true", "1.5", "null", "[]", "{}", "\"\"", "-1", "99999999999999999").forEach {
            assertInvalid { schedule("""{"id":"a","at":$it,"title":"t"}""") }
        }
        assertInvalid { schedule("""{"id":"a","title":"t"}""") }
    }

    @Test
    fun `a one-off up to 60 seconds in the past is accepted and older is not`() {
        schedule("""{"id":"a","at":${NOW_MILLIS - 60_000},"title":"t"}""")

        assertInvalid { schedule("""{"id":"a","at":${NOW_MILLIS - 60_001},"title":"t"}""") }
    }

    @Test
    fun `a one-off up to 366 days ahead is accepted and further is not`() {
        schedule("""{"id":"a","at":${NOW_MILLIS + 366 * DAY},"title":"t"}""")

        assertInvalid { schedule("""{"id":"a","at":${NOW_MILLIS + 366 * DAY + 1},"title":"t"}""") }
    }

    @Test
    fun `a repeating at in the past moves to its next occurrence`() {
        val request = schedule("""{"id":"a","at":"2026-01-05T09:00:00","title":"t","repeat":"daily"}""")

        assertEquals(localMillis(2026, 12, 14, 9, 0), request.atMillis)
        assertEquals(Repeat.Daily, request.repeat)
        assertEquals(
            localMillis(2026, 12, 14, 9, 0),
            schedule("""{"id":"a","at":"2026-12-13T09:00:00","title":"t","repeat":"daily"}""").atMillis,
        )
    }

    @Test
    fun `a repeating at in the future is kept as it is`() {
        val request = schedule("""{"id":"a","at":"2026-12-20T09:00:00","title":"t","repeat":"weekly"}""")

        assertEquals(localMillis(2026, 12, 20, 9, 0), request.atMillis)
        assertEquals(Repeat.Weekly, request.repeat)
    }

    @Test
    fun `SEC-RT-16 schedule ids outside a-z 0-9 and dash up to 64 are invalid`() {
        schedule("""{"id":"${"a".repeat(64)}","at":$NOW_MILLIS,"title":"t"}""")

        listOf("", "A", "a b", "a_b", "a.b", "é", "a".repeat(65), "../x").forEach {
            assertInvalid { schedule("""{"id":"$it","at":$NOW_MILLIS,"title":"t"}""") }
        }
        assertInvalid { schedule("""{"id":5,"at":$NOW_MILLIS,"title":"t"}""") }
    }

    @Test
    fun `SEC-RT-16 text limits are title 80, body 240 and tag 64 characters`() {
        notify("""{"title":"${"t".repeat(80)}","body":"${"b".repeat(240)}","tag":"${"g".repeat(64)}"}""")

        assertInvalid { notify("""{"title":"${"t".repeat(81)}"}""") }
        assertInvalid { notify("""{"title":"t","body":"${"b".repeat(241)}"}""") }
        assertInvalid { notify("""{"title":"t","tag":"${"g".repeat(65)}"}""") }
        assertInvalid { schedule("""{"id":"a","at":$NOW_MILLIS,"title":"${"t".repeat(81)}"}""") }
        assertInvalid { schedule("""{"id":"a","at":$NOW_MILLIS,"title":"t","body":"${"b".repeat(241)}"}""") }
    }

    @Test
    fun `the limits count characters, not UTF-16 units`() {
        notify("""{"title":"${"\uD83D\uDE00".repeat(80)}"}""")

        assertInvalid { notify("""{"title":"${"\uD83D\uDE00".repeat(81)}"}""") }
    }

    @Test
    fun `SEC-RT-16 a notification needs a title and only knows title, body and tag`() {
        assertInvalid { notify("{}") }
        assertInvalid { notify("""{"title":""}""") }
        assertInvalid { notify("""{"title":5}""") }
        assertInvalid { notify("""{"title":"t","body":null}""") }
        assertInvalid { notify("""{"title":"t","tag":""}""") }
        assertInvalid { notify("""{"title":"t","icon":"x"}""") }
        assertInvalid { parseNotifyParams(null) }
        assertInvalid { notify("[]") }
    }

    @Test
    fun `a notification without body or tag has an empty body and no tag`() {
        val content = notify("""{"title":"hi"}""")

        assertEquals("", content.body)
        assertNull(content.tag)
    }

    @Test
    fun `SEC-RT-16 repeat is daily or weekly`() {
        assertInvalid { schedule("""{"id":"a","at":$NOW_MILLIS,"title":"t","repeat":"hourly"}""") }
        assertInvalid { schedule("""{"id":"a","at":$NOW_MILLIS,"title":"t","repeat":1}""") }
        assertInvalid { schedule("""{"id":"a","at":$NOW_MILLIS,"title":"t","extra":1}""") }
    }

    @Test
    fun `cancel takes exactly a valid id`() {
        assertEquals("workout", parseCancelParams(Json.parseToJsonElement("""{"id":"workout"}""")))
        assertInvalid { parseCancelParams(Json.parseToJsonElement("""{"id":"Bad Id"}""")) }
        assertInvalid { parseCancelParams(Json.parseToJsonElement("""{"id":"a","x":1}""")) }
        assertInvalid { parseCancelParams(null) }
    }
}
