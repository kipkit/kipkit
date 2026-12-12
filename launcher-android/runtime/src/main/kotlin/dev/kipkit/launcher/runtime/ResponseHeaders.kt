package dev.kipkit.launcher.runtime

internal const val HEADER_CSP = "Content-Security-Policy"

/** docs/specs/launcher-android.md#resource-server, step 3. */
internal fun appResponseHeaders(contentSecurityPolicy: String): Map<String, String> =
    mapOf(
        HEADER_CSP to contentSecurityPolicy,
        "X-Content-Type-Options" to "nosniff",
        "Referrer-Policy" to "no-referrer",
        "Cross-Origin-Opener-Policy" to "same-origin",
    )
