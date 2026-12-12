package dev.kipkit.launcher.runtime

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class NavigationPolicyTest {
    private val label = "aabcdefghijklmnopqrstuvwxy"
    private val policy = NavigationPolicy(label)

    @Test
    fun `navigation inside the app origin is allowed`() {
        assertEquals(NavigationDecision.Allow, policy.classify("https://$label.kipkit.invalid/page", isMainFrame = true))
    }

    @Test
    fun `SEC-RT-08 external https asks before opening the system browser`() {
        assertEquals(
            NavigationDecision.OpenExternally("https://example.com/a?b=c"),
            policy.classify("https://example.com/a?b=c", isMainFrame = true),
        )
    }

    @Test
    fun `external https inside a frame is blocked instead of asking`() {
        assertEquals(NavigationDecision.Block, policy.classify("https://example.com/", isMainFrame = false))
    }

    @Test
    fun `SEC-RT-09 dangerous schemes are blocked`() {
        val urls =
            listOf(
                "intent://scan/#Intent;scheme=zxing;end",
                "javascript:alert(1)",
                "file:///data/data/dev.kipkit.launcher/databases/x",
                "content://com.android.contacts/contacts",
                "http://example.com/",
                "data:text/html,<script>1</script>",
                "blob:https://$label.kipkit.invalid/id",
                "about:blank",
                "market://details?id=x",
                "kipkit://install?code=x",
                "",
            )

        urls.forEach { assertEquals(NavigationDecision.Block, policy.classify(it, isMainFrame = true), it) }
    }

    @Test
    fun `another app origin or a different port on ours is blocked`() {
        assertEquals(NavigationDecision.Block, policy.classify("https://abbbbbbbbbbbbbbbbbbbbbbbbb.kipkit.invalid/", isMainFrame = true))
        assertEquals(NavigationDecision.Block, policy.classify("https://$label.kipkit.invalid:444/", isMainFrame = true))
    }

    @Test
    fun `a host that only starts like ours is external`() {
        assertEquals(
            NavigationDecision.OpenExternally("https://$label.kipkit.invalid.evil.com/"),
            policy.classify("https://$label.kipkit.invalid.evil.com/", isMainFrame = true),
        )
    }
}
