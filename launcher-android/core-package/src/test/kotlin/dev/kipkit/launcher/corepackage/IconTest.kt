package dev.kipkit.launcher.corepackage

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.nio.ByteBuffer

private fun png(
    width: Int,
    height: Int,
): ByteArray {
    val bytes = ByteBuffer.allocate(33)
    bytes.put(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a))
    bytes
        .putInt(13)
        .put("IHDR".toByteArray())
        .putInt(width)
        .putInt(height)
    return bytes.array()
}

class IconTest {
    @Test
    fun `a square PNG of at least 192 pixels is valid`() {
        assertNull(validateIcon(png(192, 192)))
        assertNull(validateIcon(png(512, 512)))
    }

    @Test
    fun `non square, small or non PNG icons are E_PKG_BAD_ICON`() {
        val invalid = listOf(png(512, 256), png(191, 191), "<html>not a png</html>".toByteArray(), ByteArray(0), png(192, 192).copyOf(23))

        for (content in invalid) {
            assertEquals(PackageErrorCode.E_PKG_BAD_ICON, validateIcon(content))
        }
    }
}
