package dev.kipkit.launcher.runtime.notify

import java.time.ZoneId

public enum class Repeat(
    public val wireName: String,
    internal val stepDays: Int,
) {
    Daily("daily", 1),
    Weekly("weekly", 7),
    ;

    public companion object {
        public fun fromWireName(name: String): Repeat? = entries.firstOrNull { it.wireName == name }
    }
}

/** A validated `host.schedule` call. [atMillis] is already the first occurrence that is not in the past. */
public data class ScheduleRequest(
    val id: String,
    val atMillis: Long,
    val repeat: Repeat?,
    val title: String,
    val body: String,
)

/** What `host.scheduled()` reports: [atMillis] is the next time the notification fires. */
public data class ScheduledEntry(
    val id: String,
    val atMillis: Long,
    val repeat: Repeat?,
    val title: String,
    val body: String,
)

/** Wall clock and zone of the device, read on every use so a zone change is picked up. */
public class DeviceTime(
    private val millis: () -> Long = System::currentTimeMillis,
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
) {
    public fun nowMillis(): Long = millis()

    public fun zone(): ZoneId = zoneId()
}

/** What the launcher does for `host.notify`, `host.schedule`, `host.cancel` and `host.scheduled` (docs/specs/launcher-android.md#notifications-and-tasks). */
public interface NotificationBackend {
    /** The Android notification permission and the user's own switch for the launcher. */
    public fun areNotificationsEnabled(): Boolean

    /** `true` once, when notifications are off and the system prompt was never shown; the caller then shows it. */
    public fun takePermissionPromptDue(): Boolean

    /** `AlarmManager.canScheduleExactAlarms()`. */
    public fun canScheduleExact(): Boolean

    /** Counts one `notify` of [appId] against its rolling hour; `false` when it is over the limit (SEC-BG-04). */
    public fun tryAcquireNotifySlot(appId: String): Boolean

    public suspend fun show(
        appId: String,
        title: String,
        body: String,
        tag: String?,
    )

    /** Stores the schedule and registers its alarm; [allowExact] is the `notifications.exact` grant. Returns whether the alarm is exact. */
    public suspend fun schedule(
        appId: String,
        request: ScheduleRequest,
        allowExact: Boolean,
    ): Boolean

    public suspend fun cancel(
        appId: String,
        id: String,
    )

    public suspend fun scheduled(appId: String): List<ScheduledEntry>
}

/** What the bridge of one app needs for notifications. [promptForPermission] shows the system permission prompt. */
internal class NotificationPort(
    val backend: NotificationBackend,
    val time: DeviceTime,
    val promptForPermission: () -> Unit,
)

/** What the page may call, from the launcher's own state when the page loaded (docs/specs/sdk-api.md#capabilities). */
internal class NotificationSupport(
    val isEnabled: Boolean,
    val canScheduleExact: Boolean,
)
