package dev.kipkit.launcher.install

import com.google.crypto.tink.subtle.Ed25519Verify
import dev.kipkit.launcher.corepackage.PackageResult
import dev.kipkit.launcher.corepackage.UpdateCheck
import dev.kipkit.launcher.corepackage.checkUpdate
import dev.kipkit.launcher.storage.StoredApp
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.security.GeneralSecurityException
import java.util.Base64

// docs/specs/signing.md#key-rotation
private const val ROTATION_PATH = "_kipkit/rotation.json"
private const val ROTATION_MESSAGE_PREFIX = "kipkit-rotation-v1"
private const val SIGNATURE_BYTES = 64
private val PUBLIC_KEY_FORMAT = Regex("[A-Za-z0-9_-]{43}")
private val SIGNATURE_FORMAT = Regex("[A-Za-z0-9_-]{86}")

sealed interface TrustDecision {
    /** The package may be installed; [pinnedKey] is what the app is pinned to afterwards. */
    data class Accepted(
        val pinnedKey: String,
    ) : TrustDecision

    data class Rejected(
        val failure: InstallFailure,
    ) : TrustDecision
}

private fun JsonObject.text(
    name: String,
    format: Regex,
): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf(format::matches)

private fun verifiesWith(
    publicKey: String,
    signature: String,
    message: String,
): Boolean =
    try {
        val sig = Base64.getUrlDecoder().decode(signature)
        if (sig.size != SIGNATURE_BYTES) return false
        Ed25519Verify(Base64.getUrlDecoder().decode(publicKey)).verify(sig, message.toByteArray(Charsets.UTF_8))
        true
    } catch (_: IllegalArgumentException) {
        false
    } catch (_: GeneralSecurityException) {
        false
    }

/** A rotation from the pinned key to the key the package is signed with, signed by the pinned key. */
private fun hasValidRotation(
    candidate: PackageResult.Valid,
    pinnedKey: String,
): Boolean {
    val content = candidate.files[ROTATION_PATH] ?: return false
    val rotation =
        try {
            Json.parseToJsonElement(content.toString(Charsets.UTF_8)) as? JsonObject
        } catch (_: SerializationException) {
            null
        } ?: return false
    val from = rotation.text("from", PUBLIC_KEY_FORMAT)
    val to = rotation.text("to", PUBLIC_KEY_FORMAT)
    val sig = rotation.text("sig", SIGNATURE_FORMAT)
    if (rotation["v"] != JsonPrimitive(1) || from != pinnedKey || to != candidate.signature.publicKey || sig == null) return false
    return verifiesWith(from, sig, "$ROTATION_MESSAGE_PREFIX\n${candidate.manifest.id}\n$to")
}

/**
 * TOFU, rotation and version rules of docs/specs/signing.md#verification-launcher-and-backend.
 * [installed] is `null` for a new install, which pins the package key.
 */
fun decideTrust(
    installed: StoredApp?,
    candidate: PackageResult.Valid,
): TrustDecision {
    val packageKey = candidate.signature.publicKey
    val isRotation = installed != null && packageKey != installed.pinnedKey && hasValidRotation(candidate, installed.pinnedKey)
    val pinnedKey = if (isRotation) packageKey else installed?.pinnedKey
    return when (val check = checkUpdate(pinnedKey, installed?.version, candidate)) {
        UpdateCheck.Accepted -> TrustDecision.Accepted(packageKey)
        is UpdateCheck.Rejected -> TrustDecision.Rejected(InstallFailure(check.code.name, check.message))
    }
}
