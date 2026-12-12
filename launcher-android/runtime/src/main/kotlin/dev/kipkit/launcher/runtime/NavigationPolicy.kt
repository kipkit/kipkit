package dev.kipkit.launcher.runtime

internal sealed interface NavigationDecision {
    data object Allow : NavigationDecision

    data object Block : NavigationDecision

    /** Ask the user, then open [url] in the system browser. */
    data class OpenExternally(
        val url: String,
    ) : NavigationDecision
}

/** docs/specs/launcher-android.md#network → Navigation. */
internal class NavigationPolicy(
    label: String,
) {
    private val appHost = appHost(label)

    fun classify(
        url: String,
        isMainFrame: Boolean,
    ): NavigationDecision {
        val target = RequestUrl.parse(url) ?: return NavigationDecision.Block
        if (!target.isHttps) return NavigationDecision.Block
        if (target.host == appHost) {
            return if (target.port == HTTPS_PORT) NavigationDecision.Allow else NavigationDecision.Block
        }
        if (isAppOriginHost(target.host) || !isMainFrame) return NavigationDecision.Block
        return NavigationDecision.OpenExternally(url)
    }
}
