package dev.kipkit.launcher.runtime.auth

import dev.kipkit.launcher.runtime.BridgeException
import dev.kipkit.launcher.runtime.HostErrorCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private const val WAIT_MILLIS = 5_000L
private const val AUTHORIZE = "https://accounts.example.com/authorize?redirect_uri={redirect_uri}"

private class FakeLoopback(
    override val port: Int,
    val onCallback: (String) -> Unit,
) : LoopbackEndpoint {
    var closed = false

    override fun close() {
        closed = true
    }
}

class SignInTest {
    private val timers = FakeTimers()
    private val sessions = AuthSessions(timers)
    private val loopbacks = mutableListOf<FakeLoopback>()
    private val returned = mutableListOf<String>()
    private val opened = mutableListOf<String>()
    private var browserAvailable = true
    private val signIn =
        SignIn(sessions, { FakeLoopback(40_000, it).also(loopbacks::add) }, returned::add)
    private val browser =
        AuthBrowser {
            opened += it
            browserAvailable
        }

    private fun request(
        redirect: AuthRedirect = AuthRedirect.Loopback,
        url: String = AUTHORIZE,
    ) = AuthRequest(url, redirect, 300)

    private fun CoroutineScope.signInAsync(
        appId: String = "app.one",
        request: AuthRequest = request(),
    ): Deferred<Result<AuthResult>> = async(start = CoroutineStart.UNDISPATCHED) { runCatching { signIn.open(appId, request, browser) } }

    private fun Result<AuthResult>.errorCode(): HostErrorCode = (exceptionOrNull() as BridgeException).code

    @Test
    fun `loopback opens the page with the encoded redirect uri and returns the callback`() =
        runBlocking<Unit> {
            val result = signInAsync()
            awaitOpened()

            assertEquals(listOf("https://accounts.example.com/authorize?redirect_uri=http%3A%2F%2F127.0.0.1%3A40000%2F"), opened)
            loopbacks.single().onCallback("http://127.0.0.1:40000/?code=a&state=b")

            val value = result.await().getOrThrow()
            assertEquals("http://127.0.0.1:40000/?code=a&state=b", value.callbackUrl)
            assertEquals("http://127.0.0.1:40000/", value.redirectUri)
            assertTrue(loopbacks.single().closed)
            assertEquals(listOf("app.one"), returned)
        }

    @Test
    fun `scheme opens the page with the scheme redirect and needs no server`() =
        runBlocking<Unit> {
            val result = signInAsync(request = request(AuthRedirect.Scheme))
            awaitOpened()

            assertEquals(listOf("https://accounts.example.com/authorize?redirect_uri=dev.kipkit.launcher%3A%2Fauth%2Fcallback"), opened)
            assertTrue(loopbacks.isEmpty())
            signIn.onSchemeLink("dev.kipkit.launcher:/auth/callback?code=a")

            val value = result.await().getOrThrow()
            assertEquals("dev.kipkit.launcher:/auth/callback?code=a", value.callbackUrl)
            assertEquals("dev.kipkit.launcher:/auth/callback", value.redirectUri)
        }

    @Test
    fun `SEC-RT-23 a second sign-in is refused and starts no server and no browser`() =
        runBlocking<Unit> {
            val first = signInAsync("app.one")
            awaitOpened()
            val second = signInAsync("app.two")

            assertEquals(HostErrorCode.E_RATE_LIMITED, second.await().errorCode())
            assertEquals(1, opened.size)
            assertEquals(1, loopbacks.size)
            assertFalse(first.isCompleted)
            signIn.cancel("app.one")
            first.await()
        }

    @Test
    fun `SEC-RT-23 a timeout cancels the sign-in and closes the server`() =
        runBlocking<Unit> {
            val result = signInAsync()
            awaitOpened()

            timers.advance(300_000)

            assertEquals(HostErrorCode.E_CANCELLED, result.await().errorCode())
            assertTrue(loopbacks.single().closed)
            assertNull(sessions.pendingOwner())
        }

    @Test
    fun `the user closing the browser cancels after the grace period`() =
        runBlocking<Unit> {
            val result = signInAsync()
            awaitOpened()
            signIn.appPaused("app.one")
            signIn.appResumed("app.one")

            timers.advance(RETURN_GRACE_MILLIS)

            assertEquals(HostErrorCode.E_CANCELLED, result.await().errorCode())
            assertTrue(loopbacks.single().closed)
        }

    @Test
    fun `closing the app cancels the sign-in`() =
        runBlocking<Unit> {
            val result = signInAsync()
            awaitOpened()

            signIn.cancel("app.one")

            assertEquals(HostErrorCode.E_CANCELLED, result.await().errorCode())
            assertTrue(loopbacks.single().closed)
        }

    @Test
    fun `no browser answers not supported and frees the slot`() =
        runBlocking<Unit> {
            browserAvailable = false

            val result = signInAsync().await()

            assertEquals(HostErrorCode.E_NOT_SUPPORTED, result.errorCode())
            assertTrue(loopbacks.single().closed)
            assertNull(sessions.pendingOwner())
            assertNotNull(sessions.begin("app.two", 300))
        }

    @Test
    fun `a cancelled caller frees the slot and closes the server`() =
        runBlocking<Unit> {
            val result = signInAsync()
            awaitOpened()

            result.cancelAndJoin()

            assertTrue(loopbacks.single().closed)
            assertNull(sessions.pendingOwner())
        }

    @Test
    fun `SEC-RT-21 scheme links with no pending sign-in are ignored`() {
        signIn.onSchemeLink("dev.kipkit.launcher:/auth/callback?code=a")
        signIn.onSchemeLink("dev.kipkit.launcher:/auth/return")

        assertTrue(returned.isEmpty())
    }

    @Test
    fun `SEC-RT-21 a loopback callback after the sign-in ended is ignored`() =
        runBlocking<Unit> {
            val result = signInAsync()
            awaitOpened()
            signIn.cancel("app.one")
            result.await()

            loopbacks.single().onCallback("http://127.0.0.1:40000/?code=late")

            assertTrue(returned.isEmpty())
        }

    @Test
    fun `the return link only brings the owner back and completes nothing`() =
        runBlocking<Unit> {
            val result = signInAsync(request = request(AuthRedirect.Scheme))

            signIn.onSchemeLink("dev.kipkit.launcher:/auth/return")

            assertEquals(listOf("app.one"), returned)
            assertFalse(result.isCompleted)
            signIn.cancel("app.one")
            result.await()
        }

    @Test
    fun `links that are neither callback nor return do nothing`() =
        runBlocking<Unit> {
            val result = signInAsync(request = request(AuthRedirect.Scheme))

            signIn.onSchemeLink("dev.kipkit.launcher:/auth/callbackx?code=a")
            signIn.onSchemeLink("dev.kipkit.launcher:/other")
            signIn.onSchemeLink("")

            assertFalse(result.isCompleted)
            assertTrue(returned.isEmpty())
            signIn.cancel("app.one")
            result.await()
        }

    @Test
    fun `a failing server start surfaces as an internal failure and frees the slot`() {
        val failing = SignIn(sessions, { throw java.io.IOException("no port") }, returned::add)

        val failure = assertThrows(java.io.IOException::class.java) { runBlocking { failing.open("app.one", request(), browser) } }

        assertEquals("no port", failure.message)
        assertNull(sessions.pendingOwner())
        assertTrue(opened.isEmpty())
    }

    private suspend fun awaitOpened() = withTimeout(WAIT_MILLIS) { while (opened.isEmpty()) delay(1) }
}
