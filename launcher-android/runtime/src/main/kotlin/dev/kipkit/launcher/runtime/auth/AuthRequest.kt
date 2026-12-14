package dev.kipkit.launcher.runtime.auth

import dev.kipkit.launcher.runtime.BridgeException
import dev.kipkit.launcher.runtime.HostErrorCode
import dev.kipkit.launcher.runtime.invalid
import dev.kipkit.launcher.runtime.objectOf
import dev.kipkit.launcher.runtime.stringOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.net.URLEncoder

// docs/specs/sdk-api.md#sign-in
internal const val MAX_AUTH_URL_BYTES = 8 * 1024
internal const val MAX_CALLBACK_URL_BYTES = 8 * 1024
internal const val MIN_TIMEOUT_SECONDS = 30
internal const val MAX_TIMEOUT_SECONDS = 600
internal const val DEFAULT_TIMEOUT_SECONDS = 300
internal const val SCHEME_REDIRECT_URI = "dev.kipkit.launcher:/auth/callback"
internal const val SCHEME_RETURN_URI = "dev.kipkit.launcher:/auth/return"

private const val HTTPS_PREFIX = "https://"
private const val REDIRECT_PLACEHOLDER = "\\{redirect_uri\\}|%7[Bb]redirect_uri%7[Dd]"
private val PLACEHOLDER = Regex(REDIRECT_PLACEHOLDER)

/** The callback kinds this launcher serves; `https` is rejected while no production domain serves `assetlinks.json`. */
internal enum class AuthRedirect { Loopback, Scheme }

internal class AuthRequest(
    val url: String,
    val redirect: AuthRedirect,
    val timeoutSeconds: Int,
)

internal class AuthResult(
    val callbackUrl: String,
    val redirectUri: String,
)

/** Throws [BridgeException] for anything outside the schema or limits (SEC-RT-16, SEC-RT-20). */
internal fun parseAuthParams(params: JsonElement?): AuthRequest {
    val fields = objectOf(params, setOf("url", "redirect", "timeoutSeconds"))
    val url = fields.stringOrNull("url") ?: throw invalid("url must be a string")
    requireHttpsUrl(url)
    val timeout = if (fields.containsKey("timeoutSeconds")) timeoutOf(fields["timeoutSeconds"]) else DEFAULT_TIMEOUT_SECONDS
    val redirect = if (fields.containsKey("redirect")) redirectOf(fields.stringOrNull("redirect")) else AuthRedirect.Loopback
    return AuthRequest(url, redirect, timeout)
}

private fun redirectOf(name: String?): AuthRedirect =
    when (name) {
        "loopback" -> AuthRedirect.Loopback
        "scheme" -> AuthRedirect.Scheme
        "https" -> throw BridgeException(HostErrorCode.E_NOT_SUPPORTED, "https redirects are not supported yet")
        else -> throw invalid("redirect must be loopback, scheme or https")
    }

private fun timeoutOf(element: JsonElement?): Int {
    val seconds = (element as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
    if (seconds == null || seconds !in MIN_TIMEOUT_SECONDS..MAX_TIMEOUT_SECONDS) {
        throw invalid("timeoutSeconds must be an integer from $MIN_TIMEOUT_SECONDS to $MAX_TIMEOUT_SECONDS")
    }
    return seconds
}

/** Absolute `https` URL without user info, control characters, spaces or backslashes, within 8 KiB. Checked before anything is opened. */
internal fun requireHttpsUrl(url: String) {
    if (url.toByteArray().size > MAX_AUTH_URL_BYTES) throw invalid("url exceeds $MAX_AUTH_URL_BYTES bytes")
    if (!url.startsWith(HTTPS_PREFIX, ignoreCase = true)) throw invalid("url must be an absolute https URL")
    if (url.any { it.isWhitespace() || it.isISOControl() || it == '\\' }) throw invalid("url contains characters that are not allowed")
    val authority = url.substring(HTTPS_PREFIX.length).takeWhile { it != '/' && it != '?' && it != '#' }
    if (authority.isEmpty()) throw invalid("url has no host")
    if ('@' in authority) throw invalid("url must not contain user info")
}

/** Replaces every `{redirect_uri}` (also `%7Bredirect_uri%7D`, any hex case) with the percent-encoded [redirectUri]. */
internal fun substituteRedirectUri(
    url: String,
    redirectUri: String,
): String {
    val encoded = URLEncoder.encode(redirectUri, "UTF-8") // the Charset overload needs API 33
    return PLACEHOLDER.replace(url) { encoded }
}

/** `dev.kipkit.launcher:/auth/callback`, alone or followed by a query or fragment. */
internal fun isSchemeCallback(url: String): Boolean = hasPrefixUri(url, SCHEME_REDIRECT_URI)

internal fun isSchemeReturn(url: String): Boolean = hasPrefixUri(url, SCHEME_RETURN_URI)

private fun hasPrefixUri(
    url: String,
    base: String,
): Boolean = url.startsWith(base) && (url.length == base.length || url[base.length] == '?' || url[base.length] == '#')
