package dev.kipkit.launcher.runtime.notify

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE

class NotifyRateLimiterTest {
    private var now = 1_000_000L
    private val limiter = NotifyRateLimiter { now }

    @Test
    fun `SEC-BG-04 the 21st notify within an hour is refused`() {
        repeat(MAX_NOTIFICATIONS_PER_HOUR) {
            assertTrue(limiter.tryAcquire("app.one"))
            now += MINUTE
        }

        assertFalse(limiter.tryAcquire("app.one"))
    }

    @Test
    fun `SEC-BG-04 the window rolls so a slot frees one hour after its call`() {
        val first = now
        repeat(MAX_NOTIFICATIONS_PER_HOUR) { assertTrue(limiter.tryAcquire("app.one")) }

        now = first + HOUR - 1
        assertFalse(limiter.tryAcquire("app.one"))
        now = first + HOUR
        assertTrue(limiter.tryAcquire("app.one"))
    }

    @Test
    fun `SEC-BG-04 each app has its own count`() {
        repeat(MAX_NOTIFICATIONS_PER_HOUR) { limiter.tryAcquire("app.one") }

        assertFalse(limiter.tryAcquire("app.one"))
        assertTrue(limiter.tryAcquire("app.two"))
    }

    @Test
    fun `refused calls do not extend the window`() {
        val first = now
        repeat(MAX_NOTIFICATIONS_PER_HOUR) { limiter.tryAcquire("app.one") }
        now = first + HOUR / 2
        repeat(5) { assertFalse(limiter.tryAcquire("app.one")) }

        now = first + HOUR
        assertTrue(limiter.tryAcquire("app.one"))
    }
}
