package dev.kipkit.launcher.scheduler

import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.InetAddress

/** `api.example.com` and `evil.example.com` both resolve to the local HTTPS server; only the first is declared by the app. */
class TaskFetchTest {
    private val certificate =
        HeldCertificate
            .Builder()
            .addSubjectAlternativeName("api.example.com")
            .addSubjectAlternativeName("evil.example.com")
            .build()
    private val requests = mutableListOf<String>()
    private var routes: (RecordedRequest) -> MockResponse = { MockResponse.Builder().code(404).build() }
    private val server =
        MockWebServer().apply {
            useHttps(
                HandshakeCertificates
                    .Builder()
                    .heldCertificate(certificate)
                    .build()
                    .sslSocketFactory(),
            )
            dispatcher =
                object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse {
                        requests += request.headers["Host"] + request.url.encodedPath
                        return routes(request)
                    }
                }
            start(InetAddress.getByName("127.0.0.1"), 0)
        }
    private val trust = HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
    private val client =
        OkHttpClient
            .Builder()
            .sslSocketFactory(trust.sslSocketFactory(), trust.trustManager)
            .dns(
                object : Dns {
                    override fun lookup(hostname: String) = listOf(InetAddress.getByName("127.0.0.1"))
                },
            ).build()
    private val store = MemoryStore()
    private val notifications = RecordingNotifications()

    @AfterEach
    fun stop() = server.close()

    private fun reply(
        body: String,
        code: Int = 200,
    ) = MockResponse
        .Builder()
        .code(code)
        .body(body)
        .build()

    /** Runs a task that stores what `ctx.fetch(url)` gave, or the error code it threw, under "result". */
    private fun fetched(
        url: String,
        patterns: List<String> = listOf("api.example.com:${server.port}"),
        limits: TaskLimits = TaskLimits(),
        init: String = "undefined",
    ): String {
        val outcome =
            runBlocking {
                engine(limits, client).run(
                    job(
                        """
                        export default async function run(ctx) {
                          try {
                            const r = await ctx.fetch("$url", $init);
                            await ctx.storage.set("result", { status: r.status, ok: r.ok, body: await r.text() });
                          } catch (e) {
                            await ctx.storage.set("result", { error: e.code });
                          }
                        }
                        """.trimIndent(),
                    ),
                    callsFor("dev.acme.app", store, notifications),
                    patterns,
                )
            }
        assertEquals(TaskOutcome.Success, outcome)
        return store.values["dev.acme.app" to "result"]!!
    }

    private fun url(
        host: String,
        path: String,
    ) = "https://$host:${server.port}$path"

    @Test
    fun `a declared host is fetched over https and the task sees status and body`() {
        routes = { reply("""{"new":3}""") }

        assertEquals("""{"status":200,"ok":true,"body":"{\"new\":3}"}""", fetched(url("api.example.com", "/news")))
    }

    @Test
    fun `a task can send a JSON body and headers`() {
        var seen = ""
        routes = {
            seen = "${it.method} ${it.headers["x-key"]} ${it.body?.utf8()}"
            reply("ok")
        }

        fetched(url("api.example.com", "/p"), init = """{ method: "POST", headers: { "X-Key": "k" }, body: "{}" }""")

        assertEquals("POST k {}", seen)
    }

    @Test
    fun `SEC-BG-01 a host the app did not declare is refused and never contacted`() {
        routes = { reply("secret") }

        assertEquals("""{"error":"E_PERMISSION_DENIED"}""", fetched(url("evil.example.com", "/x")))
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `SEC-BG-01 plain http is refused even for a declared host`() {
        assertEquals("""{"error":"E_PERMISSION_DENIED"}""", fetched("http://api.example.com:${server.port}/x"))
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `SEC-BG-01 a redirect to an undeclared host is refused, one inside the allowed hosts is followed`() {
        routes = {
            when (it.url.encodedPath) {
                "/to-evil" ->
                    MockResponse
                        .Builder()
                        .code(302)
                        .addHeader("Location", url("evil.example.com", "/steal"))
                        .build()
                "/inside" ->
                    MockResponse
                        .Builder()
                        .code(302)
                        .addHeader("Location", "/final")
                        .build()
                else -> reply("final")
            }
        }

        assertEquals("""{"error":"E_PERMISSION_DENIED"}""", fetched(url("api.example.com", "/to-evil")))
        assertTrue(requests.none { it.endsWith("/steal") })
        assertEquals("""{"status":200,"ok":true,"body":"final"}""", fetched(url("api.example.com", "/inside")))
    }

    @Test
    fun `SEC-BG-01 a wildcard host, other ports and credentials in the url`() {
        routes = { reply("ok") }

        assertEquals(
            """{"status":200,"ok":true,"body":"ok"}""",
            fetched(url("api.example.com", "/"), listOf("*.example.com:${server.port}")),
        )
        assertEquals("""{"error":"E_PERMISSION_DENIED"}""", fetched(url("api.example.com", "/"), listOf("api.example.com")))
        assertEquals("""{"error":"E_INVALID_ARGUMENT"}""", fetched("https://user:pw@api.example.com:${server.port}/"))
    }

    @Test
    fun `a response over the limit is refused`() {
        routes = { reply("x".repeat(2000)) }

        assertEquals(
            """{"error":"E_QUOTA_EXCEEDED"}""",
            fetched(url("api.example.com", "/big"), limits = TaskLimits(maxResponseBytes = 1000)),
        )
    }

    @Test
    fun `a run can only fetch a limited number of times`() {
        routes = { reply("ok") }
        val outcome =
            runBlocking {
                engine(TaskLimits(maxFetchesPerRun = 2), client).run(
                    job(
                        """
                        export default async function run(ctx) {
                          const codes = [];
                          for (let i = 0; i < 3; i++) {
                            try { await ctx.fetch("${url("api.example.com", "/")}"); codes.push("ok"); } catch (e) { codes.push(e.code); }
                          }
                          await ctx.storage.set("codes", codes);
                        }
                        """.trimIndent(),
                    ),
                    callsFor("dev.acme.app", store, notifications),
                    listOf("api.example.com:${server.port}"),
                )
            }

        assertInstanceOf(TaskOutcome.Success::class.java, outcome)
        assertEquals("""["ok","ok","E_RATE_LIMITED"]""", store.values["dev.acme.app" to "codes"])
    }
}
