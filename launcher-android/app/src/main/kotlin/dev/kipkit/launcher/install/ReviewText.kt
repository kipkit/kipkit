package dev.kipkit.launcher.install

import java.util.Locale

// docs/specs/permissions.md#catalog
private val PERMISSION_TEXT =
    mapOf(
        "notifications" to "Send you notifications and reminders",
        "notifications.exact" to "Remind you at an exact time",
        "background" to "Run periodically in the background",
        "secrets" to "Store passwords or tokens encrypted on this device",
        "files.read" to "Open files you choose",
        "files.write" to "Save files where you choose",
        "clipboard.write" to "Copy text to the clipboard",
        "auth" to "Sign you in to other services through your browser",
    )
private const val LOCAL_NETWORK_TEXT = "Connect to devices on your local network"
private const val WILDCARD_PREFIX = "*."
private const val KIBIBYTE = 1024.0
private const val MEBIBYTE = KIBIBYTE * KIBIBYTE

fun describePermission(permission: String): String = PERMISSION_TEXT[permission] ?: permission

/** "Connect to: atlassian.net and its subdomains", one line per pattern. */
fun describeNetwork(
    patterns: List<String>,
    allowsLocalNetwork: Boolean,
): List<String> {
    val hosts =
        patterns.map { pattern ->
            if (pattern.startsWith(WILDCARD_PREFIX)) {
                "Connect to: ${pattern.removePrefix(WILDCARD_PREFIX)} and its subdomains"
            } else {
                "Connect to: $pattern"
            }
        }
    return if (allowsLocalNetwork) hosts + LOCAL_NETWORK_TEXT else hosts
}

fun formatSize(bytes: Long): String =
    when {
        bytes >= MEBIBYTE -> String.format(Locale.ROOT, "%.1f MB", bytes / MEBIBYTE)
        bytes >= KIBIBYTE -> String.format(Locale.ROOT, "%.0f KB", bytes / KIBIBYTE)
        else -> "$bytes B"
    }

/** What a user should read for [code]: the technical `E_*` code stays in the expandable details. */
fun describeFailure(code: String): String =
    when (code) {
        "E_REF_INVALID" -> "That is not a Kipkit app code or link."
        "E_REGISTRY_INSECURE" -> "The registry address is not secure. Registries must use https."
        "E_REGISTRY_UNREACHABLE" -> "Could not reach the registry. Check the connection and the address."
        "E_REGISTRY_NOT_FOUND" -> "The registry does not have that app."
        "E_REGISTRY_TOO_LARGE", "E_REGISTRY_INVALID", "E_REGISTRY_PROTOCOL" ->
            "The registry sent something this version of Kipkit cannot use."
        "E_INTEGRITY", "E_METADATA_MISMATCH" -> "The download does not match what was announced. Nothing was installed."
        "E_SIG_MISSING", "E_SIG_DIGEST", "E_SIG_INVALID" -> "The app's signature is missing or does not check out. Nothing was installed."
        "E_KEY_MISMATCH" -> "This update is signed by a different author than the app you have. Nothing was installed."
        "E_DOWNGRADE" -> "This version is not newer than the one already installed."
        "E_INSTALL_FAILED" -> "The app could not be saved on this device. Nothing was installed."
        else ->
            if (code.startsWith("E_PKG_") || code == "E_MANIFEST_INVALID") {
                "The app package is damaged or breaks the rules. Nothing was installed."
            } else {
                "Something went wrong. Nothing was installed."
            }
    }
