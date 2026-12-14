package dev.kipkit.launcher.runtime

/**
 * The hosts an app may reach, from its stored `network_rules` patterns (declared hosts and, with `network.lan`, the local suffixes).
 * HTTPS only, default port 443 unless the pattern names one. Used by background tasks; the app window has [RequestPolicy].
 */
public class HostAllowList(
    patterns: List<String>,
) {
    private val parsed = patterns.mapNotNull(HostPattern::parse)

    /** [host] must be lower case, as the URL parser gives it. */
    public fun allows(
        host: String,
        port: Int,
    ): Boolean = !isAppOriginHost(host) && parsed.any { it.matches(host, port) }
}
