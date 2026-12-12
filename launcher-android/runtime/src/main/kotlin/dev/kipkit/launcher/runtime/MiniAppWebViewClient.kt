package dev.kipkit.launcher.runtime

import android.net.Uri
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader

internal interface MiniAppEvents {
    /** The app tried to navigate to an external `https` page; the user must confirm (SEC-RT-08). */
    fun onExternalLink(uri: Uri)

    fun onRendererGone()
}

private const val SERVICE_WORKER_HEADER = "Service-Worker"

/** Request interception, resource serving and navigation rules for one app. */
internal class MiniAppWebViewClient(
    app: InstalledApp,
    private val events: MiniAppEvents,
) : WebViewClient() {
    private val pathHandler = AppPathHandler(app)
    private val requestPolicy = RequestPolicy(app.label, app.networkHosts, app.networkLan)
    private val navigationPolicy = NavigationPolicy(app.label)
    private val assetLoader =
        WebViewAssetLoader
            .Builder()
            .setDomain(appHost(app.label))
            .setHttpAllowed(false)
            .addPathHandler("/", pathHandler)
            .build()

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse? =
        when (requestPolicy.classify(request.url.toString())) {
            RequestDecision.Allow -> null
            RequestDecision.Block -> blockedResponse()
            RequestDecision.ServeApp -> serveApp(request)
        }

    private fun serveApp(request: WebResourceRequest): WebResourceResponse {
        if (request.method != "GET" && request.method != "HEAD") return methodNotAllowedResponse()
        // SEC-RT-10: service worker scripts are fetched with this header; v1 never serves them.
        if (request.requestHeaders.keys.any { it.equals(SERVICE_WORKER_HEADER, ignoreCase = true) }) return pathHandler.notFound()
        return assetLoader.shouldInterceptRequest(request.url) ?: pathHandler.notFound()
    }

    override fun shouldOverrideUrlLoading(
        view: WebView,
        request: WebResourceRequest,
    ): Boolean {
        when (navigationPolicy.classify(request.url.toString(), request.isForMainFrame)) {
            NavigationDecision.Allow -> return false
            NavigationDecision.Block -> Unit
            is NavigationDecision.OpenExternally -> events.onExternalLink(request.url)
        }
        return true
    }

    override fun onRenderProcessGone(
        view: WebView,
        detail: RenderProcessGoneDetail,
    ): Boolean {
        events.onRendererGone()
        return true
    }
}
