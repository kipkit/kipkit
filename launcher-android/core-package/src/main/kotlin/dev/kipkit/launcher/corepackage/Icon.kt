package dev.kipkit.launcher.corepackage

import java.nio.ByteBuffer

// docs/specs/package-format.md#fields (icon)
private const val MIN_ICON_PIXELS = 192L
private const val IHDR_TYPE_OFFSET = 12
private const val IHDR_WIDTH_OFFSET = 16
private const val IHDR_HEIGHT_OFFSET = 20
private const val MIN_PNG_BYTES = 24
private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
private val IHDR_TYPE = "IHDR".toByteArray(Charsets.US_ASCII)

private fun hasPngHeader(content: ByteArray): Boolean =
    content.size >= MIN_PNG_BYTES &&
        content.copyOfRange(0, PNG_SIGNATURE.size).contentEquals(PNG_SIGNATURE) &&
        content.copyOfRange(IHDR_TYPE_OFFSET, IHDR_TYPE_OFFSET + IHDR_TYPE.size).contentEquals(IHDR_TYPE)

/**
 * Checks raw icon bytes against the package icon rule: a PNG, square, at least 192x192.
 * Returns `null` when valid, or [PackageErrorCode.E_PKG_BAD_ICON]. The size limit is the caller's: package size
 * limits for packages, 512 KiB for registry icons (docs/specs/registry-protocol.md).
 */
public fun validateIcon(content: ByteArray): PackageErrorCode? = (checkIcon(content) as? Checked.Fail)?.code

/** The icon must be a square PNG of at least 192×192. */
internal fun checkIcon(content: ByteArray): Checked<ByteArray> {
    if (!hasPngHeader(content)) return fail(PackageErrorCode.E_PKG_BAD_ICON, "Icon is not a PNG")
    val data = ByteBuffer.wrap(content)
    val width = data.getInt(IHDR_WIDTH_OFFSET).toLong() and 0xffffffffL
    val height = data.getInt(IHDR_HEIGHT_OFFSET).toLong() and 0xffffffffL
    if (width != height || width < MIN_ICON_PIXELS) {
        return fail(PackageErrorCode.E_PKG_BAD_ICON, "Icon must be square and at least 192×192, got $width×$height")
    }
    return Checked.Pass(content)
}
