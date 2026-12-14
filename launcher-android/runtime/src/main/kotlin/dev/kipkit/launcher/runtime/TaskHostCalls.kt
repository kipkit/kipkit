package dev.kipkit.launcher.runtime

import dev.kipkit.launcher.runtime.notify.NotificationBackend
import dev.kipkit.launcher.runtime.notify.parseNotifyParams
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/** Outcome of one [TaskHostCalls.call]: [valueJson] is the JSON result (`null` for none), [code] the `HostError` code of a failure. */
public class TaskCallResult private constructor(
    public val code: String?,
    public val message: String,
    public val valueJson: String?,
) {
    public val isOk: Boolean get() = code == null

    public companion object {
        internal fun ok(valueJson: String?): TaskCallResult = TaskCallResult(null, "", valueJson)

        internal fun failed(
            code: HostErrorCode,
            message: String,
        ): TaskCallResult = TaskCallResult(code.name, message, null)
    }
}

/**
 * What a background task may call of the host (docs/specs/sdk-api.md#background-tasks): `storage.*` and `notify`, with the same
 * validation and limits as the bridge of the app's window, but with no window, so no permission prompt and nothing else.
 * Permissions are read from the launcher's own registry on every call.
 */
public class TaskHostCalls(
    private val appId: String,
    private val store: AppKeyValueStore,
    private val notifications: NotificationBackend,
    /** `null` when the app is no longer installed. */
    private val grantedPermissions: suspend () -> Set<String>?,
) {
    /** [method] is one of `storage.get`, `storage.set`, `storage.delete`, `storage.keys`, `notify`; [paramsJson] is a JSON object. */
    public suspend fun call(
        method: String,
        paramsJson: String,
    ): TaskCallResult =
        try {
            val params = Json.parseToJsonElement(paramsJson)
            val granted = grantedPermissions() ?: throw BridgeException(HostErrorCode.E_PERMISSION_DENIED, "app is not installed")
            if (BACKGROUND !in granted) throw BridgeException(HostErrorCode.E_PERMISSION_DENIED, "$BACKGROUND not granted")
            TaskCallResult.ok(execute(method, params, granted)?.toString())
        } catch (failure: BridgeException) {
            TaskCallResult.failed(failure.code, failure.message.orEmpty())
        } catch (_: QuotaExceededException) {
            TaskCallResult.failed(HostErrorCode.E_QUOTA_EXCEEDED, "quota exceeded")
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            TaskCallResult.failed(HostErrorCode.E_INTERNAL, "internal error")
        }

    private suspend fun execute(
        method: String,
        params: JsonElement,
        granted: Set<String>,
    ): JsonElement? =
        when (method) {
            "storage.get" -> store.get(appId, parseKeyParams(params))?.let { Json.parseToJsonElement(it) }
            "storage.set" -> parseSetParams(params).let { store.set(appId, it.key, it.jsonValue) }.let { null }
            "storage.delete" -> store.delete(appId, parseKeyParams(params)).let { null }
            "storage.keys" -> JsonArray(store.keys(appId, parsePrefixParams(params)).map(::JsonPrimitive))
            "notify" -> notify(params, granted)
            else -> throw BridgeException(HostErrorCode.E_NOT_SUPPORTED, "unknown method")
        }

    private suspend fun notify(
        params: JsonElement,
        granted: Set<String>,
    ): JsonElement? {
        if ("notifications" !in granted) throw BridgeException(HostErrorCode.E_PERMISSION_DENIED, "notifications not granted")
        val content = parseNotifyParams(params)
        if (!notifications.areNotificationsEnabled()) {
            throw BridgeException(HostErrorCode.E_PERMISSION_DENIED, "notifications are off for Kipkit in Android settings")
        }
        if (!notifications.tryAcquireNotifySlot(appId)) throw BridgeException(HostErrorCode.E_RATE_LIMITED, "too many notifications")
        notifications.show(appId, content.title, content.body, content.tag)
        return null
    }

    private companion object {
        const val BACKGROUND = "background"
    }
}
