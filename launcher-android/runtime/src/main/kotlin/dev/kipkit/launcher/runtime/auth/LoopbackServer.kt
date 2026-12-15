package dev.kipkit.launcher.runtime.auth

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

// docs/specs/launcher-android.md#sign-in
internal const val MAX_REQUEST_HEAD_BYTES = 8 * 1024
private const val CALLBACK_PATH = "/"
private const val READ_TIMEOUT_MILLIS = 5_000
private const val MAX_CONNECTIONS = 8
private const val BACKLOG = 8
private const val HEAD_END = 0x0D0A0D0A
private val LOOPBACK_ADDRESS: InetAddress = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
private val HTTP_VERSION = Regex("HTTP/1\\.[01]")

// Static on purpose: nothing the app or the provider sent is echoed back.
private val CALLBACK_PAGE =
    "<!doctype html><meta charset=utf-8><meta name=viewport content=\"width=device-width,initial-scale=1\">" +
        "<title>Kipkit</title><p>You can go back to the app now.</p><p><a href=\"$SCHEME_RETURN_URI\">Return to the app</a></p>"

internal sealed interface LoopbackRequest {
    /** `GET /` with its query, as sent. */
    data class Callback(
        val target: String,
    ) : LoopbackRequest

    data object NotFound : LoopbackRequest

    data object BadRequest : LoopbackRequest
}

/** Pure request-line rules of the loopback server (SEC-RT-22). */
internal fun classifyRequest(head: String): LoopbackRequest {
    val parts = head.substringBefore("\r\n").split(' ')
    if (parts.size != 3 || parts[0] != "GET" || !HTTP_VERSION.matches(parts[2])) return LoopbackRequest.BadRequest
    val target = parts[1]
    if (!target.startsWith('/') || target.any { it.code !in PRINTABLE_ASCII } || '#' in target) return LoopbackRequest.BadRequest
    return if (target.substringBefore('?') == CALLBACK_PATH) LoopbackRequest.Callback(target) else LoopbackRequest.NotFound
}

private val PRINTABLE_ASCII = 0x21..0x7e

internal interface LoopbackEndpoint : AutoCloseable {
    val port: Int
}

/**
 * Accepts exactly one `GET /` (with its query) on `127.0.0.1`, answers it with a static page and closes.
 * Other paths get 404 and malformed requests 400; neither ends the wait.
 */
internal class LoopbackServer private constructor(
    private val server: ServerSocket,
    private val onCallback: (callbackUrl: String) -> Unit,
) : LoopbackEndpoint {
    override val port: Int = server.localPort
    private val delivered = AtomicBoolean(false)
    private val openConnections = AtomicInteger(0)

    private fun start() {
        daemon("kipkit-auth-loopback", ::acceptLoop)
    }

    private fun acceptLoop() {
        while (true) {
            val client =
                try {
                    server.accept()
                } catch (_: IOException) {
                    return
                }
            if (openConnections.incrementAndGet() > MAX_CONNECTIONS) {
                openConnections.decrementAndGet()
                client.closeQuietly()
                continue
            }
            daemon("kipkit-auth-loopback-client") {
                try {
                    client.use(::serve)
                } catch (_: IOException) {
                    // The peer went away; nothing to answer.
                } finally {
                    openConnections.decrementAndGet()
                }
            }
        }
    }

    private fun serve(client: Socket) {
        client.soTimeout = READ_TIMEOUT_MILLIS
        val head =
            try {
                readHead(client.getInputStream())
            } catch (_: SocketTimeoutException) {
                return
            } ?: return
        when (val request = classifyRequest(head)) {
            LoopbackRequest.BadRequest -> reply(client, "400 Bad Request", "")
            LoopbackRequest.NotFound -> reply(client, "404 Not Found", "")
            is LoopbackRequest.Callback -> deliver(client, request)
        }
    }

    private fun deliver(
        client: Socket,
        request: LoopbackRequest.Callback,
    ) {
        val callbackUrl = "http://127.0.0.1:$port${request.target}"
        if (callbackUrl.toByteArray().size > MAX_CALLBACK_URL_BYTES) return reply(client, "400 Bad Request", "")
        if (!delivered.compareAndSet(false, true)) return
        reply(client, "200 OK", CALLBACK_PAGE)
        close()
        onCallback(callbackUrl)
    }

    override fun close() = server.closeQuietly()

    /** For tests: probing the port is racy, another test may bind the freed port at once. */
    internal val isClosed: Boolean get() = server.isClosed

    companion object {
        fun start(onCallback: (callbackUrl: String) -> Unit): LoopbackServer {
            val socket = ServerSocket(0, BACKLOG, LOOPBACK_ADDRESS)
            return LoopbackServer(socket, onCallback).also { it.start() }
        }
    }
}

/** The request line and headers, `""` when they are malformed or too long, `null` when the peer sent nothing. */
private fun readHead(input: InputStream): String? {
    val buffer = ByteArrayOutputStream()
    var lastFour = 0
    while (buffer.size() < MAX_REQUEST_HEAD_BYTES) {
        val next = input.read()
        if (next < 0) return if (buffer.size() == 0) null else ""
        buffer.write(next)
        lastFour = (lastFour shl Byte.SIZE_BITS) or next
        if (lastFour == HEAD_END) return buffer.toString("ISO-8859-1") // the Charset overload needs API 33
    }
    return ""
}

private fun reply(
    client: Socket,
    status: String,
    body: String,
) {
    val bytes = body.toByteArray(Charsets.UTF_8)
    val head =
        buildString {
            append("HTTP/1.1 $status\r\n")
            if (bytes.isNotEmpty()) append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            append("Content-Security-Policy: default-src 'none'\r\n")
            append("Connection: close\r\n\r\n")
        }
    client.getOutputStream().apply {
        write(head.toByteArray(Charsets.ISO_8859_1))
        write(bytes)
        flush()
    }
}

private fun daemon(
    name: String,
    body: () -> Unit,
) = Thread(body, name).apply { isDaemon = true }.start()

private fun Closeable.closeQuietly() {
    try {
        close()
    } catch (_: IOException) {
        // Already closed.
    }
}
