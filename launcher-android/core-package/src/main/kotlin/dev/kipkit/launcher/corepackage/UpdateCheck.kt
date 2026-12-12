package dev.kipkit.launcher.corepackage

public sealed interface UpdateCheck {
    public data object Accepted : UpdateCheck

    public data class Rejected(
        val code: PackageErrorCode,
        val message: String,
    ) : UpdateCheck
}

/**
 * Install-time checks 4 and 5 of docs/specs/signing.md#verification-launcher-and-backend.
 * Pass null for [pinnedKey] and [installedVersion] when the app is not installed yet.
 */
public fun checkUpdate(
    pinnedKey: String?,
    installedVersion: String?,
    candidate: PackageResult.Valid,
): UpdateCheck {
    if (pinnedKey != null && pinnedKey != candidate.signature.publicKey) {
        return UpdateCheck.Rejected(PackageErrorCode.E_KEY_MISMATCH, "Package is signed with a different key than the installed app")
    }
    val isNewer = installedVersion == null || (compareVersions(candidate.manifest.version, installedVersion) ?: 0) > 0
    if (!isNewer) {
        return UpdateCheck.Rejected(
            PackageErrorCode.E_DOWNGRADE,
            "Version ${candidate.manifest.version} is not newer than $installedVersion",
        )
    }
    return UpdateCheck.Accepted
}
