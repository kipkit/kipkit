package dev.kipkit.launcher.runtime

// docs/specs/permissions.md#network: names only (no IP literals, which CSP cannot express), HTTPS on the default port.
private val LAN_SUFFIXES = listOf("local", "ts.net", "lan", "home.arpa")

internal fun isLanHost(
    host: String,
    port: Int,
): Boolean = port == HTTPS_PORT && LAN_SUFFIXES.any { host.endsWith(".$it") }

internal fun lanSources(): List<String> = listOf("https", "wss").flatMap { scheme -> LAN_SUFFIXES.map { "$scheme://*.$it" } }
