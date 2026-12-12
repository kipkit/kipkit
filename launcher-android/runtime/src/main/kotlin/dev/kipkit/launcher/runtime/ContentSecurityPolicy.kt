package dev.kipkit.launcher.runtime

/** docs/specs/launcher-android.md#csp: inline scripts allowed, `eval` never (ADR 0006). */
internal fun buildContentSecurityPolicy(
    networkHosts: List<String>,
    allowLan: Boolean,
): String {
    val declared =
        networkHosts
            .mapNotNull(HostPattern::parse)
            .flatMap { listOf("https://${it.source}", "wss://${it.source}") }
    val network = if (allowLan) declared + lanSources() else declared

    fun sources(vararg own: String): String = (own.toList() + network).joinToString(" ")

    return listOf(
        "default-src 'self'",
        "script-src 'self' 'unsafe-inline' 'wasm-unsafe-eval'",
        "style-src 'self' 'unsafe-inline'",
        "img-src ${sources("'self'", "data:", "blob:")}",
        "font-src 'self' data:",
        "media-src ${sources("'self'", "blob:")}",
        "connect-src ${sources("'self'")}",
        "worker-src 'self' blob:",
        "frame-src 'none'",
        "object-src 'none'",
        "base-uri 'self'",
        "form-action 'self'",
    ).joinToString("; ")
}
