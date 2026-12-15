package dev.kipkit.launcher.install

import dev.kipkit.launcher.R
import dev.kipkit.launcher.text.UiText
import dev.kipkit.launcher.text.uiText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AppInfoTest {
    @Test
    fun `every permission of the catalog has its own plain line`() {
        val keys =
            listOf("notifications", "notifications.exact", "background", "secrets", "files.read", "files.write", "clipboard.write", "auth")
        keys.forEach { assertEquals(it, plainPermission(it).permission) }
        assertEquals(keys.size, keys.map { plainPermission(it).text }.toSet().size)
    }

    @Test
    fun `an unknown permission is shown by its own name instead of being hidden`() {
        assertEquals(UiText.Raw("future.thing"), plainPermission("future.thing").text)
    }

    @Test
    fun `permissions are listed in catalog order, unknown ones last`() {
        assertEquals(listOf("notifications", "auth", "zzz"), plainPermissions(listOf("zzz", "auth", "notifications")).map { it.permission })
    }

    @Test
    fun `a wildcard domain keeps its pattern and explains what it covers`() {
        val domains = domainsOf(listOf("api.open-meteo.com", "*.atlassian.net"))
        assertEquals("api.open-meteo.com", domains[0].pattern)
        assertNull(domains[0].note)
        assertEquals("*.atlassian.net", domains[1].pattern)
        assertEquals(uiText(R.string.page_subdomains, "atlassian.net"), domains[1].note)
    }

    @Test
    fun `the share link is the install page of a public https registry`() {
        assertEquals("https://apps.kipkit.dev/i/089MMK", shareLink("https://apps.kipkit.dev", "089MMK"))
        assertEquals("https://beta.kipkit.dev/i/089MMK", shareLink("https://beta.kipkit.dev/", "089MMK"))
        assertEquals("https://host.example/kipkit/i/ABC123", shareLink("https://host.example/kipkit", "ABC123"))
    }

    @Test
    fun `there is no share link without a public registry`() {
        assertNull(shareLink(null, null))
        assertNull(shareLink("https://apps.kipkit.dev", null))
        assertNull(shareLink("http://apps.example.com", "ABC123"))
        assertNull(shareLink("http://127.0.0.1:8080", "ABC123"))
        assertNull(shareLink("https://localhost", "ABC123"))
        assertNull(shareLink("https://app.localhost", "ABC123"))
    }

    @Test
    fun `sizes pick the largest readable unit and keep the number as an argument`() {
        assertEquals(uiText(R.string.size_bytes, 512L), formatSize(512))
        assertEquals(uiText(R.string.size_kilobytes, 2.0), formatSize(2048))
        assertEquals(uiText(R.string.size_megabytes, 1.5), formatSize(1_572_864))
    }

    @Test
    fun `a failure code maps to its sentence and unknown codes to the generic one`() {
        assertEquals(UiText.Res(R.string.failure_key_mismatch), describeFailure("E_KEY_MISMATCH"))
        assertEquals(UiText.Res(R.string.failure_package), describeFailure("E_PKG_TOO_BIG"))
        assertEquals(UiText.Res(R.string.failure_generic), describeFailure("E_SOMETHING_NEW"))
    }
}
