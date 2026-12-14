package dev.kipkit.launcher.scheduler

import dev.kipkit.launcher.runtime.AppKeyValueStore
import dev.kipkit.launcher.runtime.TaskHostCalls
import dev.kipkit.launcher.runtime.notify.NotificationBackend
import dev.kipkit.launcher.runtime.notify.NotifyRateLimiter
import dev.kipkit.launcher.runtime.notify.ScheduleRequest
import dev.kipkit.launcher.runtime.notify.ScheduledEntry
import okhttp3.OkHttpClient

class MemoryStore : AppKeyValueStore {
    val values = mutableMapOf<Pair<String, String>, String>()

    override suspend fun get(
        appId: String,
        key: String,
    ): String? = values[appId to key]

    override suspend fun set(
        appId: String,
        key: String,
        jsonValue: String,
    ) {
        values[appId to key] = jsonValue
    }

    override suspend fun delete(
        appId: String,
        key: String,
    ) {
        values.remove(appId to key)
    }

    override suspend fun keys(
        appId: String,
        prefix: String,
    ): List<String> =
        values.keys
            .filter { it.first == appId && it.second.startsWith(prefix) }
            .map { it.second }
            .sorted()

    override suspend fun clear(appId: String) {
        values.keys.removeAll { it.first == appId }
    }
}

class RecordingNotifications(
    private val enabled: Boolean = true,
) : NotificationBackend {
    val shown = mutableListOf<Triple<String, String, String>>()
    private val limiter = NotifyRateLimiter()

    override fun areNotificationsEnabled(): Boolean = enabled

    override fun takePermissionPromptDue(): Boolean = error("a background task must never trigger the permission prompt")

    override fun canScheduleExact(): Boolean = false

    override fun tryAcquireNotifySlot(appId: String): Boolean = limiter.tryAcquire(appId)

    override suspend fun show(
        appId: String,
        title: String,
        body: String,
        tag: String?,
    ) {
        shown += Triple(appId, title, body)
    }

    override suspend fun schedule(
        appId: String,
        request: ScheduleRequest,
        allowExact: Boolean,
    ): Boolean = false

    override suspend fun cancel(
        appId: String,
        id: String,
    ) = Unit

    override suspend fun scheduled(appId: String): List<ScheduledEntry> = emptyList()
}

fun callsFor(
    appId: String,
    store: MemoryStore,
    notifications: NotificationBackend,
    permissions: Set<String>? = setOf("background", "notifications"),
) = TaskHostCalls(appId, store, notifications) { permissions }

fun engine(
    limits: TaskLimits = TaskLimits(),
    client: OkHttpClient = OkHttpClient(),
) = TaskEngine(client, limits)

fun job(
    script: String,
    lastRun: Long? = null,
) = TaskJob("check", script, nowMillis = 1_700_000_000_000, lastRunMillis = lastRun)
