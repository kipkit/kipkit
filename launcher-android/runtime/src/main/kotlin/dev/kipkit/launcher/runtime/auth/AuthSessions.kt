package dev.kipkit.launcher.runtime.auth

import kotlinx.coroutines.CompletableDeferred

internal const val RETURN_GRACE_MILLIS = 1_500L

internal enum class CancelReason { TimedOut, UserReturned, AppClosed }

internal sealed interface AuthOutcome {
    data class Completed(
        val callbackUrl: String,
    ) : AuthOutcome

    data class Cancelled(
        val reason: CancelReason,
    ) : AuthOutcome
}

internal fun interface AuthTimer {
    fun cancel()
}

/** Runs [action] once after [delayMillis]; injected so tests do not sleep. */
internal fun interface AuthTimers {
    fun after(
        delayMillis: Long,
        action: () -> Unit,
    ): AuthTimer
}

internal class AuthSession(
    val appId: String,
) {
    val outcome = CompletableDeferred<AuthOutcome>()
    var hasLeftApp = false
    var timeout: AuthTimer? = null
    var returnGrace: AuthTimer? = null
}

/**
 * The one pending sign-in of the whole launcher (docs/specs/launcher-android.md#sign-in).
 * It ends on callback, timeout, the user coming back without a callback, or the app going away.
 */
internal class AuthSessions(
    private val timers: AuthTimers,
) {
    private var current: AuthSession? = null

    /** `null` while another sign-in is pending, whoever owns it (SEC-RT-23). */
    @Synchronized
    fun begin(
        appId: String,
        timeoutSeconds: Int,
    ): AuthSession? {
        if (current != null) return null
        val session = AuthSession(appId)
        session.timeout = timers.after(timeoutSeconds * MILLIS_PER_SECOND) { expire(session, CancelReason.TimedOut) }
        current = session
        return session
    }

    /** Hands [callbackUrl] to the pending session and returns its owner; `null` when nothing is pending (SEC-RT-21). */
    @Synchronized
    fun complete(callbackUrl: String): String? {
        val session = current ?: return null
        if (callbackUrl.toByteArray().size > MAX_CALLBACK_URL_BYTES) return null
        finish(session, AuthOutcome.Completed(callbackUrl))
        return session.appId
    }

    @Synchronized
    fun pendingOwner(): String? = current?.appId

    /** The app was closed, cleared or uninstalled. */
    @Synchronized
    fun cancel(appId: String) {
        current?.takeIf { it.appId == appId }?.let { finish(it, AuthOutcome.Cancelled(CancelReason.AppClosed)) }
    }

    /** Frees the slot when whoever awaited the session is gone. */
    @Synchronized
    fun end(session: AuthSession) {
        if (current === session) finish(session, AuthOutcome.Cancelled(CancelReason.AppClosed))
    }

    @Synchronized
    fun appPaused(appId: String) {
        val session = ownedBy(appId) ?: return
        session.hasLeftApp = true
        session.returnGrace?.cancel()
        session.returnGrace = null
    }

    /** Back in the app after leaving it: a callback has [RETURN_GRACE_MILLIS] to arrive, then the user is taken to have cancelled. */
    @Synchronized
    fun appResumed(appId: String) {
        val session = ownedBy(appId) ?: return
        if (!session.hasLeftApp || session.returnGrace != null) return
        session.returnGrace = timers.after(RETURN_GRACE_MILLIS) { expire(session, CancelReason.UserReturned) }
    }

    private fun ownedBy(appId: String): AuthSession? = current?.takeIf { it.appId == appId }

    @Synchronized
    private fun expire(
        session: AuthSession,
        reason: CancelReason,
    ) = finish(session, AuthOutcome.Cancelled(reason))

    private fun finish(
        session: AuthSession,
        outcome: AuthOutcome,
    ) {
        if (current !== session) return
        current = null
        session.timeout?.cancel()
        session.returnGrace?.cancel()
        session.outcome.complete(outcome)
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
    }
}
