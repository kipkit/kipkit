package dev.kipkit.launcher.runtime.notify

import dev.kipkit.launcher.runtime.BridgeException
import dev.kipkit.launcher.runtime.HostErrorCode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val PERMISSION_EXACT = "notifications.exact"

/** `notify`, `schedule`, `cancel` and `scheduled` of one app. The `notifications` permission is checked by the caller. */
internal class NotificationCalls(
    private val appId: String,
    private val port: NotificationPort,
) {
    suspend fun notify(params: JsonElement?): JsonElement? {
        val content = parseNotifyParams(params)
        requireSystemNotifications()
        if (!port.backend.tryAcquireNotifySlot(appId)) throw BridgeException(HostErrorCode.E_RATE_LIMITED, "too many notifications")
        port.backend.show(appId, content.title, content.body, content.tag)
        return null
    }

    suspend fun schedule(
        params: JsonElement?,
        grantedPermissions: Set<String>,
    ): JsonElement {
        val request = parseScheduleParams(params, port.time)
        requireSystemNotifications()
        val isExact = port.backend.schedule(appId, request, allowExact = PERMISSION_EXACT in grantedPermissions)
        return buildJsonObject { put("exact", isExact) }
    }

    suspend fun cancel(params: JsonElement?): JsonElement? {
        port.backend.cancel(appId, parseCancelParams(params))
        return null
    }

    suspend fun scheduled(): JsonElement =
        JsonArray(
            port.backend.scheduled(appId).map { entry ->
                buildJsonObject {
                    put("id", entry.id)
                    put("at", entry.atMillis)
                    entry.repeat?.let { put("repeat", it.wireName) }
                    put("title", entry.title)
                    if (entry.body.isNotEmpty()) put("body", entry.body)
                }
            },
        )

    private fun requireSystemNotifications() {
        if (port.backend.areNotificationsEnabled()) return
        if (port.backend.takePermissionPromptDue()) port.promptForPermission()
        throw BridgeException(HostErrorCode.E_PERMISSION_DENIED, "notifications are off for Kipkit in Android settings")
    }
}
