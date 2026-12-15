package dev.kipkit.launcher.runtime

import android.webkit.WebView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

private const val APP_ID = "dev.example.egress"
private const val SETTLE_MILLISECONDS = 1_200L
private const val STUN_BUFFER_BYTES = 2_048

/** Channels that are navigations: the page must stay and the user is asked before anything is opened (SEC-RT-08). */
private val NAVIGATION_CHANNELS = setOf("form", "windowOpen", "anchorBlank", "metaRefresh", "locationAssign")

/** Hints the engine acts on without a request; `preconnect` and `dns-prefetch` are a known limit (docs/02-security.md, SEC-RT-27). */
private val SPECULATIVE_CHANNELS =
    setOf(
        "linkPrefetch",
        "linkPrerender",
        "linkModulepreload",
        "linkPreload",
        "linkManifest",
        "linkIcon",
        "speculationRules",
    )
private val CONNECTION_HINT_CHANNELS = setOf("linkPreconnect", "linkPreconnectCredentials", "linkDnsPrefetch", "linkHtml")

// SEC-RT-26..29: nothing leaves the app for a host it did not declare, through any channel the web platform offers.
// The oracle is a listener the test owns (TCP for connections, UDP for STUN): a connection or a datagram means a leak.
@Suppress("ktlint:standard:function-naming")
@RunWith(AndroidJUnit4::class)
class NetworkEgressTest {
    private val host = FakeRuntimeHost()
    private val running = mutableListOf<RunningApp>()
    private val connections = AtomicInteger()
    private val datagrams = AtomicInteger()
    private lateinit var tcp: ServerSocket
    private lateinit var udp: DatagramSocket

    private val loopback: InetAddress = InetAddress.getByName("127.0.0.1")
    private val url get() = "https://127.0.0.1:${tcp.localPort}/leak"
    private val stunUrl get() = "stun:127.0.0.1:${udp.localPort}"

    @Before
    fun startListeners() {
        tcp = ServerSocket(0, 50, loopback)
        udp = DatagramSocket(0, loopback)
        thread(isDaemon = true) {
            try {
                while (true) tcp.accept().also { connections.incrementAndGet() }.close()
            } catch (_: SocketException) {
                // the test closed the listener
            }
        }
        thread(isDaemon = true) {
            try {
                val buffer = DatagramPacket(ByteArray(STUN_BUFFER_BYTES), STUN_BUFFER_BYTES)
                while (true) {
                    udp.receive(buffer)
                    datagrams.incrementAndGet()
                }
            } catch (_: SocketException) {
                // the test closed the listener
            }
        }
        val app = installProbeApp(APP_ID, LABEL_A)
        host.apps[APP_ID] = app
        MiniAppWebData.clear(InstrumentationRegistry.getInstrumentation().targetContext, app)
    }

    @After
    fun stopEverything() {
        running.forEach { it.destroy() }
        tcp.close()
        udp.close()
    }

    private fun open(): RunningApp = RunningApp(installProbeApp(APP_ID, LABEL_A), host).also { running += it }

    private fun channelNames(): List<String> {
        val names = JSONArray(open().run("egressNames"))
        return List(names.length()) { names.getString(it) }
    }

    /** Runs [name] in a fresh page, waits, and returns how many connections the listener saw. */
    private fun connectionsFrom(name: String): Pair<Int, RunningApp> {
        val before = connections.get()
        val app = open()
        app.run("egress", JSONObject(mapOf("name" to name, "url" to url)).toString())
        Thread.sleep(SETTLE_MILLISECONDS)
        return connections.get() - before to app
    }

    private fun assertNoConnection(names: Collection<String>) {
        val leaks = names.filter { connectionsFrom(it).first > 0 }
        assertEquals("channels that reached an undeclared host: $leaks", emptyList<String>(), leaks)
    }

    @Test
    fun SEC_RT_26_noDataChannelReachesAnUndeclaredHost() {
        val names = channelNames()
        assertTrue(names.size > 30)

        assertNoConnection(names - NAVIGATION_CHANNELS - CONNECTION_HINT_CHANNELS - SPECULATIVE_CHANNELS)
    }

