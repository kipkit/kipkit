package dev.kipkit.launcher.runtime

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private const val APP_A = "dev.example.a"
private const val APP_B = "dev.example.b"

// Test names start with their SEC-* id; DEX 035 (minSdk 26) forbids spaces in method names, so no backticks here.
@Suppress("ktlint:standard:function-naming")
@RunWith(AndroidJUnit4::class)
class MiniAppRuntimeTest {
    private val host = FakeRuntimeHost()
    private val running = mutableListOf<RunningApp>()

    @Before
    fun resetWebData() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        listOf(APP_A to LABEL_A, APP_B to LABEL_B).forEach { (id, label) ->
            val app = installProbeApp(id, label)
            host.apps[id] = app
            MiniAppWebData.clear(context, app)
        }
    }

    @After
    fun closeApps() {
        running.forEach { it.destroy() }
    }

    private fun open(
        id: String,
        grants: Set<String> = emptySet(),
    ): RunningApp {
        val app = installProbeApp(id, if (id == APP_A) LABEL_A else LABEL_B, grants)
        host.apps[id] = app
        return RunningApp(app, host).also { running += it }
    }

    private fun RunningApp.rpc(
        method: String,
        params: String,
    ): JSONObject = JSONObject(run("rpc", """{"m":"$method","p":$params}"""))

    private fun assertForeignPageHasNoBridge(foreignUrl: String) {
        val app = open(APP_A)
        assertEquals("""{"channel":"object","init":"object","capabilities":["storage"]}""", app.run("bridge"))

        app.loadForeignPage(
            foreignUrl,
            "<title></title><script>document.title = location.origin + '|' + typeof window.__kipkit + '|' + typeof window.__kipkitInit</script>",
        )

        val origin = foreignUrl.removeSuffix("/")
        app.awaitTrue("document.title === '$origin|undefined|undefined'")
    }

    @Test
    fun SEC_RT_01_aPageFromAnotherAppOriginFindsNoBridge() = assertForeignPageHasNoBridge("https://$LABEL_B.kipkit.invalid/")

    @Test
    fun SEC_RT_01_aPageFromAnExternalOriginFindsNoBridge() = assertForeignPageHasNoBridge("https://example.org/")

    @Test
    fun SEC_RT_02_theAppOriginGetsRepliesInTheSdkEnvelope() {
        val app = open(APP_A)

        val set = app.rpc("storage.set", """{"key":"k","value":{"a":[1,2]}}""")
        val get = app.rpc("storage.get", """{"key":"k"}""")

        assertEquals(1, set.getInt("v"))
        assertTrue(set.getBoolean("ok"))
        assertEquals("""{"a":[1,2]}""", get.getJSONObject("r").toString())
    }

    @Test
    fun SEC_RT_03_appACannotReadAppBLocalstorageOrStorage() {
        val appA = open(APP_A)
        appA.runWithString("localStorageSet", "from-A")
        appA.rpc("storage.set", """{"key":"secret","value":"from-A"}""")
        assertEquals("from-A", appA.run("localStorageGet"))

        val appB = open(APP_B)

        assertEquals("null", appB.run("localStorageGet"))
        assertFalse(appB.rpc("storage.get", """{"key":"secret"}""").has("r"))
        assertEquals("from-A", appA.rpc("storage.get", """{"key":"secret"}""").getString("r"))
    }

    @Test
    fun SEC_STO_03_clearingAppDataWipesItsWebStorage() {
        val bystander = open(APP_B)
        bystander.runWithString("localStorageSet", "bystander")
        val first = open(APP_A)
        first.runWithString("localStorageSet", "kept")
        assertEquals("kept", first.run("localStorageGet"))
        first.destroy()
        running.remove(first)

        MiniAppWebData.clear(InstrumentationRegistry.getInstrumentation().targetContext, host.apps.getValue(APP_A))

        assertEquals("null", open(APP_A).run("localStorageGet"))
        assertEquals("bystander", bystander.run("localStorageGet"))
    }

    @Test
    fun SEC_RT_04_fetchToAnUndeclaredDomainIsBlocked() {
        val app = open(APP_A)

        assertEquals("blocked", app.runWithString("fetchBlocked", "https://example.org/"))
        assertEquals("blocked", app.runWithString("fetchBlocked", "http://example.org/"))
        assertEquals("blocked", app.runWithString("fetchBlocked", "https://$LABEL_B.kipkit.invalid/index.html"))
    }

    @Test
    fun SEC_RT_07_evalAndNewFunctionAreBlockedByTheCsp() {
        val app = open(APP_A)

        assertEquals("blocked", app.run("eval"))
        assertEquals("blocked", app.run("newFunction"))
    }

    @Test
    fun SEC_RT_08_externalHttpsAsksForConfirmationAndThePageStays() {
        val app = open(APP_A)

        app.runWithString("navigate", "https://example.org/page")

        waitUntil { app.externalLinks.isNotEmpty() }
        assertEquals("https://example.org/page", app.externalLinks.single().toString())
        assertTrue(app.evaluate("location.origin") == "https://$LABEL_A.kipkit.invalid")
    }

    @Test
    fun SEC_RT_09_intentFileAndContentNavigationIsBlocked() {
        val app = open(APP_A)
        val urls = listOf("intent://x#Intent;scheme=https;end", "file:///system/etc/hosts", "content://com.android.contacts/contacts")

        urls.forEach { url ->
            app.runWithString("navigate", url)
            Thread.sleep(SETTLE_MILLISECONDS)
            assertEquals(url, "https://$LABEL_A.kipkit.invalid", app.evaluate("location.origin"))
        }
        assertTrue(app.externalLinks.isEmpty())
    }

    @Test
    fun SEC_RT_10_serviceWorkerRegistrationFails() {
        val app = open(APP_A)

        assertEquals("rejected", app.run("registerServiceWorker"))
    }

    @Test
    fun SEC_RT_11_reservedPathsAre404() {
        val app = open(APP_A)

        listOf("/_kipkit/signature.json", "/_kipkit/files/abc", "/_KIPKIT/signature.json").forEach {
            val response = JSONObject(app.runWithString("fetchInfo", it))
            assertEquals(it, 404, response.getInt("status"))
            assertFalse(response.getString("body").contains(SECRET_RESERVED))
        }
    }

    @Test
    fun SEC_RT_12_encodedTraversalIs404AndNeverLeavesTheAppDirectory() {
        val app = open(APP_A)

        listOf("/..%2fsecret.txt", "/%2e%2e%2fsecret.txt", "/assets/..%2f..%2fsecret.txt", "/..%5csecret.txt").forEach {
            val response = JSONObject(app.runWithString("fetchInfo", it))
            assertEquals(it, 404, response.getInt("status"))
            assertFalse(response.getString("body").contains(SECRET_OUTSIDE))
        }
    }

    @Test
    fun filesAreServedWithTheHardeningHeadersAndTheGeneratedCsp() {
        val app = open(APP_A)

        val response = JSONObject(app.runWithString("fetchInfo", "/hello.txt"))

        assertEquals(200, response.getInt("status"))
        assertEquals("hello", response.getString("body"))
        assertEquals("nosniff", response.getString("nosniff"))
        assertEquals("no-referrer", response.getString("referrer"))
        assertEquals("same-origin", response.getString("coop"))
        assertEquals(buildContentSecurityPolicy(emptyList(), allowLan = false), response.getString("csp"))
    }

    @Test
    fun unknownExtensionlessPathsFallBackToTheEntryPage() {
        val app = open(APP_A)

        val response = JSONObject(app.runWithString("fetchInfo", "/some/route"))

        assertEquals(200, response.getInt("status"))
        assertTrue(response.getString("body").contains("window.probe"))
    }

    @Test
    fun SEC_RT_14_aMethodWhosePermissionWasNotGrantedIsDenied() {
        val app = open(APP_A)

        val reply = app.rpc("notify", """{"title":"hi"}""")

        assertFalse(reply.getBoolean("ok"))
        assertEquals("E_PERMISSION_DENIED", reply.getJSONObject("e").getString("code"))
    }

    @Test
    fun SEC_RT_16_invalidParametersAreRejected() {
        val app = open(APP_A)

        val reply = app.rpc("storage.set", """{"key":5}""")

        assertEquals("E_INVALID_ARGUMENT", reply.getJSONObject("e").getString("code"))
    }

    @Test
    fun theWebviewSettingsFollowTheLauncherSpec() {
        val app = open(APP_A)
        var settings: List<Boolean> = emptyList()

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            with(app.webView.settings) {
                settings =
                    listOf(
                        javaScriptEnabled,
                        domStorageEnabled,
                        allowFileAccess,
                        allowContentAccess,
                        safeBrowsingEnabled,
                        mediaPlaybackRequiresUserGesture,
                    )
                assertEquals(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW, mixedContentMode)
                assertFalse(javaScriptCanOpenWindowsAutomatically)
            }
        }

        assertEquals(listOf(true, true, false, false, true, true), settings)
        assertNotNull(app.currentUrl())
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline =
            System.nanoTime() +
                java.util.concurrent.TimeUnit.SECONDS
                    .toNanos(WAIT_SECONDS)
        while (!condition() && System.nanoTime() < deadline) Thread.sleep(POLL_MILLISECONDS)
        assertTrue("condition not reached in time", condition())
    }

    private companion object {
        const val WAIT_SECONDS = 10L
        const val POLL_MILLISECONDS = 100L
        const val SETTLE_MILLISECONDS = 1500L
    }
}
