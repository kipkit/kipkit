package dev.kipkit.launcher.corepackage

import com.google.crypto.tink.subtle.Ed25519Verify
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.security.GeneralSecurityException

// docs/specs/signing.md#key-rotation
private const val ROTATION_PATH = "_kipkit/rotation.json"
private const val ROTATION_MESSAGE_PREFIX = "kipkit-rotation-v1"
private const val PUBLIC_KEY_BYTES = 32
private const val SIGNATURE_BYTES = 64
private val KEY_FORMAT = Regex("[A-Za-z0-9_-]{43}")
private val SIG_FORMAT = Regex("[A-Za-z0-9_-]{86}")

private fun JsonObject.text(
    key: String,
    format: Regex,
): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf(format::matches)

private fun signsRotation(
    from: String,
    sig: String,
    message: String,
): Boolean {
    val key = decodeBase64Url(from, PUBLIC_KEY_BYTES) ?: return false
    val signature = decodeBase64Url(sig, SIGNATURE_BYTES) ?: return false
    return try {
        Ed25519Verify(key).verify(signature, message.toByteArray(Charsets.UTF_8))
        true
    } catch (_: GeneralSecurityException) {
        false
    }
}

/**
 * True when [candidate] carries a `_kipkit/rotation.json` that moves [pinnedKey] to the key the package is
 * signed with, signed by [pinnedKey] over `kipkit-rotation-v1\n{id}\n{to}`.
 * The package signature itself must already have been verified (a [PackageResult.Valid]).
 */
public fun hasValidRotation(
    candidate: PackageResult.Valid,
    pinnedKey: String,
): Boolean {
    val rotation = candidate.files[ROTATION_PATH]?.let(::parseJson) as? JsonObject ?: return false
    val from = rotation.text("from", KEY_FORMAT)
    val to = rotation.text("to", KEY_FORMAT)
    val sig = rotation.text("sig", SIG_FORMAT)
    val isExpected = rotation["v"] == JsonPrimitive(1) && from == pinnedKey && to == candidate.signature.publicKey
    if (!isExpected || sig == null) return false
    return signsRotation(pinnedKey, sig, "$ROTATION_MESSAGE_PREFIX\n${candidate.manifest.id}\n$to")
}
