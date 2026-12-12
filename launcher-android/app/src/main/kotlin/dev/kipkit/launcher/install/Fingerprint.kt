package dev.kipkit.launcher.install

import java.util.Base64

// docs/specs/signing.md#author-key
private const val FINGERPRINT_CHARACTERS = 16
private const val FINGERPRINT_GROUP = 4

/**
 * `ABCD-EFGH-JKMN-PQRS` of an author key, for the review sheet before the package exists.
 * The install flow checks the package is signed with this same key, so it is the fingerprint of what gets installed.
 */
fun authorFingerprint(publicKey: String): String =
    base32Prefix(sha256(Base64.getUrlDecoder().decode(publicKey)), FINGERPRINT_CHARACTERS, UPPERCASE_ALPHABET)
        .chunked(FINGERPRINT_GROUP)
        .joinToString("-")
