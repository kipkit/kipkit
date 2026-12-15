package dev.kipkit.launcher.install

import dev.kipkit.launcher.R
import dev.kipkit.launcher.text.UiText
import dev.kipkit.launcher.text.uiText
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
    val text: UiText,
)

// docs/specs/permissions.md#catalog, in words a non-technical person reads at a glance.
private val PLAIN_PERMISSIONS =
    mapOf(
        "notifications" to (PermissionIcon.Notifications to R.string.permission_notifications),
        "notifications.exact" to (PermissionIcon.Clock to R.string.permission_notifications_exact),
        "background" to (PermissionIcon.Background to R.string.permission_background),
        "secrets" to (PermissionIcon.Lock to R.string.permission_secrets),
        "files.read" to (PermissionIcon.FileOpen to R.string.permission_files_read),
        "files.write" to (PermissionIcon.FileSave to R.string.permission_files_write),
        "clipboard.write" to (PermissionIcon.Clipboard to R.string.permission_clipboard_write),
        "auth" to (PermissionIcon.SignIn to R.string.permission_auth),
    )

/** Known permissions in the order of the catalog; anything else keeps its own name so nothing is hidden. */
fun plainPermission(permission: String): PermissionLine {
    val known = PLAIN_PERMISSIONS[permission]
    return PermissionLine(permission, known?.first ?: PermissionIcon.Lock, known?.let { UiText.Res(it.second) } ?: UiText.Raw(permission))
}

fun plainPermissions(permissions: Collection<String>): List<PermissionLine> =
    permissions
        .sortedBy { PLAIN_PERMISSIONS.keys.indexOf(it).let { index -> if (index < 0) Int.MAX_VALUE else index } }
        .map(::plainPermission)

/** One address an app may contact, exactly as its manifest declares it. */
class Domain(
    val pattern: String,
    /** Plain-words note for patterns that cover more than one address, `null` for an exact host. */
    val note: UiText?,
)

private const val WILDCARD = "*."

fun domainsOf(patterns: List<String>): List<Domain> =
    patterns.map { pattern ->
        Domain(pattern, if (pattern.startsWith(WILDCARD)) uiText(R.string.page_subdomains, pattern.removePrefix(WILDCARD)) else null)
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
