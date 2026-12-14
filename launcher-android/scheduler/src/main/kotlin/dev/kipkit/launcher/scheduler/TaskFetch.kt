package dev.kipkit.launcher.scheduler

import dev.kipkit.launcher.runtime.HostAllowList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.Buffer
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val MAX_URL_CHARS = 2048
private const val MAX_HEADERS = 32
private val METHODS = setOf("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE")
private val FORBIDDEN_HEADERS = setOf("host", "content-length", "transfer-encoding", "connection", "upgrade")
private val REDIRECTS = setOf(301, 302, 303, 307, 308)
private val KEEP_METHOD_REDIRECTS = setOf(307, 308)
private const val READ_CHUNK = 8192L

/**
 * `ctx.fetch` of a background task (docs/specs/launcher-android.md#background-tasks). HTTPS only, hosts of the app's
 * `network.connect` only (SEC-BG-01), redirects followed by hand so every hop is checked again, a response over the limit is refused.
 */
internal class TaskFetch(
    client: OkHttpClient,
    private val allowed: HostAllowList,
    private val limits: TaskLimits,
) {
    private val client =
        client
            .newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .callTimeout(limits.fetchTimeoutMillis, TimeUnit.MILLISECONDS)
            .build()
    private var fetches = 0

    /** The envelope (see [okEnvelope]) for one `fetch` call; [params] is the object the task passed. */
    suspend fun fetch(params: JsonElement): String {
        if (++fetches > limits.maxFetchesPerRun) return errorEnvelope("E_RATE_LIMITED", "too many fetches in one run")
        val request =
            when (val parsed = parse(params)) {
                is Parsed.Bad -> return errorEnvelope("E_INVALID_ARGUMENT", parsed.message)
                is Parsed.Ok -> parsed
            }
        return try {
            withContext(Dispatchers.IO) { send(request) }
        } catch (_: IOException) {
            errorEnvelope("E_INTERNAL", "network error")
        }
    }

    private fun send(first: Parsed.Ok): String {
        var url = first.url
        var method = first.method
        var body = first.body
        var hops = 0
        while (true) {
            if (!isAllowed(url)) return errorEnvelope("E_PERMISSION_DENIED", "host not allowed: ${url.host}")
            client.newCall(build(url, method, first.headers, body)).execute().use { response ->
                if (response.code in REDIRECTS) {
                    val next = response.header("Location")?.let { url.resolve(it) }
                    if (next == null || ++hops > limits.maxRedirects) return errorEnvelope("E_INTERNAL", "too many redirects")
                    if (response.code !in KEEP_METHOD_REDIRECTS && method != "HEAD") {
                        method = "GET"
                        body = null
                    }
                    url = next
                    return@use
                }
                return reply(response)
            }
        }
    }

    private fun isAllowed(url: HttpUrl): Boolean = url.scheme == "https" && allowed.allows(url.host, url.port)

    private fun build(
        url: HttpUrl,
        method: String,
        headers: Map<String, String>,
        body: String?,
    ): Request {
        val builder = Request.Builder().url(url)
        headers.forEach { (name, value) -> builder.header(name, value) }
        builder.method(method, body?.toRequestBody() ?: if (method in setOf("POST", "PUT", "PATCH")) ByteArray(0).toRequestBody() else null)
        return builder.build()
    }

    private fun reply(response: okhttp3.Response): String {
        val source = response.body.source()
        val declared = response.body.contentLength()
        if (declared > limits.maxResponseBytes) return errorEnvelope("E_QUOTA_EXCEEDED", "response too large")
        val buffer = Buffer()
        while (buffer.size <= limits.maxResponseBytes) {
            if (source.read(buffer, READ_CHUNK) == -1L) break
        }
        if (buffer.size > limits.maxResponseBytes) return errorEnvelope("E_QUOTA_EXCEEDED", "response too large")
        val charset = response.body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
        return okEnvelope(
            buildJsonObject {
                put("status", response.code)
                put(
                    "headers",
                    JsonObject(
                        response.headers.names().associate {
                            it.lowercase() to
                                JsonPrimitive(response.headers.values(it).joinToString(", "))
                        },
                    ),
                )
                put("body", buffer.readString(charset))
            },
        )
    }

    private sealed interface Parsed {
        class Bad(
            val message: String,
        ) : Parsed

        class Ok(
            val url: HttpUrl,
            val method: String,
            val headers: Map<String, String>,
            val body: String?,
        ) : Parsed
    }

    private fun parse(params: JsonElement): Parsed {
        val fields = params as? JsonObject ?: return Parsed.Bad("params must be an object")
        val text = (fields["url"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return Parsed.Bad("url must be a string")
        if (text.length > MAX_URL_CHARS) return Parsed.Bad("url is too long")
        val url = text.toHttpUrlOrNull() ?: return Parsed.Bad("url is not valid")
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return Parsed.Bad("url must not carry credentials")
        val method = ((fields["method"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: "GET").uppercase()
        if (method !in METHODS) return Parsed.Bad("method is not supported")
        val headers = parseHeaders(fields["headers"]) ?: return Parsed.Bad("headers are not valid")
        val body = bodyOf(fields["body"]) ?: return Parsed.Bad("body must be a string of at most ${limits.maxRequestBodyBytes} bytes")
        if (body.text != null && (method == "GET" || method == "HEAD")) return Parsed.Bad("$method has no body")
        return Parsed.Ok(url, method, headers, body.text)
    }

    /** `null` when the body is not a string or is too big; a [Body] with no text when there is none. */
    private fun bodyOf(value: JsonElement?): Body? {
        if (value == null || value is JsonNull) return Body(null)
        val text = (value as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
        return if (text.toByteArray().size > limits.maxRequestBodyBytes) null else Body(text)
    }

    private class Body(
        val text: String?,
    )

    private fun parseHeaders(value: JsonElement?): Map<String, String>? {
        if (value == null || value is JsonNull) return emptyMap()
        val fields = value as? JsonObject ?: return null
        if (fields.size > MAX_HEADERS) return null
        val result = linkedMapOf<String, String>()
        for ((name, header) in fields) {
            val content = (header as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
            if (name.lowercase() in FORBIDDEN_HEADERS || !isValidHeader(name, content)) return null
            result[name] = content
        }
        return result
    }

    private fun isValidHeader(
        name: String,
        value: String,
    ): Boolean =
        try {
            Request.Builder().url("https://example.com/").header(name, value)
            true
        } catch (_: IllegalArgumentException) {
            false
        }
}
