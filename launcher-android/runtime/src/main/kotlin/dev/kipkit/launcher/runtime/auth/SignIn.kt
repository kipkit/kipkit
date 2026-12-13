package dev.kipkit.launcher.runtime.auth

import android.os.Handler
import android.os.Looper
import dev.kipkit.launcher.runtime.BridgeException
import dev.kipkit.launcher.runtime.HostErrorCode
import dev.kipkit.launcher.runtime.MiniAppActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val LOOPBACK_HOST = "http://127.0.0.1"

/**
 * `host.auth.open` for the whole launcher: one sign-in at a time, owned by the calling app
 * (docs/specs/launcher-android.md#sign-in, ADR 0011). It never parses the callback URL.
 */
public class SignIn internal constructor(
    private val sessions: AuthSessions,
    private val startLoopback: (onCallback: (String) -> Unit) -> LoopbackEndpoint,
    private val returnToApp: (appId: String) -> Unit,
) {
    public constructor() : this(AuthSessions(MainThreadTimers()), LoopbackServer::start, { MiniAppActivity.bringToFront(it) })

    internal suspend fun open(
        appId: String,
        request: AuthRequest,
        browser: AuthBrowser,
    ): AuthResult {
        val session =
            sessions.begin(appId, request.timeoutSeconds)
                ?: throw BridgeException(HostErrorCode.E_RATE_LIMITED, "another sign-in is in progress")
        var loopback: LoopbackEndpoint? = null
        try {
            val redirectUri =
                when (request.redirect) {
                    AuthRedirect.Scheme -> SCHEME_REDIRECT_URI
                    AuthRedirect.Loopback -> {
                        val endpoint = withContext(Dispatchers.IO) { startLoopback(::deliver) }
                        loopback = endpoint
                        "$LOOPBACK_HOST:${endpoint.port}/"
                    }
                }
            if (!browser.open(substituteRedirectUri(request.url, redirectUri))) {
                throw BridgeException(HostErrorCode.E_NOT_SUPPORTED, "no browser available")
            }
            return when (val outcome = session.outcome.await()) {
                is AuthOutcome.Completed -> AuthResult(outcome.callbackUrl, redirectUri)
                is AuthOutcome.Cancelled -> throw BridgeException(HostErrorCode.E_CANCELLED, cancelMessage(outcome.reason))
            }
        } finally {
            loopback?.close()
            sessions.end(session)
        }
    }

    /** Handles a `dev.kipkit.launcher:` link: a callback goes to the pending sign-in (SEC-RT-21), a return only brings the app back. */
    public fun onSchemeLink(url: String) {
        when {
            isSchemeCallback(url) -> deliver(url)
            isSchemeReturn(url) -> sessions.pendingOwner()?.let(returnToApp)
        }
    }

    /** The app was closed, cleared or uninstalled. */
    public fun cancel(appId: String): Unit = sessions.cancel(appId)

    internal fun appPaused(appId: String) = sessions.appPaused(appId)

    internal fun appResumed(appId: String) = sessions.appResumed(appId)

    private fun deliver(callbackUrl: String) {
        sessions.complete(callbackUrl)?.let(returnToApp)
    }

    private fun cancelMessage(reason: CancelReason): String =
        when (reason) {
            CancelReason.TimedOut -> "sign-in timed out"
            CancelReason.UserReturned -> "sign-in was not finished"
            CancelReason.AppClosed -> "app was closed"
        }
}

private class MainThreadTimers : AuthTimers {
    private val handler = Handler(Looper.getMainLooper())

    override fun after(
        delayMillis: Long,
        action: () -> Unit,
    ): AuthTimer {
        val task = Runnable(action)
        handler.postDelayed(task, delayMillis)
        return AuthTimer { handler.removeCallbacks(task) }
    }
}
