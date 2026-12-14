package dev.kipkit.launcher.selfupdate

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import okio.BufferedSource
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private const val MAX_REDIRECTS = 5
private const val FEED_TIMEOUT_SECONDS = 15L
private const val APK_TIMEOUT_SECONDS = 600L
private const val CHUNK_BYTES = 64L * 1024
private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

class UpdateException(
    val code: String,
    message: String,
) : Exception(message)

/** Where releases come from. [UpdateDownload] is the network one. */
interface ReleaseSource {
    fun fetchFeed(url: String): String

    fun downloadApk(
        release: LauncherRelease,
        target: File,
    )
}

/** Plain https GETs for the launcher update: every hop https, bodies capped (SEC-UPD-01..03). */
class UpdateDownload(
    client: OkHttpClient,
) : ReleaseSource {
    private val client =
        client
            .newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

    /** The feed body as text, at most [MAX_FEED_BYTES]. */
    override fun fetchFeed(url: String): String {
        val buffer = Buffer()
        get(url, FEED_TIMEOUT_SECONDS) { source -> copyCapped(source, MAX_FEED_BYTES) { buffer.writeAll(it) } }
        return buffer.readUtf8()
    }

    /** Downloads [release]'s APK into [target]; on any failure [target] does not exist afterwards. */
    override fun downloadApk(
        release: LauncherRelease,
        target: File,
    ) {
        val partial = File(target.parentFile, "${target.name}.part")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            partial.outputStream().use { out ->
                get(release.apkUrl, APK_TIMEOUT_SECONDS) { source ->
                    copyCapped(source, release.size) { buffer ->
                        val bytes = buffer.readByteArray()
                        digest.update(bytes)
                        out.write(bytes)
                    }
                }
            }
            if (partial.length() != release.size) throw UpdateException("E_UPDATE_INTEGRITY", "Size differs from the release")
            if (digest.digest().toHex() != release.sha256) throw UpdateException("E_UPDATE_INTEGRITY", "SHA-256 differs from the release")
            if (!partial.renameTo(target)) throw UpdateException("E_UPDATE_FAILED", "Could not store the update")
        } finally {
            partial.delete()
        }
    }

    private fun get(
        start: String,
        timeoutSeconds: Long,
        read: (BufferedSource) -> Unit,
    ) {
        var url = start.toHttpUrlOrNull() ?: throw UpdateException("E_UPDATE_INSECURE", "Not a valid address")
        val timed = client.newBuilder().callTimeout(timeoutSeconds, TimeUnit.SECONDS).build()
        repeat(MAX_REDIRECTS + 1) {
            if (!url.isHttps) throw UpdateException("E_UPDATE_INSECURE", "Refusing a non-https address on ${url.host}")
            val next =
                try {
                    timed.newCall(Request.Builder().url(url).build()).execute().use { response -> handle(response, read) }
                } catch (_: IOException) {
                    throw UpdateException("E_UPDATE_UNREACHABLE", "Could not reach ${url.host}")
                }
            url = next ?: return
        }
        throw UpdateException("E_UPDATE_UNREACHABLE", "Too many redirects")
    }

    /** Reads the body and returns null, or returns where a redirect points. */
    private fun handle(
        response: Response,
        read: (BufferedSource) -> Unit,
    ): HttpUrl? =
        when {
            response.code in REDIRECT_CODES ->
                response.header("Location")?.let { response.request.url.resolve(it) }
                    ?: throw UpdateException("E_UPDATE_UNREACHABLE", "Redirect without a usable Location")
            !response.isSuccessful -> throw UpdateException("E_UPDATE_UNREACHABLE", "HTTP ${response.code}")
            else -> {
                read(response.body.source())
                null
            }
        }
}

private fun copyCapped(
    source: BufferedSource,
    maxBytes: Long,
    sink: (Buffer) -> Unit,
) {
    var total = 0L
    val buffer = Buffer()
    while (true) {
        val read = source.read(buffer, CHUNK_BYTES)
        if (read == -1L) return
        total += read
        if (total > maxBytes) throw UpdateException("E_UPDATE_TOO_LARGE", "Response is over $maxBytes bytes")
        sink(buffer)
        buffer.clear()
    }
}

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
