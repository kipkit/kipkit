package dev.kipkit.launcher.install

// Only for the opaque app label (AppLabel.kt); the author fingerprint lives in :core-package.
import java.security.MessageDigest

private const val BITS_PER_CHARACTER = 5
private const val BITS_PER_BYTE = 8
private const val CHARACTER_MASK = 0x1f
internal const val LOWERCASE_ALPHABET = "abcdefghijklmnopqrstuvwxyz234567"

internal fun sha256(content: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(content)

/** First [characters] characters of the RFC 4648 Base32 encoding of [bytes] (no padding), using [alphabet]. */
internal fun base32Prefix(
    bytes: ByteArray,
    characters: Int,
    alphabet: String,
): String {
    val output = StringBuilder()
    var buffer = 0
    var bufferedBits = 0
    for (byte in bytes) {
        buffer = (buffer shl BITS_PER_BYTE) or (byte.toInt() and 0xff)
        bufferedBits += BITS_PER_BYTE
        while (bufferedBits >= BITS_PER_CHARACTER && output.length < characters) {
            bufferedBits -= BITS_PER_CHARACTER
            output.append(alphabet[(buffer ushr bufferedBits) and CHARACTER_MASK])
        }
        buffer = buffer and ((1 shl bufferedBits) - 1)
    }
    return output.toString()
}
