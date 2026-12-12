package dev.kipkit.launcher.runtime

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ContentSecurityPolicyTest {
    private fun directives(csp: String): Map<String, String> =
        csp.split("; ").associate { it.substringBefore(' ') to it.substringAfter(' ', "") }

    @Test
    fun `SEC-RT-07 allows inline scripts and wasm but never eval`() {
        val csp = buildContentSecurityPolicy(listOf("api.example.com"), allowLan = false)

        assertEquals("'self' 'unsafe-inline' 'wasm-unsafe-eval'", directives(csp).getValue("script-src"))
        assertFalse(Regex("(?<!wasm-)unsafe-eval").containsMatchIn(csp))
    }

    @Test
    fun `without network rules nothing but the origin is reachable`() {
        val csp = directives(buildContentSecurityPolicy(emptyList(), allowLan = false))

        assertEquals("'self'", csp.getValue("connect-src"))
        assertEquals("'self' data: blob:", csp.getValue("img-src"))
        assertEquals("'self' blob:", csp.getValue("media-src"))
        assertEquals("'none'", csp.getValue("frame-src"))
        assertEquals("'none'", csp.getValue("object-src"))
        assertEquals("'self'", csp.getValue("form-action"))
        assertEquals("'self'", csp.getValue("base-uri"))
    }

    @Test
    fun `SEC-RT-04 network patterns become https and wss sources`() {
        val csp = directives(buildContentSecurityPolicy(listOf("api.example.com", "*.cdn.example.org:8443"), allowLan = false))

        val expected = "'self' https://api.example.com wss://api.example.com https://*.cdn.example.org:8443 wss://*.cdn.example.org:8443"
        assertEquals(expected, csp.getValue("connect-src"))
        assertTrue(csp.getValue("img-src").endsWith("https://*.cdn.example.org:8443 wss://*.cdn.example.org:8443"))
        assertTrue(csp.getValue("media-src").contains("https://api.example.com"))
        assertEquals("'self' blob:", csp.getValue("worker-src"))
    }

    @Test
    fun `a pattern that is not a host cannot inject directives`() {
        val csp =
            buildContentSecurityPolicy(listOf("evil.com; script-src *", "good.example.com", "http://x.com", "10.0.0.1"), allowLan = false)

        assertEquals("'self' https://good.example.com wss://good.example.com", directives(csp).getValue("connect-src"))
        assertFalse(csp.contains("evil"))
        assertEquals(1, Regex("script-src").findAll(csp).count())
    }

    @Test
    fun `network lan adds the local network suffixes over https and wss only`() {
        val csp = directives(buildContentSecurityPolicy(listOf("api.example.com"), allowLan = true))

        val https = "https://*.local https://*.ts.net https://*.lan https://*.home.arpa"
        val lan = "$https wss://*.local wss://*.ts.net wss://*.lan wss://*.home.arpa"
        assertEquals("'self' https://api.example.com wss://api.example.com $lan", csp.getValue("connect-src"))
        assertTrue(csp.getValue("img-src").endsWith(lan))
        assertTrue(csp.getValue("media-src").endsWith(lan))
        assertFalse(csp.getValue("script-src").contains("local"))
        assertFalse(csp.getValue("worker-src").contains("local"))
    }

    @Test
    fun `without network lan no local network source appears`() {
        val csp = buildContentSecurityPolicy(listOf("api.example.com"), allowLan = false)

        assertFalse(Regex("\\.(local|lan|ts\\.net|home\\.arpa)").containsMatchIn(csp))
    }
}
