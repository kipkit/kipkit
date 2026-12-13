package dev.kipkit.launcher.runtime.auth

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AuthSessionsTest {
    private val timers = FakeTimers()
    private val sessions = AuthSessions(timers)

    private fun begin(
        appId: String = "app.one",
        seconds: Int = 300,
    ) = requireNotNull(sessions.begin(appId, seconds))

    private fun AuthSession.result(): AuthOutcome? = if (outcome.isCompleted) runBlocking { outcome.await() } else null

    @Test
    fun `SEC-RT-23 a second sign-in is refused while one is pending, even from another app`() {
        begin("app.one")

        assertNull(sessions.begin("app.one", 300))
        assertNull(sessions.begin("app.two", 300))
    }

    @Test
    fun `a new sign-in can start once the previous one ended`() {
        val first = begin()
        sessions.complete("http://127.0.0.1:1/?code=a")

        assertNotNull(sessions.begin("app.two", 300))
        assertEquals(AuthOutcome.Completed("http://127.0.0.1:1/?code=a"), first.result())
    }

    @Test
    fun `a callback completes the session and goes to its owner only`() {
        val session = begin("app.one")

        assertEquals("app.one", sessions.complete("dev.kipkit.launcher:/auth/callback?code=a"))
        assertEquals(AuthOutcome.Completed("dev.kipkit.launcher:/auth/callback?code=a"), session.result())
        assertEquals(0, timers.activeCount)
    }

    @Test
    fun `SEC-RT-21 a callback with no pending session is ignored`() {
        assertNull(sessions.complete("dev.kipkit.launcher:/auth/callback?code=a"))
    }

    @Test
    fun `SEC-RT-21 a second callback after completion is ignored`() {
        val session = begin()
        sessions.complete("http://127.0.0.1:1/?code=first")

        assertNull(sessions.complete("http://127.0.0.1:1/?code=second"))
        assertEquals(AuthOutcome.Completed("http://127.0.0.1:1/?code=first"), session.result())
    }

    @Test
    fun `SEC-RT-21 a callback after the timeout is ignored`() {
        begin(seconds = 30)
        timers.advance(30_000)

        assertNull(sessions.complete("http://127.0.0.1:1/?code=late"))
    }

    @Test
    fun `a callback over 8 KiB is ignored and the session stays pending`() {
        val session = begin()

        assertNull(sessions.complete("dev.kipkit.launcher:/auth/callback?code=" + "a".repeat(MAX_CALLBACK_URL_BYTES)))
        assertNull(session.result())
        assertEquals("app.one", sessions.pendingOwner())
    }

    @Test
    fun `SEC-RT-23 the session is cancelled when its timeout passes`() {
        val session = begin(seconds = 45)

        timers.advance(44_999)
        assertNull(session.result())
        timers.advance(1)

        assertEquals(AuthOutcome.Cancelled(CancelReason.TimedOut), session.result())
        assertNull(sessions.pendingOwner())
        assertEquals(0, timers.activeCount)
    }

    @Test
    fun `coming back to the app without a callback cancels after the grace period`() {
        val session = begin()
        sessions.appPaused("app.one")
        sessions.appResumed("app.one")

        timers.advance(RETURN_GRACE_MILLIS - 1)
        assertNull(session.result())
        timers.advance(1)

        assertEquals(AuthOutcome.Cancelled(CancelReason.UserReturned), session.result())
    }

    @Test
    fun `a callback during the grace period wins`() {
        val session = begin()
        sessions.appPaused("app.one")
        sessions.appResumed("app.one")
        timers.advance(RETURN_GRACE_MILLIS - 1)

        sessions.complete("dev.kipkit.launcher:/auth/callback?code=a")
        timers.advance(10_000)

        assertEquals(AuthOutcome.Completed("dev.kipkit.launcher:/auth/callback?code=a"), session.result())
    }

    @Test
    fun `resuming without ever having left does not cancel`() {
        val session = begin()

        sessions.appResumed("app.one")
        timers.advance(RETURN_GRACE_MILLIS * 2)

        assertNull(session.result())
    }

    @Test
    fun `leaving again during the grace period restarts the wait`() {
        val session = begin()
        sessions.appPaused("app.one")
        sessions.appResumed("app.one")
        timers.advance(RETURN_GRACE_MILLIS - 1)
        sessions.appPaused("app.one")
        timers.advance(10_000)
        assertNull(session.result())

        sessions.appResumed("app.one")
        timers.advance(RETURN_GRACE_MILLIS)

        assertEquals(AuthOutcome.Cancelled(CancelReason.UserReturned), session.result())
    }

    @Test
    fun `another app pausing or resuming does not touch the session`() {
        val session = begin("app.one")

        sessions.appPaused("app.two")
        sessions.appResumed("app.two")
        timers.advance(RETURN_GRACE_MILLIS * 2)

        assertNull(session.result())
    }

    @Test
    fun `closing the app cancels its session and frees the slot`() {
        val session = begin("app.one")

        sessions.cancel("app.two")
        assertNull(session.result())
        sessions.cancel("app.one")

        assertEquals(AuthOutcome.Cancelled(CancelReason.AppClosed), session.result())
        assertNotNull(sessions.begin("app.two", 300))
    }

    @Test
    fun `ending a finished session does not cancel the next one`() {
        val first = begin()
        sessions.complete("http://127.0.0.1:1/")
        val second = begin()

        sessions.end(first)

        assertFalse(second.outcome.isCompleted)
        sessions.end(second)
        assertTrue(second.outcome.isCompleted)
    }
}
