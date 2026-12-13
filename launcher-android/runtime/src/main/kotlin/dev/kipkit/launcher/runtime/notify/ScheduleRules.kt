package dev.kipkit.launcher.runtime.notify

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// docs/specs/launcher-android.md#notifications-and-tasks
public const val MAX_SCHEDULES_PER_APP: Int = 64
internal const val MAX_PAST_MILLIS: Long = 60_000L
internal const val MAX_AHEAD_MILLIS: Long = 366L * 24 * 60 * 60 * 1000
internal const val MAX_LATE_MILLIS: Long = 24L * 60 * 60 * 1000
private const val PERMISSION_NOTIFICATIONS = "notifications"

/** Replacing an existing id never counts against the quota (SEC-STO-02). */
public fun isWithinScheduleQuota(
    existingCount: Int,
    isReplacing: Boolean,
): Boolean = isReplacing || existingCount < MAX_SCHEDULES_PER_APP

/** The first occurrence strictly after [afterMillis], keeping the local wall-clock time of [atMillis] across DST changes. */
public fun firstOccurrenceAfter(
    atMillis: Long,
    repeat: Repeat,
    afterMillis: Long,
    zone: ZoneId,
): Long {
    if (atMillis > afterMillis) return atMillis
    val anchor = LocalDateTime.ofInstant(Instant.ofEpochMilli(atMillis), zone)
    val afterDate = LocalDateTime.ofInstant(Instant.ofEpochMilli(afterMillis), zone).toLocalDate()
    var steps = ChronoUnit.DAYS.between(anchor.toLocalDate(), afterDate) / repeat.stepDays
    while (true) {
        val candidate =
            anchor
                .plusDays(steps * repeat.stepDays)
                .atZone(zone)
                .toInstant()
                .toEpochMilli()
        if (candidate > afterMillis) return candidate
        steps++
    }
}

/** What to do with one stored schedule when alarms are registered again (launcher start, reboot, update). */
public sealed interface Reregistration {
    /** Register an alarm at [atMillis]; the row moves there if it differs. */
    public data class Wait(
        val atMillis: Long,
    ) : Reregistration

    /** Missed by less than 24 h: show it once now, then the row moves to [nextAtMillis] (`null`: a one-off, delete it). */
    public data class FireNow(
        val nextAtMillis: Long?,
    ) : Reregistration

    /** A one-off missed by 24 h or more. */
    public data object Drop : Reregistration
}

public fun planReregistration(
    atMillis: Long,
    repeat: Repeat?,
    nowMillis: Long,
    zone: ZoneId,
): Reregistration {
    if (atMillis > nowMillis) return Reregistration.Wait(atMillis)
    val next = repeat?.let { firstOccurrenceAfter(atMillis, it, nowMillis, zone) }
    return when {
        nowMillis - atMillis < MAX_LATE_MILLIS -> Reregistration.FireNow(next)
        next != null -> Reregistration.Wait(next)
        else -> Reregistration.Drop
    }
}

/** An alarm fires only for an installed app that still holds `notifications` and whose row still exists; otherwise [row] is dropped. */
public fun <T : Any> firableRow(
    row: T?,
    grantedPermissions: Set<String>?,
): T? = row.takeIf { grantedPermissions != null && PERMISSION_NOTIFICATIONS in grantedPermissions }
