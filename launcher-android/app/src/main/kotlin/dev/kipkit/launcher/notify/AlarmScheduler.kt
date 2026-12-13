package dev.kipkit.launcher.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build

internal const val EXTRA_APP_ID = "dev.kipkit.launcher.notify.APP_ID"
internal const val EXTRA_SCHEDULE_ID = "dev.kipkit.launcher.notify.SCHEDULE_ID"
private const val ALARM_SCHEME = "kipkit-alarm"

/** Alarms for scheduled notifications. The intent carries only the ids; the content is read from the database when it fires. */
internal class AlarmScheduler(
    private val context: Context,
) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    /** Inexact (`setAndAllowWhileIdle`) unless [allowExact] and Android allows exact alarms; returns whether the alarm is exact. */
    fun register(
        appId: String,
        scheduleId: String,
        atMillis: Long,
        allowExact: Boolean,
    ): Boolean {
        val target = pendingIntent(appId, scheduleId)
        if (allowExact && canScheduleExact()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, target)
                return true
            } catch (_: SecurityException) {
                // The exact-alarm permission was withdrawn after the check: fall back to the inexact alarm.
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, target)
        return false
    }

    fun cancel(
        appId: String,
        scheduleId: String,
    ) = alarms.cancel(pendingIntent(appId, scheduleId))

    // Alarm identity is the intent's data (extras do not count), so every app and schedule id gets its own alarm.
    private fun pendingIntent(
        appId: String,
        scheduleId: String,
    ): PendingIntent {
        val intent =
            Intent(context, AlarmReceiver::class.java)
                .setData(Uri.fromParts(ALARM_SCHEME, "$appId/$scheduleId", null))
                .putExtra(EXTRA_APP_ID, appId)
                .putExtra(EXTRA_SCHEDULE_ID, scheduleId)
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
