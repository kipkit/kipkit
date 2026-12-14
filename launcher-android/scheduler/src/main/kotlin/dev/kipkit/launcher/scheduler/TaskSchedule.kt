package dev.kipkit.launcher.scheduler

import java.time.Duration
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** After this many failed runs in a row a task is switched off and the user is told (SEC-BG-03). */
public const val MAX_CONSECUTIVE_FAILURES: Int = 5

private const val MINUTES_PER_HOUR = 60L
private const val MINUTES_PER_DAY = 24 * 60L

/** How Android should repeat a task: a fixed interval, or at a time of day every N days (manifest `at`). */
public sealed interface TaskPlan {
    /** WorkManager treats anything under 15 minutes as 15. */
    public data class Interval(
        val minutes: Long,
    ) : TaskPlan

    public data class DailyAt(
        val time: LocalTime,
        val everyDays: Long,
    ) : TaskPlan
}

/** `null` for text the manifest schema would not let through (`Nm`, `Nh`, `Nd`; `at` as `HH:MM` and only with days). */
public fun planOf(
    every: String,
    at: String?,
): TaskPlan? {
    val count = every.dropLast(1).toLongOrNull()?.takeIf { it > 0 } ?: return null
    val minutes =
        when (every.lastOrNull()) {
            'm' -> count
            'h' -> count * MINUTES_PER_HOUR
            'd' -> count * MINUTES_PER_DAY
            else -> return null
        }
    if (at == null) return TaskPlan.Interval(minutes)
    if (every.last() != 'd') return null
    val time = runCatching { LocalTime.parse(at) }.getOrNull() ?: return null
    return TaskPlan.DailyAt(time, count)
}

/** First run of a [TaskPlan.DailyAt]: today at the time if it is still ahead, else tomorrow. */
public fun firstDailyDelay(
    plan: TaskPlan.DailyAt,
    now: ZonedDateTime,
): Duration = Duration.between(now, atOrAfter(now.toLocalDate().atTime(plan.time).atZone(now.zone), now, 1))

private fun atOrAfter(
    candidate: ZonedDateTime,
    now: ZonedDateTime,
    stepDays: Long,
): ZonedDateTime = if (candidate.isAfter(now)) candidate else candidate.plusDays(stepDays)

/** The run counts and what to do about it: `enabled` goes false at [MAX_CONSECUTIVE_FAILURES] failures in a row. */
public data class RunState(
    val failures: Int,
    val enabled: Boolean,
)

public fun stateAfterRun(
    failuresBefore: Int,
    succeeded: Boolean,
): RunState {
    val failures = if (succeeded) 0 else failuresBefore + 1
    return RunState(failures, enabled = failures < MAX_CONSECUTIVE_FAILURES)
}

/** For tests and callers that only have a zone id. */
public fun zonedNow(
    millis: Long,
    zone: ZoneId,
): ZonedDateTime =
    java.time.Instant
        .ofEpochMilli(millis)
        .atZone(zone)
