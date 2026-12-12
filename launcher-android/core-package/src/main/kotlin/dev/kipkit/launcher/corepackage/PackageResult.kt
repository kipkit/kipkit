package dev.kipkit.launcher.corepackage

/** Error codes a package can be rejected with. See docs/specs/package-format.md and docs/specs/signing.md. */
public enum class PackageErrorCode {
    E_PKG_COMPRESSION,
    E_PKG_TOO_LARGE,
    E_PKG_ZIP_BOMB,
    E_PKG_TOO_MANY_FILES,
    E_PKG_BAD_PATH,
    E_PKG_DUPLICATE,
    E_PKG_BAD_ENTRY,
    E_PKG_ENCRYPTED,
    E_PKG_CORRUPT,
    E_PKG_MISSING_FILE,
    E_PKG_BAD_ICON,
    E_MANIFEST_INVALID,
    E_SIG_MISSING,
    E_SIG_DIGEST,
    E_SIG_INVALID,
    E_KEY_MISMATCH,
    E_DOWNGRADE,
}

/** Content of `_kipkit/signature.json` that varies per package; `v` and `alg` are fixed by the spec. */
public data class PackageSignature(
    val publicKey: String,
    val digest: String,
    val sig: String,
)

public sealed interface PackageResult {
    /** A package that passed every container, manifest and signature rule. */
    public class Valid(
        public val manifest: Manifest,
        public val files: Map<String, ByteArray>,
        public val signature: PackageSignature,
        public val fingerprint: String,
    ) : PackageResult

    public data class Invalid(
        val code: PackageErrorCode,
        val message: String,
    ) : PackageResult
}
