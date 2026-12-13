package dev.kipkit.launcher.runtime.notify

import dev.kipkit.launcher.runtime.QuotaExceededException

internal const val NOW_MILLIS = 1_797_156_000_000L // 2026-12-13T10:00:00Z

internal class FakeNotifications : NotificationBackend {
    class Shown(
        val appId: String,
        val title: String,
        val body: String,
        val tag: String?,
    )

    var isEnabled = true
    var isPromptDue = false
    var canExact = false
    var now = NOW_MILLIS
    val shown = mutableListOf<Shown>()
    val stored = linkedMapOf<Pair<String, String>, ScheduleRequest>()
    val exactAllowed = mutableListOf<Boolean>()
    private val limiter = NotifyRateLimiter { now }

    override fun areNotificationsEnabled(): Boolean = isEnabled

    override fun takePermissionPromptDue(): Boolean = isPromptDue.also { isPromptDue = false }

    override fun canScheduleExact(): Boolean = canExact

    override fun tryAcquireNotifySlot(appId: String): Boolean = limiter.tryAcquire(appId)

    override suspend fun show(
        appId: String,
        title: String,
        body: String,
        tag: String?,
    ) {
        shown += Shown(appId, title, body, tag)
    }

    override suspend fun schedule(
        appId: String,
        request: ScheduleRequest,
        allowExact: Boolean,
    ): Boolean {
        val isReplacing = (appId to request.id) in stored
        if (!isWithinScheduleQuota(stored.keys.count { it.first == appId }, isReplacing)) throw QuotaExceededException()
        stored[appId to request.id] = request
        exactAllowed += allowExact
        return allowExact && canExact
    }

    override suspend fun cancel(
        appId: String,
        id: String,
    ) {
        stored.remove(appId to id)
    }

    override suspend fun scheduled(appId: String): List<ScheduledEntry> =
        stored.filterKeys { it.first == appId }.values.map { ScheduledEntry(it.id, it.atMillis, it.repeat, it.title, it.body) }
}
