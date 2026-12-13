package dev.kipkit.launcher.install

import dev.kipkit.launcher.corepackage.PackageResult
import dev.kipkit.launcher.corepackage.decideTrust
import dev.kipkit.launcher.storage.StoredApp
import dev.kipkit.launcher.corepackage.TrustDecision as PackageTrustDecision

sealed interface TrustDecision {
    /** The package may be installed; [pinnedKey] is what the app is pinned to afterwards. */
    data class Accepted(
        val pinnedKey: String,
    ) : TrustDecision

    data class Rejected(
        val failure: InstallFailure,
    ) : TrustDecision
}

/**
 * TOFU, rotation and version rules of docs/specs/signing.md#verification-launcher-and-backend, decided by
 * [dev.kipkit.launcher.corepackage.decideTrust]. [installed] is `null` for a new install, which pins the package key.
 */
fun decideTrust(
    installed: StoredApp?,
    candidate: PackageResult.Valid,
): TrustDecision =
    when (val decision = decideTrust(installed?.pinnedKey, installed?.version, candidate)) {
        is PackageTrustDecision.Accepted -> TrustDecision.Accepted(decision.pinnedKey)
        is PackageTrustDecision.Rejected -> TrustDecision.Rejected(InstallFailure(decision.code.name, decision.message))
    }
