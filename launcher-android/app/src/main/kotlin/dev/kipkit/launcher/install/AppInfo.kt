package dev.kipkit.launcher.install

import java.net.URI

/** Which small picture goes with a permission line; the UI maps it to a drawing. */
enum class PermissionIcon {
    Notifications,
    Clock,
    Background,
    Lock,
    FileOpen,
    FileSave,
    Clipboard,
    SignIn,
}

/** One plain-words line of "What it can do". */
class PermissionLine(
    val permission: String,
    val icon: PermissionIcon,
    val text: String,
)

// docs/specs/permissions.md#catalog, in words a non-technical person reads at a glance.
private val PLAIN_PERMISSIONS =
    mapOf(
        "notifications" to (PermissionIcon.Notifications to "Send you notifications"),
        "notifications.exact" to (PermissionIcon.Clock to "Remind you at the exact minute"),
        "background" to (PermissionIcon.Background to "Check for news now and then, even when closed"),
        "secrets" to (PermissionIcon.Lock to "Keep passwords and keys safe on this phone"),
        "files.read" to (PermissionIcon.FileOpen to "Open files that you pick"),
        "files.write" to (PermissionIcon.FileSave to "Save files where you choose"),
        "clipboard.write" to (PermissionIcon.Clipboard to "Copy text for you"),
        "auth" to (PermissionIcon.SignIn to "Help you sign in to other websites"),
    )

/** Known permissions in the order of the catalog; anything else keeps its own name so nothing is hidden. */
fun plainPermission(permission: String): PermissionLine {
    val known = PLAIN_PERMISSIONS[permission]
    return PermissionLine(permission, known?.first ?: PermissionIcon.Lock, known?.second ?: permission)
}

fun plainPermissions(permissions: Collection<String>): List<PermissionLine> =
    permissions
        .sortedBy { PLAIN_PERMISSIONS.keys.indexOf(it).let { index -> if (index < 0) Int.MAX_VALUE else index } }
        .map(::plainPermission)

/** One address an app may contact, exactly as its manifest declares it. */
class Domain(
    val pattern: String,
    /** Plain-words note for patterns that cover more than one address, `null` for an exact host. */
    val note: String?,
)

private const val WILDCARD = "*."

fun domainsOf(patterns: List<String>): List<Domain> =
    patterns.map { pattern ->
        Domain(pattern, if (pattern.startsWith(WILDCARD)) "Any subdomain of ${pattern.removePrefix(WILDCARD)}" else null)
    }

/**
 * Share link of an app: the registry's install page. `null` when there is no public link: apps installed from a file,
 * insecure (`http`) registries and registries that only exist on this phone or its network.
 */
fun shareLink(
    registryBase: String?,
    code: String?,
): String? {
    if (registryBase == null || code == null) return null
    val uri = runCatching { URI(registryBase) }.getOrNull() ?: return null
    val host = uri.host?.lowercase() ?: return null
    val isPrivateHost =
        host == "localhost" || host == "::1" || host == "[::1]" || host.startsWith("127.") || host.endsWith(".localhost")
    if (uri.scheme != "https" || isPrivateHost) return null
    return "${registryBase.trimEnd('/')}/i/$code"
}

/** The message the Android share sheet carries: the app's name and the link that installs it. */
fun shareText(
    name: String,
    link: String,
): String = "$name: a small app for Kipkit. Open this link to install it.\n$link"
