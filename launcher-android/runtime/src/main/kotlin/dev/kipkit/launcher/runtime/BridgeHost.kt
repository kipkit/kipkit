package dev.kipkit.launcher.runtime

import dev.kipkit.launcher.runtime.auth.AuthRequest
import dev.kipkit.launcher.runtime.auth.AuthResult
import dev.kipkit.launcher.runtime.auth.parseAuthParams
import dev.kipkit.launcher.runtime.notify.NotificationCalls
import dev.kipkit.launcher.runtime.notify.NotificationPort
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** What `auth.open` needs from the launcher, for one app. */
internal interface SignInPort {
    val isAppInForeground: Boolean

    suspend fun open(request: AuthRequest): AuthResult
}

/**
 * The host side of the bridge protocol for one app (docs/specs/sdk-api.md#bridge-protocol).
 * Permissions are read from the launcher's own registry on every call, never from the request.
 */
internal class BridgeHost(
    appOrigin: String,
    private val appId: String,
    private val store: AppKeyValueStore,
    private val signIn: SignInPort,
    notifications: NotificationPort,
    /** `null` when the app is no longer installed. */
    private val grantedPermissions: suspend () -> Set<String>?,
) {
    private val trustedOrigin = appOrigin.trimEnd('/')
    private val notificationCalls = NotificationCalls(appId, notifications)

    fun isTrustedOrigin(senderOrigin: String): Boolean = senderOrigin.trimEnd('/') == trustedOrigin

    /** The JSON reply to send back, or `null` when the message is dropped (SEC-RT-02, malformed). */
    suspend fun handle(
        senderOrigin: String,
        message: String,
    ): String? {
        if (!isTrustedOrigin(senderOrigin)) return null
        if (isTooLarge(message)) return rejectedReply(message, "message too large")
        return when (val parsed = parseBridgeMessage(message)) {
            ParsedMessage.Unanswerable -> null
            is ParsedMessage.Malformed -> errorReply(parsed.id, HostErrorCode.E_INVALID_ARGUMENT, parsed.reason)
            is ParsedMessage.Request -> answer(parsed.request)
        }
    }

    fun rejectedReply(
        message: String,
        reason: String,
    ): String? = extractRequestId(message)?.let { errorReply(it, HostErrorCode.E_INVALID_ARGUMENT, reason) }

    fun overloadedReply(message: String): String? =
        extractRequestId(message)?.let { errorReply(it, HostErrorCode.E_RATE_LIMITED, "too many pending calls") }

    private suspend fun answer(request: BridgeRequest): String =
        try {
            successReply(request.id, execute(request))
        } catch (failure: BridgeException) {
            errorReply(request.id, failure.code, failure.message.orEmpty())
        } catch (_: QuotaExceededException) {
            errorReply(request.id, HostErrorCode.E_QUOTA_EXCEEDED, "quota exceeded")
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            errorReply(request.id, HostErrorCode.E_INTERNAL, "internal error")
        }

    private suspend fun execute(request: BridgeRequest): JsonElement? {
        val method = BridgeMethod.fromWireName(request.method) ?: throw BridgeException(HostErrorCode.E_NOT_SUPPORTED, "unknown method")
        val granted = requirePermission(method)
        return when (method) {
            BridgeMethod.StorageGet -> storageGet(request.params)
            BridgeMethod.StorageSet -> storageSet(request.params)
            BridgeMethod.StorageDelete -> storageDelete(request.params)
            BridgeMethod.StorageKeys -> storageKeys(request.params)
            BridgeMethod.AuthOpen -> authOpen(request.params)
            BridgeMethod.Notify -> notificationCalls.notify(request.params)
            BridgeMethod.Schedule -> notificationCalls.schedule(request.params, granted)
            BridgeMethod.Cancel -> notificationCalls.cancel(request.params)
            BridgeMethod.Scheduled -> notificationCalls.scheduled()
        }
    }

    private suspend fun storageGet(params: JsonElement?): JsonElement? =
        store.get(appId, parseKeyParams(params))?.let { Json.parseToJsonElement(it) }

    private suspend fun storageSet(params: JsonElement?): JsonElement? {
        val entry = parseSetParams(params)
        store.set(appId, entry.key, entry.jsonValue)
        return null
    }

    private suspend fun storageDelete(params: JsonElement?): JsonElement? {
        store.delete(appId, parseKeyParams(params))
        return null
    }

    private suspend fun storageKeys(params: JsonElement?): JsonElement =
        JsonArray(
            store.keys(appId, parsePrefixParams(params)).map {
                JsonPrimitive(it)
            },
        )

    private suspend fun authOpen(params: JsonElement?): JsonElement {
        if (!signIn.isAppInForeground) throw BridgeException(HostErrorCode.E_PERMISSION_DENIED, "app is not in the foreground")
        val result = signIn.open(parseAuthParams(params))
        return buildJsonObject {
            put("callbackUrl", result.callbackUrl)
            put("redirectUri", result.redirectUri)
        }
    }

    private suspend fun requirePermission(method: BridgeMethod): Set<String> {
        val granted = grantedPermissions() ?: throw BridgeException(HostErrorCode.E_PERMISSION_DENIED, "app is not installed")
        val required = method.permission ?: return granted
        if (required !in granted) throw BridgeException(HostErrorCode.E_PERMISSION_DENIED, "$required not granted")
        return granted
    }
}
