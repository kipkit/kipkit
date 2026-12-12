package dev.kipkit.launcher.corepackage

private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
private const val BITS_PER_CHARACTER = 5
private const val BITS_PER_BYTE = 8
private const val CHARACTER_MASK = 0x1f

/** RFC 4648 Base32 without padding. */
internal fun encodeBase32(bytes: ByteArray): String {
    val output = StringBuilder()
    var buffer = 0
    var bufferedBits = 0
    for (byte in bytes) {
        buffer = (buffer shl BITS_PER_BYTE) or (byte.toInt() and 0xff)
        bufferedBits += BITS_PER_BYTE
        while (bufferedBits >= BITS_PER_CHARACTER) {
            bufferedBits -= BITS_PER_CHARACTER
            output.append(ALPHABET[(buffer ushr bufferedBits) and CHARACTER_MASK])
        }
        buffer = buffer and ((1 shl bufferedBits) - 1)
    }
    if (bufferedBits > 0) {
        output.append(ALPHABET[(buffer shl (BITS_PER_CHARACTER - bufferedBits)) and CHARACTER_MASK])
    }
    return output.toString()
}
