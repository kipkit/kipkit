package dev.kipkit.launcher.runtime

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RequestPolicyTest {
    private val label = "aabcdefghijklmnopqrstuvwxy"
    private val policy = RequestPolicy(label, listOf("api.example.com", "*.cdn.example.org", "port.example.com:8443"), allowLan = false)

    private fun classify(url: String) = policy.classify(url)

    @Test
    fun `the app origin is served from the app directory`() {
        assertEquals(RequestDecision.ServeApp, classify("https://$label.kipkit.invalid/index.html"))
        assertEquals(RequestDecision.ServeApp, classify("https://${label.uppercase()}.kipkit.invalid/"))
    }

    @Test
    fun `SEC-RT-03 another app origin is blocked`() {
        assertEquals(RequestDecision.Block, classify("https://abbbbbbbbbbbbbbbbbbbbbbbbb.kipkit.invalid/index.html"))
        assertEquals(RequestDecision.Block, classify("https://$label.kipkit.invalid:8443/index.html"))
    }

    @Test
    fun `SEC-RT-04 declared hosts pass and everything else is blocked`() {
        assertEquals(RequestDecision.Allow, classify("https://api.example.com/v1/items"))
        assertEquals(RequestDecision.Block, classify("https://example.com/"))
        assertEquals(RequestDecision.Block, classify("https://evil.com/api.example.com"))
        assertEquals(RequestDecision.Block, classify("https://api.example.com.evil.com/"))
        assertEquals(RequestDecision.Block, classify("https://notapi.example.com/"))
    }

    @Test
    fun `wildcards cover subdomains but not the apex`() {
        assertEquals(RequestDecision.Allow, classify("https://a.cdn.example.org/x.png"))
        assertEquals(RequestDecision.Allow, classify("https://a.b.cdn.example.org/x.png"))
        assertEquals(RequestDecision.Block, classify("https://cdn.example.org/x.png"))
        assertEquals(RequestDecision.Block, classify("https://evilcdn.example.org/x.png"))
    }

    @Test
    fun `ports must match the declared one or default to 443`() {
        assertEquals(RequestDecision.Allow, classify("https://api.example.com:443/"))
        assertEquals(RequestDecision.Block, classify("https://api.example.com:8443/"))
        assertEquals(RequestDecision.Allow, classify("https://port.example.com:8443/"))
        assertEquals(RequestDecision.Block, classify("https://port.example.com/"))
    }

    @Test
    fun `SEC-RT-06 cleartext and other schemes are never allowed`() {
        assertEquals(RequestDecision.Block, classify("http://api.example.com/"))
        assertEquals(RequestDecision.Block, classify("ws://api.example.com/"))
        assertEquals(RequestDecision.Block, classify("file:///data/data/x"))
        assertEquals(RequestDecision.Block, classify("data:text/html,hi"))
    }

    @Test
    fun `userinfo and malformed URLs cannot smuggle a host`() {
        assertEquals(RequestDecision.Block, classify("https://api.example.com@evil.com/"))
        assertEquals(RequestDecision.Block, classify("https://evil.com\\@api.example.com/"))
        assertEquals(RequestDecision.Block, classify("https://api.example.com .evil.com/"))
        assertEquals(RequestDecision.Block, classify("not a url"))
        assertEquals(RequestDecision.Block, classify(""))
    }

    @Test
    fun `a wildcard over the origin domain never reaches another app`() {
        val greedy = RequestPolicy(label, listOf("*.kipkit.invalid"), allowLan = false)

        assertEquals(RequestDecision.Block, greedy.classify("https://abbbbbbbbbbbbbbbbbbbbbbbbb.kipkit.invalid/"))
    }

    @Test
    fun `network lan allows https to local network names and nothing else`() {
        val lan = RequestPolicy(label, emptyList(), allowLan = true)

        listOf(
            "https://nas.local/",
            "https://a.b.local/x",
            "https://pc.ts.net/",
            "https://printer.lan/",
            "https://hub.home.arpa/",
        ).forEach {
            assertEquals(RequestDecision.Allow, lan.classify(it), it)
        }
        listOf(
            "http://nas.local/",
            "https://nas.local:8443/",
            "https://local/",
            "https://ts.net/",
            "https://nas.local.evil.com/",
            "https://evil.com/nas.local",
            "https://192.168.1.10/",
            "https://10.0.0.1:443/",
            "https://[fe80::1]/",
            "https://nas.local@evil.com/",
        ).forEach { assertEquals(RequestDecision.Block, lan.classify(it), it) }
    }

    @Test
    fun `without network lan local network names are blocked`() {
        assertEquals(RequestDecision.Block, classify("https://nas.local/"))
        assertEquals(RequestDecision.Block, classify("https://pc.ts.net/"))
    }
}
