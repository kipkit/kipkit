package dev.kipkit.launcher.corepackage

import com.google.crypto.tink.subtle.Ed25519Verify
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.util.Base64

// docs/specs/signing.md
internal const val SIGNATURE_PATH = "_kipkit/signature.json"
private const val PUBLIC_KEY_BYTES = 32
private const val SIGNATURE_BYTES = 64
private const val FINGERPRINT_CHARACTERS = 16
private const val FINGERPRINT_GROUP = 4
private const val SIGNATURE_ALGORITHM = "ed25519"
private val PUBLIC_KEY_FORMAT = Regex("[A-Za-z0-9_-]{43}")
private val DIGEST_FORMAT = Regex("[0-9a-f]{64}")
private val SIGNATURE_FORMAT = Regex("[A-Za-z0-9_-]{86}")

private val base64Url = Base64.getUrlEncoder().withoutPadding()

private fun sha256(content: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(content)

internal fun sha256Hex(content: ByteArray): String = sha256(content).toHexString()

private fun compareUtf8(
    left: ByteArray,
    right: ByteArray,
): Int {
    for (index in 0 until minOf(left.size, right.size)) {
        val difference = (left[index].toInt() and 0xff) - (right[index].toInt() and 0xff)
        if (difference != 0) return difference
    }
    return left.size - right.size
}

/** Digest over every file outside `_kipkit/`. docs/specs/signing.md#digest-computation */
internal fun computeDigest(files: Map<String, ByteArray>): String {
    val sortedPaths =
        files.keys
            .filter { !it.startsWith(RESERVED_DIRECTORY) }
            .map { it to it.toByteArray(Charsets.UTF_8) }
            .sortedWith { left, right -> compareUtf8(left.second, right.second) }
    val digest = MessageDigest.getInstance("SHA-256")
    for ((path, pathBytes) in sortedPaths) {
        digest.update(pathBytes)
        digest.update("\t${sha256Hex(files.getValue(path))}\n".toByteArray(Charsets.UTF_8))
    }
    return digest.digest().toHexString()
}

private fun signedMessage(
    manifest: Manifest,
    digest: String,
): ByteArray = "kipkit-signature-v1\n${manifest.id}\n${manifest.version}\n$digest".toByteArray(Charsets.UTF_8)

internal fun decodeBase64Url(
    value: String,
    expectedBytes: Int,
): ByteArray? {
    val decoded =
        try {
            Base64.getUrlDecoder().decode(value)
        } catch (_: IllegalArgumentException) {
            return null
        }
    val isCanonical = decoded.size == expectedBytes && base64Url.encodeToString(decoded) == value
    return decoded.takeIf { isCanonical }
}

/**
 * Human fingerprint of an author public key (unpadded base64url, 43 characters): `ABCD-EFGH-JKMN-PQRS`.
 * docs/specs/signing.md#author-key. Throws [IllegalArgumentException] if [publicKey] is not base64url.
 */
public fun authorFingerprint(publicKey: String): String {
    val hash = sha256(Base64.getUrlDecoder().decode(publicKey))
    return encodeBase32(hash).take(FINGERPRINT_CHARACTERS).chunked(FINGERPRINT_GROUP).joinToString("-")
}

private fun JsonObject.text(
    key: String,
    format: Regex,
): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf(format::matches)

private fun toSignature(value: JsonElement): PackageSignature? {
    val fields = value as? JsonObject ?: return null
    val isSupported = fields["v"] == JsonPrimitive(1) && fields["alg"] == JsonPrimitive(SIGNATURE_ALGORITHM)
    if (!isSupported) return null
    return PackageSignature(
        publicKey = fields.text("publicKey", PUBLIC_KEY_FORMAT) ?: return null,
        digest = fields.text("digest", DIGEST_FORMAT) ?: return null,
        sig = fields.text("sig", SIGNATURE_FORMAT) ?: return null,
    )
}

/** Parses `_kipkit/signature.json`; anything malformed counts as missing. */
internal fun parseSignature(content: ByteArray?): Checked<PackageSignature> {
    val signature = content?.let(::parseJson)?.let(::toSignature)
    return signature?.let { Checked.Pass(it) }
        ?: fail(PackageErrorCode.E_SIG_MISSING, "Missing or malformed $SIGNATURE_PATH")
}

private fun isValidEd25519(
    signature: PackageSignature,
    message: ByteArray,
): Boolean {
    val key = decodeBase64Url(signature.publicKey, PUBLIC_KEY_BYTES) ?: return false
    val sig = decodeBase64Url(signature.sig, SIGNATURE_BYTES) ?: return false
    return try {
        Ed25519Verify(key).verify(sig, message)
        true
    } catch (_: GeneralSecurityException) {
        false
    }
}

/** Verification steps 2 and 3 of docs/specs/signing.md#verification-launcher-and-backend. */
internal fun verifySignature(
    signature: PackageSignature,
    manifest: Manifest,
    digest: String,
): Checked<PackageSignature> {
    if (signature.digest != digest) {
        return fail(PackageErrorCode.E_SIG_DIGEST, "Package content does not match the signed digest")
    }
    if (!isValidEd25519(signature, signedMessage(manifest, digest))) {
        return fail(PackageErrorCode.E_SIG_INVALID, "Signature does not verify for this app and version")
    }
    return Checked.Pass(signature)
}
