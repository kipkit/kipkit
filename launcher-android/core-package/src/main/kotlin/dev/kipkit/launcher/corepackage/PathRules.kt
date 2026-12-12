package dev.kipkit.launcher.corepackage

import java.text.Normalizer
import java.util.Locale

// docs/specs/package-format.md#zip-container-rules
private const val MAX_PATH_BYTES = 255
private const val LAST_CONTROL_CHARACTER = 0x1f
private const val DELETE_CHARACTER = 0x7f
internal const val RESERVED_DIRECTORY = "_kipkit/"
private val RESERVED_FILES = setOf("_kipkit/signature.json", "_kipkit/rotation.json")

private fun isForbiddenCharacter(character: Char): Boolean =
    character == '\\' || character == ':' || character.code <= LAST_CONTROL_CHARACTER || character.code == DELETE_CHARACTER

/** Checks one package path (without the trailing `/` of directory entries) against the path rules. */
internal fun checkPath(path: String): Checked<String> {
    if (path.isEmpty() || path.toByteArray(Charsets.UTF_8).size > MAX_PATH_BYTES) {
        return fail(PackageErrorCode.E_PKG_BAD_PATH, "Path is empty or longer than 255 bytes")
    }
    if (path.startsWith('/') || path.any(::isForbiddenCharacter)) {
        return fail(PackageErrorCode.E_PKG_BAD_PATH, "Path is absolute or has a forbidden character: $path")
    }
    if (path.split('/').any { it.isEmpty() || it == "." || it == ".." }) {
        return fail(PackageErrorCode.E_PKG_BAD_PATH, "Path has an empty, \".\" or \"..\" segment: $path")
    }
    return Checked.Pass(path)
}

/** Only `_kipkit/signature.json` and `_kipkit/rotation.json` may live in the reserved directory. */
internal fun checkReservedPath(
    path: String,
    isDirectory: Boolean,
): Checked<String> {
    val lowercase = path.lowercase(Locale.ROOT)
    val isReserved = lowercase == RESERVED_DIRECTORY.trimEnd('/') || lowercase.startsWith(RESERVED_DIRECTORY)
    val isAllowed = if (isDirectory) path == RESERVED_DIRECTORY.trimEnd('/') else path in RESERVED_FILES
    if (!isReserved || isAllowed) return Checked.Pass(path)
    return fail(PackageErrorCode.E_PKG_BAD_PATH, "Authors cannot add files to _kipkit/: $path")
}

/** Key under which two paths count as duplicates: NFC, then case-folded. */
internal fun duplicateKey(path: String): String = Normalizer.normalize(path, Normalizer.Form.NFC).lowercase(Locale.ROOT)
