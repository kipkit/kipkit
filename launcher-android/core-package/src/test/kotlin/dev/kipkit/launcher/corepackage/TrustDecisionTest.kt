package dev.kipkit.launcher.corepackage

import com.google.crypto.tink.subtle.Ed25519Sign
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.util.Base64

private const val APP_ID = "dev.kipkit.fixtures.minimal"
private val base64Url = Base64.getUrlEncoder().withoutPadding()

private class Key {
    private val pair = Ed25519Sign.KeyPair.newKeyPair()
    val publicKey: String = base64Url.encodeToString(pair.publicKey)

    fun sign(message: String): String = base64Url.encodeToString(Ed25519Sign(pair.privateKey).sign(message.toByteArray(Charsets.UTF_8)))
}

private fun rotationJson(
    from: String,
    to: String,
    sig: String,
) = """{"v":1,"from":"$from","to":"$to","sig":"$sig"}"""

private fun candidate(
    signedWith: Key,
    version: String = "2.0.0",
    rotation: String? = null,
) = PackageResult.Valid(
    manifest =
        Manifest(
            manifestVersion = 1,
            id = APP_ID,
            name = "Minimal",
            version = version,
            author = Manifest.Author("Test"),
            icon = "icon.png",
            minHostApi = 1,
        ),
    files = if (rotation == null) emptyMap() else mapOf("_kipkit/rotation.json" to rotation.toByteArray()),
    signature = PackageSignature(signedWith.publicKey, digest = "", sig = ""),
    fingerprint = "",
)

private fun signedRotation(
    from: Key,
    to: Key,
) = rotationJson(from.publicKey, to.publicKey, from.sign("kipkit-rotation-v1\n$APP_ID\n${to.publicKey}"))

class TrustDecisionTest {
    private val pinned = Key()
    private val renewed = Key()

    @Test
    @DisplayName("SEC-SIG-06: first install pins the package key")
    fun `first install pins the package key`() {
        assertEquals(TrustDecision.Accepted(renewed.publicKey), decideTrust(null, null, candidate(renewed, "1.0.0")))
    }

    @Test
    @DisplayName("SEC-SIG-06: a different key without rotation is E_KEY_MISMATCH")
    fun `different key without rotation is refused`() {
        val decision = decideTrust(pinned.publicKey, "1.0.0", candidate(renewed))

        assertEquals(PackageErrorCode.E_KEY_MISMATCH, (decision as TrustDecision.Rejected).code)
    }

    @Test
    @DisplayName("SEC-SIG-07: a rotation signed by the pinned key is accepted and the pin moves")
    fun `valid rotation is accepted`() {
        val decision = decideTrust(pinned.publicKey, "1.0.0", candidate(renewed, rotation = signedRotation(pinned, renewed)))

        assertEquals(TrustDecision.Accepted(renewed.publicKey), decision)
    }

    @Test
    @DisplayName("SEC-SIG-08: a rotation signed by a key other than the pinned one is E_KEY_MISMATCH")
    fun `rotation signed by a non-pinned key is refused`() {
        val stranger = Key()
        val decision = decideTrust(pinned.publicKey, "1.0.0", candidate(renewed, rotation = signedRotation(stranger, renewed)))

        assertEquals(PackageErrorCode.E_KEY_MISMATCH, (decision as TrustDecision.Rejected).code)
    }

    @Test
    @DisplayName("SEC-SIG-08: a rotation claiming the pinned key as from but signed by another is refused")
    fun `rotation with forged signature is refused`() {
        val stranger = Key()
        val forged = rotationJson(pinned.publicKey, renewed.publicKey, stranger.sign("kipkit-rotation-v1\n$APP_ID\n${renewed.publicKey}"))

        assertFalse(hasValidRotation(candidate(renewed, rotation = forged), pinned.publicKey))
    }

    @Test
    @DisplayName("SEC-SIG-08: a rotation whose target differs from the package key is refused")
    fun `tampered rotation target is refused`() {
        val other = Key()
        val tampered = signedRotation(pinned, renewed).replace(renewed.publicKey, other.publicKey)

        assertFalse(hasValidRotation(candidate(renewed, rotation = tampered), pinned.publicKey))
        assertFalse(hasValidRotation(candidate(other, rotation = tampered), pinned.publicKey))
    }

    @Test
    @DisplayName("SEC-SIG-08: a rotation signed for another app id is refused")
    fun `rotation for another app is refused`() {
        val otherApp = rotationJson(pinned.publicKey, renewed.publicKey, pinned.sign("kipkit-rotation-v1\nother.app\n${renewed.publicKey}"))

        assertFalse(hasValidRotation(candidate(renewed, rotation = otherApp), pinned.publicKey))
    }

    @Test
    fun `malformed rotation files are refused`() {
        val valid = signedRotation(pinned, renewed)
        val malformed =
            listOf("not json", "[]", valid.replace("\"v\":1", "\"v\":2"), valid.replace(Regex("\"sig\":\"[^\"]+\""), "\"sig\":\"x\""))

        for (content in malformed) {
            assertFalse(hasValidRotation(candidate(renewed, rotation = content), pinned.publicKey), content)
        }
    }

    @Test
    @DisplayName("SEC-SIG-05: a valid rotation does not bypass the downgrade rule")
    fun `rotation cannot downgrade`() {
        val decision =
            decideTrust(pinned.publicKey, "2.0.0", candidate(renewed, version = "1.0.0", rotation = signedRotation(pinned, renewed)))

        assertEquals(PackageErrorCode.E_DOWNGRADE, (decision as TrustDecision.Rejected).code)
    }

    @Test
    fun `an unrotated package with the pinned key is only checked for version`() {
        assertTrue(decideTrust(pinned.publicKey, "1.0.0", candidate(pinned)) is TrustDecision.Accepted)
        val same = decideTrust(pinned.publicKey, "2.0.0", candidate(pinned))
        assertEquals(PackageErrorCode.E_DOWNGRADE, (same as TrustDecision.Rejected).code)
    }
}
