package dev.kipkit.launcher.corepackage

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class FingerprintTest {
    @Test
    @DisplayName("fingerprint matches the TypeScript implementation for the author A test key")
    fun `fingerprint of the test key`() {
        assertEquals("PYNY-2JAG-3OOQ-3SNL", authorFingerprint("G0Y2-OfXKRALAcTPJN8mLcZOfgUlP_CQ1xqQLiU7120"))
    }
}
