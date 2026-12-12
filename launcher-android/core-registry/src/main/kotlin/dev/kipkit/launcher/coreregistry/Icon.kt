package dev.kipkit.launcher.coreregistry

import java.nio.ByteBuffer

// docs/specs/registry-protocol.md#resources and docs/specs/package-format.md#fields (icon)
internal const val MAX_ICON_BYTES = 512L * 1024
private const val MIN_ICON_PIXELS = 192L
private const val IHDR_TYPE_OFFSET = 12
private const val IHDR_WIDTH_OFFSET = 16
private const val IHDR_HEIGHT_OFFSET = 20
private const val MIN_PNG_BYTES = 24
private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
private val IHDR_TYPE = "IHDR".toByteArray(Charsets.US_ASCII)

/** Same rule as the package icon: a PNG, square, at least 192×192, read from the `IHDR` chunk. */
internal fun isValidIcon(content: ByteArray): Boolean {
    if (content.size < MIN_PNG_BYTES) return false
    val hasPngHeader =
        content.copyOfRange(0, PNG_SIGNATURE.size).contentEquals(PNG_SIGNATURE) &&
            content.copyOfRange(IHDR_TYPE_OFFSET, IHDR_TYPE_OFFSET + IHDR_TYPE.size).contentEquals(IHDR_TYPE)
    if (!hasPngHeader) return false
    val data = ByteBuffer.wrap(content)
    val width = data.getInt(IHDR_WIDTH_OFFSET).toLong() and 0xffffffffL
    val height = data.getInt(IHDR_HEIGHT_OFFSET).toLong() and 0xffffffffL
    return width == height && width >= MIN_ICON_PIXELS
}
