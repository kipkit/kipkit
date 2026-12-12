package dev.kipkit.launcher.runtime

internal enum class RequestDecision {
    /** The request targets the app's own origin: answer it from the app directory. */
    ServeApp,

    /** The request targets a host the manifest declared: let the WebView send it. */
    Allow,
    Block,
}

/** Barrier 2 of docs/specs/launcher-android.md#network (barrier 1 is the CSP). */
internal class RequestPolicy(
    label: String,
    networkHosts: List<String>,
    private val allowLan: Boolean,
) {
    private val appHost = appHost(label)
    private val patterns = networkHosts.mapNotNull(HostPattern::parse)

    fun classify(url: String): RequestDecision {
        val request = RequestUrl.parse(url) ?: return RequestDecision.Block
        if (!request.isHttps) return RequestDecision.Block
        if (request.host == appHost) {
            return if (request.port == HTTPS_PORT) RequestDecision.ServeApp else RequestDecision.Block
        }
        if (isAppOriginHost(request.host)) return RequestDecision.Block
        val isDeclared = patterns.any { it.matches(request.host, request.port) } || (allowLan && isLanHost(request.host, request.port))
        return if (isDeclared) RequestDecision.Allow else RequestDecision.Block
    }
}
