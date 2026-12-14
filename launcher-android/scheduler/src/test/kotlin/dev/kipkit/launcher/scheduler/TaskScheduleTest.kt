package dev.kipkit.launcher.scheduler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class TaskScheduleTest {
    private val madrid = ZoneId.of("Europe/Madrid")

    @Test
    fun `every is read as minutes, hours or days, and at only goes with days`() {
        assertEquals(TaskPlan.Interval(30), planOf("30m", null))
        assertEquals(TaskPlan.Interval(120), planOf("2h", null))
        assertEquals(TaskPlan.Interval(2880), planOf("2d", null))
        assertEquals(TaskPlan.DailyAt(LocalTime.of(8, 30), 1), planOf("1d", "08:30"))
        assertNull(planOf("1h", "08:30"))
        assertNull(planOf("0m", null))
        assertNull(planOf("x", null))
        assertNull(planOf("1d", "25:00"))
    }

    @Test
    fun `the first daily run is today if the time is ahead, else tomorrow`() {
        val plan = TaskPlan.DailyAt(LocalTime.of(8, 0), 1)

        assertEquals(Duration.ofHours(2), firstDailyDelay(plan, ZonedDateTime.of(2026, 12, 15, 6, 0, 0, 0, madrid)))
        assertEquals(Duration.ofHours(22), firstDailyDelay(plan, ZonedDateTime.of(2026, 12, 15, 10, 0, 0, 0, madrid)))
    }

    @Test
    fun `SEC-BG-03 five failures in a row switch the task off, a success starts the count again`() {
        var state = RunState(0, true)
        repeat(4) { state = stateAfterRun(state.failures, succeeded = false) }
        assertTrue(state.enabled)
        assertEquals(4, state.failures)

        assertEquals(RunState(0, true), stateAfterRun(state.failures, succeeded = true))
        assertFalse(stateAfterRun(state.failures, succeeded = false).enabled)
    }
}
