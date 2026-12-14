package dev.kipkit.launcher.runtime

import dev.kipkit.launcher.runtime.notify.NotificationSupport
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val API_VERSION = 1

private class CapabilitySpec(
    val name: String,
    val permission: String?,
    val isAvailable: (NotificationSupport) -> Boolean = { true },
)

// Only what this launcher version implements; the rest arrives with its milestone.
private val IMPLEMENTED_CAPABILITIES =
    listOf(
        CapabilitySpec("storage", null),
        CapabilitySpec("notify", "notifications") { it.isEnabled },
        CapabilitySpec("schedule", "notifications") { it.isEnabled },
        CapabilitySpec("schedule.exact", "notifications.exact") { it.isEnabled && it.canScheduleExact },
        CapabilitySpec("background", "background"),
        CapabilitySpec("auth", "auth"),
    )

/** `host.has()` is true only for what the runtime supports and the user has granted (docs/specs/sdk-api.md#capabilities). */
internal fun capabilitiesFor(
    grantedPermissions: Set<String>,
    notifications: NotificationSupport,
): List<String> =
    IMPLEMENTED_CAPABILITIES
        .filter { (it.permission == null || it.permission in grantedPermissions) && it.isAvailable(notifications) }
        .map { it.name }

/** The document-start script that defines `__kipkitInit` (docs/specs/sdk-api.md#bridge-protocol). */
internal fun buildInitScript(
    app: InstalledApp,
    notifications: NotificationSupport,
): String {
    val init =
        buildJsonObject {
            put("apiVersion", API_VERSION)
            put("runtime", "android")
            put(
                "app",
                buildJsonObject {
                    put("id", app.id)
                    put("version", app.version)
                    put("name", app.name)
                },
            )
            put("capabilities", JsonArray(capabilitiesFor(app.grantedPermissions, notifications).map { JsonPrimitive(it) }))
        }
    // U+2028 and U+2029 are valid in JSON strings but older engines reject them in JS source.
    val json = init.toString().replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")
    return "Object.defineProperty(window,\"__kipkitInit\",{value:Object.freeze($json)});"
}
