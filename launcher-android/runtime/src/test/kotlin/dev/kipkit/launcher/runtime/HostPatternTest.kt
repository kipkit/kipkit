package dev.kipkit.launcher.runtime

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HostPatternTest {
    @Test
    fun `accepts exactly what the manifest schema accepts`() {
        listOf("api.example.com", "*.example.com", "a-b.example.co.uk", "x.com:8443", "*.x.com:1").forEach {
            assertNotNull(HostPattern.parse(it), it)
        }
    }

    @Test
    fun `rejects anything else`() {
        listOf(
            "",
            "example",
            "*",
            "*.*.example.com",
            "api.*.example.com",
            "Example.com",
            "https://example.com",
            "example.com/path",
            "example.com:",
            "example.com:99999",
            "-a.example.com",
            "a_b.example.com",
            "10.0.0.1",
            "example.com ",
            "a.com;b",
        ).forEach { assertNull(HostPattern.parse(it), it) }
    }

    @Test
    fun `an exact pattern matches only its host and port`() {
        val pattern = requireNotNull(HostPattern.parse("api.example.com"))

        assertTrue(pattern.matches("api.example.com", 443))
        assertFalse(pattern.matches("api.example.com", 80))
        assertFalse(pattern.matches("x.api.example.com", 443))
    }
}
