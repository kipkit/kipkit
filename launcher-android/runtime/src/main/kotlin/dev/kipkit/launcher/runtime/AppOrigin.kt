package dev.kipkit.launcher.runtime

private const val ORIGIN_DOMAIN = "kipkit.invalid"

internal const val HTTPS_PORT = 443

/** docs/specs/launcher-android.md#per-app-origin */
internal fun appHost(label: String): String = "$label.$ORIGIN_DOMAIN"

internal fun appOrigin(label: String): String = "https://${appHost(label)}"

internal fun isAppOriginHost(host: String): Boolean = host.endsWith(".$ORIGIN_DOMAIN")
