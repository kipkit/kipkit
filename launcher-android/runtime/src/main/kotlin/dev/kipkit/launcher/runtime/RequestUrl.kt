package dev.kipkit.launcher.runtime

import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

internal class RequestUrl(
    val scheme: String,
    val host: String,
    val port: Int,
) {
    val isHttps: Boolean get() = scheme == "https"

    companion object {
        /** `null` when the URL is malformed or has no host: callers treat that as blocked. */
        fun parse(url: String): RequestUrl? {
            val uri =
                try {
                    URI(url)
                } catch (_: URISyntaxException) {
                    return null
                }
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
            val host = uri.host?.lowercase(Locale.ROOT) ?: return null
            val port = if (uri.port == -1) defaultPort(scheme) else uri.port
            return RequestUrl(scheme, host, port)
        }

        private fun defaultPort(scheme: String): Int = if (scheme == "https") HTTPS_PORT else -1
    }
}
