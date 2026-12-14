package dev.kipkit.launcher.coreregistry

import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okio.Buffer
import java.io.File
import java.net.InetAddress

private const val NOT_FOUND = 404

internal fun startLoopbackServer(dispatcher: Dispatcher): MockWebServer =
    MockWebServer().apply {
        this.dispatcher = dispatcher
        start(InetAddress.getByName("127.0.0.1"), 0)
    }

// Built from the port, not url("/"): on Linux MockWebServer names 127.0.0.1 "localhost", which the client refuses (SEC-REG-01).
internal fun MockWebServer.base(): String = "http://127.0.0.1:$port"

internal fun respond(
    code: Int = 200,
    body: ByteArray = ByteArray(0),
    headers: Map<String, String> = emptyMap(),
): MockResponse =
    MockResponse
        .Builder()
        .code(code)
        .apply { headers.forEach { (name, value) -> addHeader(name, value) } }
        .body(Buffer().write(body))
        .build()

/** Serves the files of a fixture folder, as any static host would. */
internal class DirectoryDispatcher(
    private val root: File,
) : Dispatcher() {
    override fun dispatch(request: RecordedRequest): MockResponse {
        val file = File(root, request.url.encodedPath.removePrefix("/"))
        val isInsideRoot = file.canonicalPath.startsWith(root.canonicalPath)
        return if (isInsideRoot && file.isFile) respond(body = file.readBytes()) else respond(NOT_FOUND)
    }
}

internal class FunctionDispatcher(
    private val handler: (RecordedRequest) -> MockResponse,
) : Dispatcher() {
    override fun dispatch(request: RecordedRequest): MockResponse = handler(request)
}
