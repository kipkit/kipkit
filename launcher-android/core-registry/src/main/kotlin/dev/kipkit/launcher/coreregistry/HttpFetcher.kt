package dev.kipkit.launcher.coreregistry

import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import okio.BufferedSource
import java.io.IOException
import java.util.concurrent.TimeUnit

// docs/specs/registry-protocol.md#http-requirements
private const val MAX_REDIRECTS = 3
internal const val JSON_TIMEOUT_SECONDS = 10L
internal const val PACKAGE_TIMEOUT_SECONDS = 120L
private const val READ_CHUNK_BYTES = 8192L
private const val NOT_FOUND = 404
private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

internal class Limits(
    val maxBytes: Long,
    val timeoutSeconds: Long,
    val onProgress: (bytesRead: Long) -> Unit = {},
)

/** Every hop must be https; plain http is only accepted for the exact origin of an http [base] (developer mode). */
internal fun isPermitted(
    url: HttpUrl,
    base: HttpUrl,
): Boolean = url.isHttps || (url.scheme == base.scheme && url.host == base.host && url.port == base.port)

private sealed interface Step {
    class Done(
        val result: RegistryResult<ByteArray>,
    ) : Step

    class Redirect(
        val target: HttpUrl,
    ) : Step
}

/** Blocking GET that follows at most 3 redirects and never reads more than [Limits.maxBytes]. */
internal class HttpFetcher(
    client: OkHttpClient,
    private val base: HttpUrl,
    private val limits: Limits,
) {
    private val client =
        client
            .newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .callTimeout(limits.timeoutSeconds, TimeUnit.SECONDS)
            .build()

    fun fetch(start: HttpUrl): RegistryResult<ByteArray> {
        var url = start
        repeat(MAX_REDIRECTS + 1) {
            if (!isPermitted(url, base)) {
                return failure(RegistryErrorCode.E_REGISTRY_INSECURE, "Refusing a non-https address on ${url.host}")
            }
            when (val step = request(url)) {
                is Step.Done -> return step.result
                is Step.Redirect -> url = step.target
            }
        }
        return failure(RegistryErrorCode.E_REGISTRY_UNREACHABLE, "More than $MAX_REDIRECTS redirects")
    }

    private fun request(url: HttpUrl): Step =
        try {
            client.newCall(Request.Builder().url(url).build()).execute().use(::interpret)
        } catch (_: IOException) {
            Step.Done(failure(RegistryErrorCode.E_REGISTRY_UNREACHABLE, "Could not reach ${url.host}"))
        }

    private fun interpret(response: Response): Step =
        when {
            response.code in REDIRECT_CODES -> redirectTarget(response)
            response.code == NOT_FOUND ->
                Step.Done(
                    failure(RegistryErrorCode.E_REGISTRY_NOT_FOUND, "Not found on ${response.request.url.host}"),
                )
            !response.isSuccessful -> Step.Done(failure(RegistryErrorCode.E_REGISTRY_UNREACHABLE, "HTTP ${response.code}"))
            else -> Step.Done(readCapped(response.body.source()))
        }

    private fun redirectTarget(response: Response): Step {
        val target = response.header("Location")?.let { response.request.url.resolve(it) }
        return if (target == null) {
            Step.Done(failure(RegistryErrorCode.E_REGISTRY_UNREACHABLE, "Redirect without a usable Location"))
        } else {
            Step.Redirect(target)
        }
    }

    private fun readCapped(source: BufferedSource): RegistryResult<ByteArray> {
        val buffer = Buffer()
        while (buffer.size <= limits.maxBytes) {
            if (source.read(buffer, READ_CHUNK_BYTES) == -1L) return RegistryResult.Success(buffer.readByteArray())
            limits.onProgress(buffer.size)
        }
        return failure(RegistryErrorCode.E_REGISTRY_TOO_LARGE, "Response is over ${limits.maxBytes} bytes")
    }
}
