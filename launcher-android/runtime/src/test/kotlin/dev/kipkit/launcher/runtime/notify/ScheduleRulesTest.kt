package dev.kipkit.launcher.runtime.notify

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.ZoneId

private val MADRID = ZoneId.of("Europe/Madrid")
private const val HOUR = 60L * 60 * 1000
private const val DAY = 24 * HOUR

private fun madrid(
    year: Int,
    month: Int,
    day: Int,
    hour: Int,
    minute: Int = 0,
): Long =
    LocalDateTime
        .of(year, month, day, hour, minute)
        .atZone(MADRID)
        .toInstant()
        .toEpochMilli()

class ScheduleRulesTest {
    @Test
    fun `daily repeats keep the wall-clock time when the clocks go forward`() {
        val saturday = madrid(2026, 3, 28, 9)

        val next = firstOccurrenceAfter(saturday, Repeat.Daily, saturday, MADRID)
        val afterChange = firstOccurrenceAfter(next, Repeat.Daily, next, MADRID)

        assertEquals(madrid(2026, 3, 29, 9), next)
        assertEquals(madrid(2026, 3, 30, 9), afterChange)
        assertEquals(23 * HOUR, next - saturday)
    }

    @Test
    fun `daily repeats keep the wall-clock time when the clocks go back`() {
        val saturday = madrid(2026, 10, 24, 9)

        val next = firstOccurrenceAfter(saturday, Repeat.Daily, saturday, MADRID)

        assertEquals(madrid(2026, 10, 25, 9), next)
        assertEquals(25 * HOUR, next - saturday)
    }

    @Test
    fun `weekly repeats keep the wall-clock time across a DST change`() {
        val monday = madrid(2026, 3, 23, 8, 30)

        val next = firstOccurrenceAfter(monday, Repeat.Weekly, monday, MADRID)

        assertEquals(madrid(2026, 3, 30, 8, 30), next)
        assertEquals(7 * DAY - HOUR, next - monday)
    }

    @Test
    fun `an occurrence still in the future is its own first occurrence`() {
        val at = madrid(2026, 12, 14, 9)

        assertEquals(at, firstOccurrenceAfter(at, Repeat.Daily, at - 1, MADRID))
    }

    @Test
    fun `a repeat far in the past moves to the next occurrence after now without drifting`() {
        val start = madrid(2026, 1, 5, 19, 15)
        val now = madrid(2026, 12, 13, 10)

        assertEquals(madrid(2026, 12, 13, 19, 15), firstOccurrenceAfter(start, Repeat.Daily, now, MADRID))
        assertEquals(madrid(2026, 12, 14, 19, 15), firstOccurrenceAfter(start, Repeat.Weekly, now, MADRID))
    }

    @Test
    fun `a daily repeat that just fired moves to tomorrow`() {
        val at = madrid(2026, 12, 13, 19)

        assertEquals(madrid(2026, 12, 14, 19), firstOccurrenceAfter(at, Repeat.Daily, at + 5_000, MADRID))
    }

    @Test
    fun `a schedule in the future waits for its time`() {
        val now = madrid(2026, 12, 13, 10)
        val at = now + HOUR

        assertEquals(Reregistration.Wait(at), planReregistration(at, null, now, MADRID))
        assertEquals(Reregistration.Wait(at), planReregistration(at, Repeat.Daily, now, MADRID))
    }

    @Test
    fun `a one-off missed by under 24 hours fires once and is then done`() {
        val now = madrid(2026, 12, 13, 10)

        assertEquals(Reregistration.FireNow(null), planReregistration(now - 23 * HOUR, null, now, MADRID))
    }

    @Test
    fun `a one-off missed by 24 hours or more is dropped`() {
        val now = madrid(2026, 12, 13, 10)

        assertEquals(Reregistration.Drop, planReregistration(now - 24 * HOUR, null, now, MADRID))
        assertEquals(Reregistration.Drop, planReregistration(now - 40 * DAY, null, now, MADRID))
    }

    @Test
    fun `a repeat missed by under 24 hours fires once and moves to its next occurrence`() {
        val now = madrid(2026, 12, 13, 10)
        val missed = madrid(2026, 12, 13, 7)

        assertEquals(Reregistration.FireNow(madrid(2026, 12, 14, 7)), planReregistration(missed, Repeat.Daily, now, MADRID))
    }

    @Test
    fun `a repeat missed by 24 hours or more is skipped and waits for its next occurrence`() {
        val now = madrid(2026, 12, 13, 10)
        val missed = madrid(2026, 12, 10, 7)

        assertEquals(Reregistration.Wait(madrid(2026, 12, 14, 7)), planReregistration(missed, Repeat.Daily, now, MADRID))
    }

    @Test
    fun `SEC-STO-02 the 65th schedule of an app is over quota but replacing an id never is`() {
        assertTrue(isWithinScheduleQuota(MAX_SCHEDULES_PER_APP - 1, isReplacing = false))
        assertFalse(isWithinScheduleQuota(MAX_SCHEDULES_PER_APP, isReplacing = false))
        assertTrue(isWithinScheduleQuota(MAX_SCHEDULES_PER_APP, isReplacing = true))
    }

    @Test
    fun `SEC-RT-13 an alarm fires only for an installed app that holds notifications and has its row`() {
        val row = "row"

        assertEquals(row, firableRow(row, setOf("notifications")))
        assertEquals(row, firableRow(row, setOf("storage", "notifications", "notifications.exact")))
        assertNull(firableRow(row, setOf("auth")))
        assertNull(firableRow(row, emptySet()))
        assertNull(firableRow(row, null))
        assertNull(firableRow<String>(null, setOf("notifications")))
        assertNotNull(firableRow(row, setOf("notifications")))
    }
}
