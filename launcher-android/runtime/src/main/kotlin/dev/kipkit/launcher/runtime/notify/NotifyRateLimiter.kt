package dev.kipkit.launcher.runtime.notify

// docs/specs/launcher-android.md#notifications-and-tasks: 20 per rolling hour per app, in memory.
public const val MAX_NOTIFICATIONS_PER_HOUR: Int = 20
private const val WINDOW_MILLIS = 60L * 60 * 1000

/** Rolling-hour limit of `host.notify` calls per app (SEC-BG-04). */
public class NotifyRateLimiter(
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private val calls = mutableMapOf<String, ArrayDeque<Long>>()

    @Synchronized
    public fun tryAcquire(appId: String): Boolean {
        val now = nowMillis()
        val window = calls.getOrPut(appId) { ArrayDeque() }
        while (window.isNotEmpty() && now - window.first() >= WINDOW_MILLIS) window.removeFirst()
        if (window.size >= MAX_NOTIFICATIONS_PER_HOUR) return false
        window.addLast(now)
        return true
    }
}
