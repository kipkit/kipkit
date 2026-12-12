package dev.kipkit.launcher.runtime

import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException

private const val HTTP_OK = 200
private const val HTTP_FORBIDDEN = 403
private const val HTTP_NOT_FOUND = 404
private const val HTTP_METHOD_NOT_ALLOWED = 405

internal fun emptyResponse(
    status: Int,
    reason: String,
    headers: Map<String, String> = emptyMap(),
): WebResourceResponse = WebResourceResponse("text/plain", "utf-8", status, reason, headers, ByteArrayInputStream(ByteArray(0)))

internal fun notFoundResponse(headers: Map<String, String> = emptyMap()): WebResourceResponse =
    emptyResponse(HTTP_NOT_FOUND, "Not Found", headers)

internal fun blockedResponse(): WebResourceResponse = emptyResponse(HTTP_FORBIDDEN, "Blocked")

internal fun methodNotAllowedResponse(): WebResourceResponse = emptyResponse(HTTP_METHOD_NOT_ALLOWED, "Method Not Allowed")

/** Serves the app directory through [ResourceResolver] (docs/specs/launcher-android.md#resource-server). */
internal class AppPathHandler(
    app: InstalledApp,
) : WebViewAssetLoader.PathHandler {
    private val resolver = ResourceResolver(app.directory, app.entry)
    private val headers = appResponseHeaders(buildContentSecurityPolicy(app.networkHosts, app.networkLan))

    override fun handle(path: String): WebResourceResponse =
        when (val resolution = resolver.resolve(path)) {
            is Resolution.Found -> serve(resolution.file) ?: notFound()
            Resolution.NotFound -> notFound()
        }

    fun notFound(): WebResourceResponse = notFoundResponse(headers)

    private fun serve(file: File): WebResourceResponse? {
        val mime = mimeTypeOf(file.name)
        return try {
            WebResourceResponse(mime.type, mime.charset, HTTP_OK, "OK", headers, FileInputStream(file))
        } catch (_: IOException) {
            null
        }
    }
}
