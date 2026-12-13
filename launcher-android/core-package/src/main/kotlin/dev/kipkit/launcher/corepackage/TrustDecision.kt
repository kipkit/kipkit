package dev.kipkit.launcher.corepackage

public sealed interface TrustDecision {
    /** The package may be installed; [pinnedKey] is what the app is pinned to afterwards. */
    public data class Accepted(
        val pinnedKey: String,
    ) : TrustDecision

    public data class Rejected(
        val code: PackageErrorCode,
        val message: String,
    ) : TrustDecision
}

/**
 * TOFU, key rotation and version rules of docs/specs/signing.md#verification-launcher-and-backend.
 * [pinnedKey] and [installedVersion] are `null` for a new install, which pins the package key.
 * A valid rotation from the pinned key lets a package signed with a new key through (and moves the pin).
 */
public fun decideTrust(
    pinnedKey: String?,
    installedVersion: String?,
    candidate: PackageResult.Valid,
): TrustDecision {
    val packageKey = candidate.signature.publicKey
    val isRotation = pinnedKey != null && packageKey != pinnedKey && hasValidRotation(candidate, pinnedKey)
    val effectivePin = if (isRotation) packageKey else pinnedKey
    return when (val check = checkUpdate(effectivePin, installedVersion, candidate)) {
        UpdateCheck.Accepted -> TrustDecision.Accepted(packageKey)
        is UpdateCheck.Rejected -> TrustDecision.Rejected(check.code, check.message)
    }
}
