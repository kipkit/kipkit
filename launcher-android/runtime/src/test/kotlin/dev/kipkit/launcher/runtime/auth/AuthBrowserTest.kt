package dev.kipkit.launcher.runtime.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AuthBrowserTest {
    private val url = "https://accounts.example.com/authorize?x=1"

    @Test
    fun `SEC-RT-24 the page opens in a Custom Tab when the device has a provider`() {
        assertEquals(BrowserLaunch.CustomTab(url), browserLaunchFor(url, hasCustomTabsProvider = true))
    }

    @Test
    fun `SEC-RT-24 without a provider the page opens in the default browser, never inside the app`() {
        assertEquals(BrowserLaunch.ExternalBrowser(url), browserLaunchFor(url, hasCustomTabsProvider = false))
    }
}
