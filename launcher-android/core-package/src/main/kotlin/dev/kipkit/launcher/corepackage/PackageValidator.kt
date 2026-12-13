package dev.kipkit.launcher.corepackage

private const val MANIFEST_PATH = "manifest.json"

private fun readManifest(files: Map<String, ByteArray>): Checked<Manifest> {
    val content = files[MANIFEST_PATH] ?: return fail(PackageErrorCode.E_PKG_MISSING_FILE, "manifest.json is missing")
    val parsed = parseJson(content) ?: return fail(PackageErrorCode.E_MANIFEST_INVALID, "manifest.json is not valid JSON")
    val manifest = validateManifest(parsed).getOrReturn { return it }
    val missing = referencedPaths(manifest).firstOrNull { it !in files }
    if (missing != null) return fail(PackageErrorCode.E_PKG_MISSING_FILE, "Missing file: $missing")
    checkIcon(files.getValue(manifest.icon)).getOrReturn { return it }
    return Checked.Pass(manifest)
}

private fun verify(files: Map<String, ByteArray>): Checked<PackageResult.Valid> {
    val manifest = readManifest(files).getOrReturn { return it }
    val signature = parseSignature(files[SIGNATURE_PATH]).getOrReturn { return it }
    val verified = verifySignature(signature, manifest, computeDigest(files)).getOrReturn { return it }
    return Checked.Pass(PackageResult.Valid(manifest, files, verified, authorFingerprint(verified.publicKey)))
}

/**
 * Validates a `.kip` file: container rules, manifest, then signature.
 * Pin (TOFU) and downgrade checks need install state: see [checkUpdate].
 */
public fun validatePackage(bytes: ByteArray): PackageResult {
    val files = extractPackage(bytes).getOrReturn { return PackageResult.Invalid(it.code, it.message) }
    return when (val result = verify(files)) {
        is Checked.Pass -> result.value
        is Checked.Fail -> PackageResult.Invalid(result.code, result.message)
    }
}
