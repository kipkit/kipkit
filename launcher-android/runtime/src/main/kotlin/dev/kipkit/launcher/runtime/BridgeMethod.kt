package dev.kipkit.launcher.runtime

private const val PERMISSION_NOTIFICATIONS = "notifications"
private const val PERMISSION_AUTH = "auth"

/** Every `m` of docs/specs/sdk-api.md; [permission] comes from docs/specs/permissions.md. */
internal enum class BridgeMethod(
    val wireName: String,
    val permission: String?,
) {
    StorageGet("storage.get", null),
    StorageSet("storage.set", null),
    StorageDelete("storage.delete", null),
    StorageKeys("storage.keys", null),
    Notify("notify", PERMISSION_NOTIFICATIONS),
    Schedule("schedule", PERMISSION_NOTIFICATIONS),
    Cancel("cancel", PERMISSION_NOTIFICATIONS),
    Scheduled("scheduled", PERMISSION_NOTIFICATIONS),
    AuthOpen("auth.open", PERMISSION_AUTH),
    ;

    companion object {
        fun fromWireName(name: String): BridgeMethod? = entries.firstOrNull { it.wireName == name }
    }
}
