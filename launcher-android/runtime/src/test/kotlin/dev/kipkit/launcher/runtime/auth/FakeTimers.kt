package dev.kipkit.launcher.runtime.auth

/** Timers that fire only when a test moves the clock. */
internal class FakeTimers : AuthTimers {
    private class Pending(
        val at: Long,
        val action: () -> Unit,
    ) {
        var cancelled = false
    }

    private var now = 0L
    private val pending = mutableListOf<Pending>()

    val activeCount: Int get() = pending.count { !it.cancelled }

    override fun after(
        delayMillis: Long,
        action: () -> Unit,
    ): AuthTimer {
        val timer = Pending(now + delayMillis, action)
        pending += timer
        return AuthTimer { timer.cancelled = true }
    }

    fun advance(millis: Long) {
        now += millis
        while (true) {
            val due = pending.filter { !it.cancelled && it.at <= now }.minByOrNull { it.at } ?: return
            due.cancelled = true
            due.action()
        }
    }
}
