package dev.kipkit.launcher.coreregistry

import dev.kipkit.launcher.corepackage.PackageResult
import dev.kipkit.launcher.corepackage.validatePackage
import java.security.MessageDigest

// docs/specs/registry-protocol.md#install-launcher-side
internal const val MAX_PACKAGE_BYTES = 50L * 1024 * 1024
private const val MANIFEST_PATH = "manifest.json"

private fun sha256Hex(content: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(content).toHexString()

private fun matchesMetadata(
    app: RegistryApp,
    files: Map<String, ByteArray>,
): Boolean {
    val packaged = files[MANIFEST_PATH]?.let(::parseJsonElement) ?: return false
    return canonicalJson(packaged) == canonicalJson(app.manifestCopy)
}

/** Steps 6 to 8 of the install flow: transport hash, package rules, then manifest identical to the reviewed copy. */
internal fun checkDownloadedPackage(
    app: RegistryApp,
    bytes: ByteArray,
): PackageDownload {
    if (sha256Hex(bytes) !=
        app.sha256
    ) {
        return PackageDownload.Failed(RegistryErrorCode.E_INTEGRITY, "Package SHA-256 differs from the metadata")
    }
    return when (val result = validatePackage(bytes)) {
        is PackageResult.Invalid -> PackageDownload.InvalidPackage(result.code, result.message)
        is PackageResult.Valid ->
            if (matchesMetadata(app, result.files)) {
                PackageDownload.Verified(result)
            } else {
                PackageDownload.Failed(RegistryErrorCode.E_METADATA_MISMATCH, "Package manifest differs from the reviewed metadata")
            }
    }
}
