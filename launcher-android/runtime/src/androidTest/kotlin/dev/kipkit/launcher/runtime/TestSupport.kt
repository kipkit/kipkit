package dev.kipkit.launcher.runtime

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.platform.app.InstrumentationRegistry
import dev.kipkit.launcher.runtime.auth.SignIn
import dev.kipkit.launcher.runtime.notify.NotificationBackend
import dev.kipkit.launcher.runtime.notify.ScheduleRequest
import dev.kipkit.launcher.runtime.notify.ScheduledEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

const val LABEL_A = "aaaaaaaaaaaaaaaaaaaaaaaaaa"
const val LABEL_B = "abbbbbbbbbbbbbbbbbbbbbbbbb"
const val SECRET_OUTSIDE = "TOPSECRET-OUTSIDE-THE-APP"
const val SECRET_RESERVED = "TOPSECRET-RESERVED-PATH"

private const val WAIT_SECONDS = 20L

class MemoryStore : AppKeyValueStore {
    private val values = ConcurrentHashMap<Pair<String, String>, String>()

    override suspend fun get(
        appId: String,
        key: String,
    ): String? = values[appId to key]

    override suspend fun set(
        appId: String,
        key: String,
        jsonValue: String,
    ) {
        values[appId to key] = jsonValue
    }

    override suspend fun delete(
        appId: String,
        key: String,
    ) {
        values.remove(appId to key)
    }

    override suspend fun keys(
        appId: String,
        prefix: String,
    ): List<String> = values.keys.filter { it.first == appId && it.second.startsWith(prefix) }.map { it.second }

    override suspend fun clear(appId: String) {
        values.keys.removeAll { it.first == appId }
    }
}

/** Notifications are off: the probe app never calls them. */
class SilentNotifications : NotificationBackend {
    override fun areNotificationsEnabled(): Boolean = false

    override fun takePermissionPromptDue(): Boolean = false

    override fun canScheduleExact(): Boolean = false

    override fun tryAcquireNotifySlot(appId: String): Boolean = false

    override suspend fun show(
        appId: String,
        title: String,
        body: String,
        tag: String?,
    ) = Unit

    override suspend fun schedule(
        appId: String,
        request: ScheduleRequest,
        allowExact: Boolean,
    ): Boolean = false

    override suspend fun cancel(
        appId: String,
        id: String,
    ) = Unit

    override suspend fun scheduled(appId: String): List<ScheduledEntry> = emptyList()
}

class FakeRuntimeHost : RuntimeHost {
    val apps = ConcurrentHashMap<String, InstalledApp>()

    override val keyValueStore = MemoryStore()
    override val developerMode = false
    override val signIn = SignIn()
    override val notifications = SilentNotifications()

    override suspend fun installedApp(appId: String): InstalledApp? = apps[appId]
}

/** Copies the `probe` test app from the test APK into `cacheDir`, laid out like an installed package. */
fun installProbeApp(
    id: String,
    label: String,
    grantedPermissions: Set<String> = emptySet(),
): InstalledApp {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val appRoot = File(instrumentation.targetContext.cacheDir, "test-apps/$label")
    appRoot.deleteRecursively()
    val directory = File(appRoot, "1.0.0")
    copyAssets(instrumentation.context, "apps/probe", directory)
    File(directory, "_kipkit").mkdirs()
    File(directory, "_kipkit/signature.json").writeText(SECRET_RESERVED)
    File(appRoot, "secret.txt").writeText(SECRET_OUTSIDE)
    return InstalledApp(id, label, "Probe $label", "1.0.0", directory, "index.html", grantedPermissions, emptyList())
}

private fun copyAssets(
    context: Context,
    assetPath: String,
    target: File,
) {
    val children = context.assets.list(assetPath).orEmpty()
    if (children.isEmpty()) {
        target.parentFile?.mkdirs()
        context.assets.open(assetPath).use { input -> target.outputStream().use { input.copyTo(it) } }
        return
    }
    target.mkdirs()
    children.forEach { copyAssets(context, "$assetPath/$it", File(target, it)) }
}

/** A WebView running [app] through [MiniAppSession], driven from the instrumentation thread. */
class RunningApp(
    val app: InstalledApp,
    host: RuntimeHost,
) : MiniAppEvents {
    val externalLinks = CopyOnWriteArrayList<Uri>()
    lateinit var webView: WebView
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    init {
        instrumentation.runOnMainSync {
            webView = WebView(instrumentation.targetContext)
            MiniAppSession(app, host, this).start(webView, scope)
        }
        awaitTrue("document.readyState === 'complete' && typeof window.probe === 'object'")
    }

    override fun onExternalLink(uri: Uri) {
        externalLinks.add(uri)
    }

    override fun onRendererGone() = Unit

    override fun onPageColor(color: Int?) = Unit

    override fun isInForeground(): Boolean = true

    override fun requestNotificationPermission() = Unit

    override fun openAuthPage(url: String): Boolean = false

    override fun showFileChooser(
        params: android.webkit.WebChromeClient.FileChooserParams,
        callback: android.webkit.ValueCallback<Array<android.net.Uri>>,
    ): Boolean = false

    fun evaluate(script: String): Any? {
        val latch = CountDownLatch(1)
        var result: String? = null
        instrumentation.runOnMainSync {
            webView.evaluateJavascript(script) {
                result = it
                latch.countDown()
            }
        }
        check(latch.await(WAIT_SECONDS, TimeUnit.SECONDS)) { "evaluateJavascript timed out" }
        return result?.let { JSONTokener(it).nextValue() }.takeIf { it != JSONObject.NULL }
    }

    fun awaitTrue(condition: String) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS)
        while (System.nanoTime() < deadline) {
            if (runCatching { evaluate("($condition)") }.getOrNull() == true) return
            Thread.sleep(POLL_MILLISECONDS)
        }
        error("Timed out waiting for: $condition")
    }

    /** Runs a probe test in the page and returns what it stored in `window.__results`. */
    fun run(
        name: String,
        argument: String? = null,
    ): String {
        evaluate("probe.run(${JSONObject.quote(name)}, ${argument ?: "undefined"})")
        awaitTrue("typeof window.__results[${JSONObject.quote(name)}] === 'string'")
        return evaluate("window.__results[${JSONObject.quote(name)}]") as String
    }

    fun runWithString(
        name: String,
        argument: String,
    ): String = run(name, JSONObject.quote(argument))

    /**
     * Loads [html] as the page at [url] after swapping in a client that serves it. The runtime's own client
     * (rightly) refuses to navigate away from the app origin, so this is the only way to put a foreign origin
     * into a WebView that still carries the runtime's bridge rules (listener and document-start script).
     */
    fun loadForeignPage(
        url: String,
        html: String,
    ) {
        instrumentation.runOnMainSync {
            webView.webViewClient =
                object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest,
                    ): WebResourceResponse =
                        if (request.url.toString() == url) {
                            WebResourceResponse("text/html", "utf-8", ByteArrayInputStream(html.toByteArray()))
                        } else {
                            WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                        }
                }
            webView.loadUrl(url)
        }
    }

    fun currentUrl(): String? {
        var url: String? = null
        instrumentation.runOnMainSync { url = webView.url }
        return url
    }

    fun destroy() {
        instrumentation.runOnMainSync {
            scope.cancel()
            webView.destroy()
        }
    }

    private companion object {
        const val POLL_MILLISECONDS = 100L
    }
}
