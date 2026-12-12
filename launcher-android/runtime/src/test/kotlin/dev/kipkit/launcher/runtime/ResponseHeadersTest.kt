package dev.kipkit.launcher.runtime

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ResponseHeadersTest {
    @Test
    fun `every app response carries the hardening headers of the resource server spec`() {
        val headers = appResponseHeaders("default-src 'self'")

        assertEquals(
            mapOf(
                "Content-Security-Policy" to "default-src 'self'",
                "X-Content-Type-Options" to "nosniff",
                "Referrer-Policy" to "no-referrer",
                "Cross-Origin-Opener-Policy" to "same-origin",
            ),
            headers,
        )
    }
}
