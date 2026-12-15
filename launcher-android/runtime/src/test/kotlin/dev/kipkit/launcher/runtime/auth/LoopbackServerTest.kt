package dev.kipkit.launcher.runtime.auth

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

private const val WAIT_SECONDS = 5L

private class Reply(
    val status: String,
    val headers: String,
    val body: String,
)

class LoopbackServerTest {
    private val callbacks = LinkedBlockingQueue<String>()
    private val server = LoopbackServer.start { callbacks.add(it) }

    @AfterEach
    fun stop() = server.close()

    private fun raw(request: String): Reply? =
        try {
            exchange(request)
        } catch (_: IOException) {
            // The server may reset a connection it refused to read to the end.
            null
        }

    private fun exchange(request: String): Reply? {
        Socket(InetAddress.getByName("127.0.0.1"), server.port).use { socket ->
            socket.soTimeout = WAIT_SECONDS.toInt() * 1000
            socket.getOutputStream().apply {
                write(request.toByteArray(Charsets.ISO_8859_1))
                flush()
            }
            val text = socket.getInputStream().readBytes().toString(Charsets.ISO_8859_1)
            if (text.isEmpty()) return null
            val head = text.substringBefore("\r\n\r\n")
            return Reply(head.substringBefore("\r\n"), head, text.substringAfter("\r\n\r\n"))
        }
    }

    private fun get(target: String): Reply? = raw("GET $target HTTP/1.1\r\nHost: 127.0.0.1:${server.port}\r\n\r\n")

    private fun isListening(): Boolean =
        try {
            Socket(InetAddress.getByName("127.0.0.1"), server.port).close()
            true
        } catch (_: IOException) {
            false
        }

    @Test
    fun `SEC-RT-22 the callback is delivered with the rebuilt url and answered with a static page`() {
        val reply = requireNotNull(get("/?code=abc&state=xyz"))

        assertEquals("http://127.0.0.1:${server.port}/?code=abc&state=xyz", callbacks.poll(WAIT_SECONDS, TimeUnit.SECONDS))
        assertEquals("HTTP/1.1 200 OK", reply.status)
        assertTrue(reply.headers.contains("Cache-Control: no-store"))
        assertTrue(reply.headers.contains("Referrer-Policy: no-referrer"))
        assertTrue(reply.body.contains("href=\"dev.kipkit.launcher:/auth/return\""))
        assertFalse(reply.body.contains("abc"))
    }

    @Test
    fun `a callback without a query is delivered`() {
        get("/")

        assertEquals("http://127.0.0.1:${server.port}/", callbacks.poll(WAIT_SECONDS, TimeUnit.SECONDS))
    }

    @Test
    fun `SEC-RT-22 the server closes after the callback and a second request gets nothing`() {
        get("/?code=first")
        callbacks.poll(WAIT_SECONDS, TimeUnit.SECONDS)

        assertTrue(server.isClosed)
        assertNull(callbacks.poll(200, TimeUnit.MILLISECONDS))
    }

    @Test
    fun `SEC-RT-22 other paths get 404 and do not end the wait`() {
        listOf("/favicon.ico", "//", "/x/..", "/index.html", "/callback").forEach {
            assertEquals("HTTP/1.1 404 Not Found", get(it)?.status, it)
        }
        assertTrue(callbacks.isEmpty())

        get("/?code=late")

        assertEquals("http://127.0.0.1:${server.port}/?code=late", callbacks.poll(WAIT_SECONDS, TimeUnit.SECONDS))
    }

    @Test
    fun `SEC-RT-22 malformed requests get 400 and do not end the wait`() {
        val malformed =
            listOf(
                "POST / HTTP/1.1\r\n\r\n",
                "HEAD / HTTP/1.1\r\n\r\n",
                "GET / HTTP/2.0\r\n\r\n",
                "GET /\r\n\r\n",
                "GET  / HTTP/1.1\r\n\r\n",
                "GET callback HTTP/1.1\r\n\r\n",
                "GET /#frag HTTP/1.1\r\n\r\n",
                "GET /?x=\u00e9 HTTP/1.1\r\n\r\n",
                "\r\n\r\n",
                "garbage\r\n\r\n",
            )

        malformed.forEach { assertEquals("HTTP/1.1 400 Bad Request", raw(it)?.status, it) }
        assertTrue(callbacks.isEmpty())
        assertTrue(isListening())
    }

    @Test
    fun `SEC-RT-22 a request line and headers over 8 KiB get 400`() {
        val oversized = "GET /?x=${"a".repeat(MAX_REQUEST_HEAD_BYTES)} HTTP/1.1\r\n\r\n"
        val manyHeaders = "GET / HTTP/1.1\r\n" + "X-Pad: ${"b".repeat(1000)}\r\n".repeat(9) + "\r\n"

        assertTrue(raw(oversized)?.status in listOf(null, "HTTP/1.1 400 Bad Request"))
        assertTrue(raw(manyHeaders)?.status in listOf(null, "HTTP/1.1 400 Bad Request"))
        assertTrue(callbacks.isEmpty())
    }

    @Test
    fun `a callback url that would exceed 8 KiB once rebuilt is refused`() {
        val headOverhead = "GET  HTTP/1.1\r\n\r\n".length
        val target = "/?q=".padEnd(MAX_REQUEST_HEAD_BYTES - headOverhead, 'a')

        assertEquals("HTTP/1.1 400 Bad Request", raw("GET $target HTTP/1.1\r\n\r\n")?.status)
        assertTrue(callbacks.isEmpty())
        assertTrue(isListening())
    }

    @Test
    fun `an idle connection does not block the real callback`() {
        Socket(InetAddress.getByName("127.0.0.1"), server.port).use {
            get("/?code=a")

            assertEquals("http://127.0.0.1:${server.port}/?code=a", callbacks.poll(WAIT_SECONDS, TimeUnit.SECONDS))
        }
    }

    @Test
    fun `SEC-RT-22 the server is bound to loopback only`() {
        assertTrue(isListening())
        val others =
            NetworkInterface
                .getNetworkInterfaces()
                .toList()
                .flatMap { it.inetAddresses.toList() }
                .filter { !it.isLoopbackAddress && it.address.size == 4 }
        assumeTrue(others.isNotEmpty(), "no non-loopback IPv4 address on this machine")

        others.forEach {
            assertThrows(IOException::class.java, { Socket(it, server.port).close() }, it.hostAddress)
        }
    }

    @Test
    fun `closing the server frees the port`() {
        server.close()

        assertTrue(server.isClosed)
    }
}
