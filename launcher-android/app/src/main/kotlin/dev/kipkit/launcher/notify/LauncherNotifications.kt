package dev.kipkit.launcher.notify

import android.content.Context
import android.os.Build
import dev.kipkit.launcher.runtime.InstalledApp
import dev.kipkit.launcher.runtime.notify.DeviceTime
import dev.kipkit.launcher.runtime.notify.NotificationBackend
import dev.kipkit.launcher.runtime.notify.NotifyRateLimiter
import dev.kipkit.launcher.runtime.notify.Reregistration
import dev.kipkit.launcher.runtime.notify.ScheduleRequest
import dev.kipkit.launcher.runtime.notify.ScheduledEntry
import dev.kipkit.launcher.runtime.notify.firableRow
import dev.kipkit.launcher.runtime.notify.firstOccurrenceAfter
import dev.kipkit.launcher.runtime.notify.planReregistration
import dev.kipkit.launcher.storage.AppRepository
import dev.kipkit.launcher.storage.ScheduleRepository
import dev.kipkit.launcher.storage.StoredSchedule
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger

private const val PERMISSION_EXACT = "notifications.exact"
private const val STALE_ALARM_MARGIN_MILLIS = 60_000L

/**
 * Notifications and scheduled notifications for the whole launcher (docs/specs/launcher-android.md#notifications-and-tasks).
 * Alarms, boot and launcher start all end up in [fire] and [reregisterAll], which run one at a time so a schedule never fires twice.
 */
class LauncherNotifications(
    context: Context,
    private val apps: AppRepository,
    private val schedules: ScheduleRepository,
    private val time: DeviceTime = DeviceTime(),
) : NotificationBackend {
    private val alarms = AlarmScheduler(context)
    private val publisher = NotificationPublisher(context, apps)
    private val promptRecord = PermissionPromptRecord(context)
    private val limiter = NotifyRateLimiter(time::nowMillis)
    private val untaggedIds = AtomicInteger((time.nowMillis() / MILLIS_PER_SECOND).toInt())
    private val serial = Mutex()

    override fun areNotificationsEnabled(): Boolean = publisher.areEnabled()

    override fun takePermissionPromptDue(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && promptRecord.takeOnce()

    /** Right after an install of an app that declares `notifications`: `true` when the system prompt should be shown now. */
    fun isPromptDueAfterInstall(): Boolean = !areNotificationsEnabled() && takePermissionPromptDue()

    override fun canScheduleExact(): Boolean = alarms.canScheduleExact()

    override fun tryAcquireNotifySlot(appId: String): Boolean = limiter.tryAcquire(appId)

    override suspend fun show(
        appId: String,
        title: String,
        body: String,
        tag: String?,
    ) {
        if (tag == null) {
            publisher.show(appId, title, body, "$appId|n", untaggedIds.getAndIncrement())
        } else {
            publisher.show(appId, title, body, "$appId|tag|$tag", 0)
        }
    }

    override suspend fun schedule(
        appId: String,
        request: ScheduleRequest,
        allowExact: Boolean,
    ): Boolean =
        serial.withLock {
            schedules.put(StoredSchedule(appId, request.id, request.atMillis, request.repeat, request.title, request.body))
            alarms.register(appId, request.id, request.atMillis, allowExact)
        }

    override suspend fun cancel(
        appId: String,
        id: String,
    ) = serial.withLock {
        schedules.delete(appId, id)
        alarms.cancel(appId, id)
    }

    override suspend fun scheduled(appId: String): List<ScheduledEntry> =
        schedules.list(appId).map { ScheduledEntry(it.id, it.atMillis, it.repeat, it.title, it.body) }

    /** An alarm went off. Shows the schedule if it is still valid, then reschedules it (repeat) or deletes it (one-off). */
    suspend fun fire(
        appId: String,
        scheduleId: String,
    ) = serial.withLock {
        val app = apps.installedApp(appId)
        val row = firableRow(schedules.find(appId, scheduleId), app?.grantedPermissions)
        val now = time.nowMillis()
        // An alarm of an occurrence that already ran (the row has moved on) is stale.
        if (row == null || app == null || row.atMillis > now + STALE_ALARM_MARGIN_MILLIS) return@withLock
        deliver(row, app, row.repeat?.let { firstOccurrenceAfter(row.atMillis, it, now, time.zone()) })
    }

    /** Registers the alarm of every schedule again (launcher start, reboot, update): late by under 24 h fires once, older is skipped. */
    suspend fun reregisterAll() =
        serial.withLock {
            val now = time.nowMillis()
            for (stored in schedules.all()) {
                val app = apps.installedApp(stored.appId)
                val row = firableRow(stored, app?.grantedPermissions)
                if (row == null || app == null) continue
                when (val plan = planReregistration(row.atMillis, row.repeat, now, time.zone())) {
                    is Reregistration.Wait -> wait(row, app, plan.atMillis)
                    is Reregistration.FireNow -> deliver(row, app, plan.nextAtMillis)
                    Reregistration.Drop -> drop(row)
                }
            }
        }

    /** Cancels the alarms and removes the shown notifications of [appId]; with [deleteChannel] also its channel (uninstall). */
    suspend fun clear(
        appId: String,
        deleteChannel: Boolean,
    ) = serial.withLock {
        schedules.list(appId).forEach { alarms.cancel(appId, it.id) }
        publisher.removeShown(appId)
        if (deleteChannel) publisher.deleteChannel(appId)
    }

    private suspend fun deliver(
        row: StoredSchedule,
        app: InstalledApp,
        nextAtMillis: Long?,
    ) {
        publisher.show(row.appId, row.title, row.body, "${row.appId}|s|${row.id}", 0)
        if (nextAtMillis == null) drop(row) else wait(row, app, nextAtMillis)
    }

    private suspend fun wait(
        row: StoredSchedule,
        app: InstalledApp,
        atMillis: Long,
    ) {
        if (atMillis != row.atMillis) schedules.moveTo(row.appId, row.id, atMillis)
        alarms.register(row.appId, row.id, atMillis, PERMISSION_EXACT in app.grantedPermissions)
    }

    private suspend fun drop(row: StoredSchedule) {
        schedules.delete(row.appId, row.id)
        alarms.cancel(row.appId, row.id)
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1000L
    }
}
