package dev.kipkit.launcher.runtime

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val API_VERSION = 1

private class CapabilitySpec(
    val name: String,
    val permission: String?,
)

// Only what this launcher version implements; `notify`, `schedule` and the rest arrive with their milestones.
private val IMPLEMENTED_CAPABILITIES = listOf(CapabilitySpec("storage", null), CapabilitySpec("auth", "auth"))

/** `host.has()` is true only for what the runtime supports and the user has granted (docs/specs/sdk-api.md#capabilities). */
internal fun capabilitiesFor(grantedPermissions: Set<String>): List<String> =
    IMPLEMENTED_CAPABILITIES
        .filter { it.permission == null || it.permission in grantedPermissions }
        .map { it.name }

/** The document-start script that defines `__kipkitInit` (docs/specs/sdk-api.md#bridge-protocol). */
internal fun buildInitScript(app: InstalledApp): String {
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
            put("capabilities", JsonArray(capabilitiesFor(app.grantedPermissions).map { JsonPrimitive(it) }))
        }
    // U+2028 and U+2029 are valid in JSON strings but older engines reject them in JS source.
    val json = init.toString().replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")
    return "Object.defineProperty(window,\"__kipkitInit\",{value:Object.freeze($json)});"
}