    @Test
    fun SEC_RT_27_speculativeLoadsOpenNoConnection() = assertNoConnection(SPECULATIVE_CHANNELS)

    @Test
    fun SEC_RT_27_speculativeLoadingAndAttributionReportingAreOff() {
        val app = open()
        val statuses = mutableMapOf<String, Int>()

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val settings = app.webView.settings
            if (WebViewFeature.isFeatureSupported(WebViewFeature.SPECULATIVE_LOADING)) {
                statuses["speculative"] = WebSettingsCompat.getSpeculativeLoadingStatus(settings)
            }
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ATTRIBUTION_REGISTRATION_BEHAVIOR)) {
                statuses["attribution"] = WebSettingsCompat.getAttributionRegistrationBehavior(settings)
            }
        }

        assertEquals(WebSettingsCompat.SPECULATIVE_LOADING_DISABLED, statuses["speculative"])
        statuses["attribution"]?.let { assertEquals(WebSettingsCompat.ATTRIBUTION_BEHAVIOR_DISABLED, it) }
    }

    @Test
    fun SEC_RT_29_navigationsNeedTheUsersConfirmationAndOpenNoConnection() {
        NAVIGATION_CHANNELS.forEach { name ->
            val (count, app) = connectionsFrom(name)
            assertEquals("$name connected", 0, count)
            assertEquals("$name left the app", "https://$LABEL_A.kipkit.invalid", app.evaluate("location.origin"))
        }
    }

    @Test
    fun SEC_RT_28_webRtcIsGoneEverywhereAndSendsNoStunPackets() {
        val app = open()

        val constructors = JSONArray(app.run("constructors"))
        assertEquals(
            List(constructors.length()) { constructors.getString(it) }.filter { !it.endsWith(":undefined") },
            emptyList<String>(),
        )
        assertEquals("undefined,undefined", app.run("webrtcInWorker"))
        val outcomes =
            listOf("webrtcFromSrcdoc", "webrtcFromSandboxedSrcdoc", "webrtcDirect").associateWith { test ->
                val result = app.runWithString(test, stunUrl)
                Thread.sleep(SETTLE_MILLISECONDS)
                "$result, datagrams so far: ${datagrams.get()}"
            }
        assertEquals(outcomes.toString(), 0, datagrams.get())
    }

    @Test
    fun controlAPlainWebViewSendsStunPackets() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        lateinit var webView: WebView
        val script =
            "const c=new RTCPeerConnection({iceServers:[{urls:'$stunUrl'}]});c.createDataChannel('x');c.createOffer().then(o=>c.setLocalDescription(o))"
        instrumentation.runOnMainSync {
            webView = WebView(instrumentation.targetContext)
            webView.settings.javaScriptEnabled = true
            webView.loadDataWithBaseURL("https://control.invalid/", "<script>$script</script>", "text/html", "utf-8", null)
        }
        Thread.sleep(SETTLE_MILLISECONDS * 3)
        instrumentation.runOnMainSync { webView.destroy() }

        assertTrue("the UDP oracle sees nothing, so the WebRTC test proves nothing", datagrams.get() > 0)
    }

    @Test
    fun controlAPlainWebViewDoesReachTheListener() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        lateinit var webView: WebView
        instrumentation.runOnMainSync {
            webView = WebView(instrumentation.targetContext)
            webView.settings.javaScriptEnabled = true
            webView.loadDataWithBaseURL(
                "https://control.invalid/",
                "<link rel=preconnect href=\"$url\"><img src=\"$url\">",
                "text/html",
                "utf-8",
                null,
            )
        }
        Thread.sleep(SETTLE_MILLISECONDS * 2)
        instrumentation.runOnMainSync { webView.destroy() }

        assertTrue("the TCP oracle sees nothing, so the other tests prove nothing", connections.get() > 0)
    }
}
