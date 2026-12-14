package dev.kipkit.launcher.coreregistry

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URI
import java.net.URISyntaxException
import java.net.URLDecoder
import java.util.Locale

// docs/specs/registry-protocol.md#codes
private val CODE_FORMAT = Regex("[0-9A-HJKMNP-TV-Z]{6}")
private const val CODE_SEPARATOR = '-'

// docs/specs/registry-protocol.md#references-accepted-by-the-launcher
private const val DEEP_LINK_SCHEME = "kipkit"
private const val DEEP_LINK_HOST = "install"
private const val DEEP_LINK_REGISTRY_PARAMETER = "r"
private const val DEEP_LINK_CODE_PARAMETER = "c"
private const val INSTALL_PAGE_SEGMENT = "i"

// docs/specs/registry-protocol.md#http-requirements
private const val LOOPBACK_HOST = "127.0.0.1"

/** A registry base URL (https, no trailing slash) and the code of an app in it. */
public data class RegistryReference(
    val base: String,
    val code: String,
)

private fun invalidReference(): RegistryResult.Failure = failure(RegistryErrorCode.E_REF_INVALID, "Not a kipkit reference")

/** Normalises a code: hyphens ignored, case-insensitive, Crockford alphabet. */
internal fun parseCode(raw: String): RegistryResult<String> {
    val code = raw.replace(CODE_SEPARATOR.toString(), "").uppercase(Locale.ROOT)
    return if (CODE_FORMAT.matches(code)) RegistryResult.Success(code) else invalidReference()
}

internal fun HttpUrl.asBase(): String = toString().trimEnd('/')

private fun isAllowedInsecure(
    url: HttpUrl,
    developerMode: Boolean,
): Boolean = developerMode && url.host == LOOPBACK_HOST

/** Validates a registry base URL. `http` is accepted only for `127.0.0.1` in developer mode (SEC-REG-01). */
internal fun parseBase(
    raw: String,
    developerMode: Boolean,
): RegistryResult<HttpUrl> {
    val url = raw.trim().toHttpUrlOrNull() ?: return invalidReference()
    val hasExtras = url.username.isNotEmpty() || url.password.isNotEmpty() || url.query != null || url.fragment != null
    return when {
        hasExtras -> invalidReference()
        url.isHttps || isAllowedInsecure(url, developerMode) -> RegistryResult.Success(url)
        else -> failure(RegistryErrorCode.E_REGISTRY_INSECURE, "Registries must use https")
    }
}

/** Normalises a registry base URL for settings: https, or `http://127.0.0.1` in developer mode. */
public fun parseRegistryBase(
    raw: String,
    developerMode: Boolean,
): RegistryResult<String> = parseBase(raw, developerMode).andThen { RegistryResult.Success(it.asBase()) }

private fun reference(
    base: RegistryResult<HttpUrl>,
    code: RegistryResult<String>,
): RegistryResult<RegistryReference> = base.andThen { url -> code.andThen { RegistryResult.Success(RegistryReference(url.asBase(), it)) } }

private fun parseInstallLink(
    text: String,
    developerMode: Boolean,
): RegistryResult<RegistryReference> {
    val url = text.toHttpUrlOrNull() ?: return invalidReference()
    val segments = url.encodedPathSegments.dropLastWhile { it.isEmpty() }
    if (segments.size < 2 || segments[segments.size - 2] != INSTALL_PAGE_SEGMENT) return invalidReference()
    val registryPath = segments.dropLast(2).joinToString("/")
    val registryUrl =
        url
            .newBuilder()
            .encodedPath("/$registryPath")
            .query(null)
            .fragment(null)
            .build()
    return reference(parseBase(registryUrl.toString(), developerMode), parseCode(segments.last()))
}

private fun queryParameters(rawQuery: String?): Map<String, String> =
    rawQuery.orEmpty().split('&').filter { it.isNotEmpty() }.associate { pair ->
        val name = pair.substringBefore('=')
        val value = pair.substringAfter('=', "")
        URLDecoder.decode(name, "UTF-8") to URLDecoder.decode(value, "UTF-8") // Charset overload: API 33
    }

private fun parseDeepLink(
    text: String,
    developerMode: Boolean,
): RegistryResult<RegistryReference> {
    val uri =
        try {
            URI(text)
        } catch (_: URISyntaxException) {
            return invalidReference()
        }
    if (!uri.scheme.equals(DEEP_LINK_SCHEME, ignoreCase = true) || uri.host != DEEP_LINK_HOST) return invalidReference()
    val parameters = queryParameters(uri.rawQuery)
    val registry = parameters[DEEP_LINK_REGISTRY_PARAMETER] ?: return invalidReference()
    val code = parameters[DEEP_LINK_CODE_PARAMETER] ?: return invalidReference()
    return reference(parseBase(registry, developerMode), parseCode(code))
}

private fun parseQualifiedCode(
    text: String,
    developerMode: Boolean,
): RegistryResult<RegistryReference> =
    reference(parseBase("https://${text.substringAfter('@')}", developerMode), parseCode(text.substringBefore('@')))

private fun parseBareCode(
    text: String,
    defaultRegistry: String?,
    developerMode: Boolean,
): RegistryResult<RegistryReference> {
    val code = parseCode(text)
    if (defaultRegistry == null) return failure(RegistryErrorCode.E_REF_INVALID, "No registry given and no default registry")
    return reference(parseBase(defaultRegistry, developerMode), code)
}

/**
 * Resolves a link, deep link, `CODE@host` or bare code to a registry and a code.
 * A bare code only ever resolves against [defaultRegistry] (SEC-REG-07).
 */
public fun parseReference(
    input: String,
    defaultRegistry: String?,
    developerMode: Boolean,
): RegistryResult<RegistryReference> {
    val text = input.trim()
    return when {
        text.startsWith("$DEEP_LINK_SCHEME://", ignoreCase = true) -> parseDeepLink(text, developerMode)
        text.startsWith("https://", ignoreCase = true) || text.startsWith("http://", ignoreCase = true) ->
            parseInstallLink(text, developerMode)
        '@' in text -> parseQualifiedCode(text, developerMode)
        else -> parseBareCode(text, defaultRegistry, developerMode)
    }
}
