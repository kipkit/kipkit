package dev.kipkit.launcher.runtime

import android.net.Uri
import android.webkit.CookieManager
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dev.kipkit.launcher.runtime.auth.AuthRequest
import dev.kipkit.launcher.runtime.auth.AuthResult
import dev.kipkit.launcher.runtime.notify.DeviceTime
import dev.kipkit.launcher.runtime.notify.NotificationPort
import dev.kipkit.launcher.runtime.notify.NotificationSupport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

private const val BRIDGE_OBJECT_NAME = "__kipkit"
private const val INBOX_CAPACITY = 64

private const val FILES_READ_PERMISSION = "files.read"

private class InboundMessage(
    val senderOrigin: String,
    val data: String,
    val replyProxy: JavaScriptReplyProxy,
)

/** Wires one app into one [WebView]: settings, interception, navigation rules and the origin-scoped bridge. */
internal class MiniAppSession(
    private val app: InstalledApp,
    private val host: RuntimeHost,
    private val events: MiniAppEvents,
) {
    private val origin = appOrigin(app.label)
    private val signInPort =
        object : SignInPort {
            override val isAppInForeground: Boolean get() = events.isInForeground()

            override suspend fun open(request: AuthRequest): AuthResult = host.signIn.open(app.id, request) { events.openAuthPage(it) }
        }
    private val notificationPort = NotificationPort(host.notifications, DeviceTime(), events::requestNotificationPermission)
    private val bridge =
        BridgeHost(origin, app.id, host.keyValueStore, signInPort, notificationPort) { host.installedApp(app.id)?.grantedPermissions }
    private var replyProxy: JavaScriptReplyProxy? = null

    /** Configures [webView] and loads the app's entry. The bridge is registered before the first load. */
    fun start(
        webView: WebView,
        scope: CoroutineScope,
    ) {
        val profile = selectProfile(webView)
        applySettings(webView, profile)
        blockServiceWorkers(profile)
        webView.webViewClient = MiniAppWebViewClient(app, events)
        webView.webChromeClient =
            MiniAppChromeClient(events, scope) { host.installedApp(app.id)?.grantedPermissions?.contains(FILES_READ_PERMISSION) == true }
        webView.setDownloadListener { _, _, _, _, _ -> }
        installBridge(webView, scope)
        webView.loadUrl(entryUrl())
    }

    private fun installBridge(
        webView: WebView,
        scope: CoroutineScope,
    ) {
        val inbox = Channel<InboundMessage>(INBOX_CAPACITY)
        scope.launch {
            for (message in inbox) {
                bridge.handle(message.senderOrigin, message.data)?.let(message.replyProxy::postMessage)
            }
        }
        WebViewCompat.addWebMessageListener(webView, BRIDGE_OBJECT_NAME, setOf(origin)) { _, message, sourceOrigin, _, replyProxy ->
            route(inbox, message, sourceOrigin, replyProxy)
        }
        WebViewCompat.addDocumentStartJavaScript(webView, buildInitScript(app, notificationSupport()), setOf(origin))
        WebViewCompat.addDocumentStartJavaScript(webView, NETWORK_LOCKDOWN_SCRIPT, NETWORK_LOCKDOWN_ORIGINS)
    }

    private fun route(
        inbox: Channel<InboundMessage>,
        message: WebMessageCompat,
        sourceOrigin: Uri,
        replyProxy: JavaScriptReplyProxy,
    ) {
        val data = message.data
        if (message.type != WebMessageCompat.TYPE_STRING || data == null) return
        val senderOrigin = sourceOrigin.toString()
        if (!bridge.isTrustedOrigin(senderOrigin)) return
        this.replyProxy = replyProxy
        if (isTooLarge(data)) {
            bridge.rejectedReply(data, "message too large")?.let(replyProxy::postMessage)
            return
        }
        if (!inbox.trySend(InboundMessage(senderOrigin, data, replyProxy)).isSuccess) {
            bridge.overloadedReply(data)?.let(replyProxy::postMessage)
        }
    }

    /** Sends `resume` or `pause` to the page. Dropped until the page has sent its first message (the reply channel only exists then). */
    fun emit(event: String) {
        replyProxy?.postMessage(eventMessage(event))
    }

    private fun notificationSupport() =
        NotificationSupport(host.notifications.areNotificationsEnabled(), host.notifications.canScheduleExact())

    private fun entryUrl(): String {
        val builder = Uri.Builder().scheme("https").encodedAuthority(appHost(app.label))
        app.entry.split('/').forEach(builder::appendPath)
        return builder.build().toString()
    }

    /** One WebView profile per app keeps every kind of web data apart and lets it be deleted as a whole. */
    private fun selectProfile(webView: WebView): Profile? {
        if (!areProfilesSupported()) return null
        val profile = ProfileStore.getInstance().getOrCreateProfile(profileName(app.label))
        WebViewCompat.setProfile(webView, profile.name)
        return profile
    }

    @Suppress("DEPRECATION")
    private fun applySettings(
        webView: WebView,
        profile: Profile?,
    ) {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setGeolocationEnabled(false)
            safeBrowsingEnabled = true
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
            mediaPlaybackRequiresUserGesture = true
        }
        disableBackgroundRequests(webView.settings)
        // Without profiles `Domain=kipkit.invalid` cookies would be shared by every app origin, so none are kept.
        val cookies = profile?.cookieManager ?: CookieManager.getInstance()
        cookies.setAcceptCookie(false)
        cookies.setAcceptThirdPartyCookies(webView, false)
    }

    /** Prefetch and prerender from speculation rules, and attribution reporting (a request to a URL the page names), stay off. */
    @androidx.annotation.OptIn(WebSettingsCompat.ExperimentalSpeculativeLoading::class)
    private fun disableBackgroundRequests(settings: WebSettings) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SPECULATIVE_LOADING)) {
            WebSettingsCompat.setSpeculativeLoadingStatus(settings, WebSettingsCompat.SPECULATIVE_LOADING_DISABLED)
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ATTRIBUTION_REGISTRATION_BEHAVIOR)) {
            WebSettingsCompat.setAttributionRegistrationBehavior(settings, WebSettingsCompat.ATTRIBUTION_BEHAVIOR_DISABLED)
        }
    }

    private fun blockServiceWorkers(profile: Profile?) {
        val controller = profile?.serviceWorkerController ?: ServiceWorkerController.getInstance()
        controller.setServiceWorkerClient(
            object : ServiceWorkerClient() {
                override fun shouldInterceptRequest(request: WebResourceRequest) = notFoundResponse()
            },
        )
    }

    companion object {
        /** Without both features the origin-scoped bridge cannot be guaranteed, so apps must not run. */
        fun isWebViewSupported(): Boolean =
            WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) &&
                WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
    }
}
