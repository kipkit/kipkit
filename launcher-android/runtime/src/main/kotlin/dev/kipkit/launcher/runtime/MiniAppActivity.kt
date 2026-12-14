package dev.kipkit.launcher.runtime

import android.Manifest
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import dev.kipkit.launcher.runtime.auth.SignIn
import dev.kipkit.launcher.runtime.auth.openInSystemBrowser
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArraySet

private const val EXTRA_APP_ID = "dev.kipkit.launcher.runtime.APP_ID"
private const val MESSAGE_PADDING_DP = 24
private const val MAX_LINK_CHARACTERS = 300

/** Runs one installed app in a sandboxed WebView. Start it with [MiniAppActivity.intent]. */
public class MiniAppActivity :
    ComponentActivity(),
    MiniAppEvents {
    private lateinit var root: FrameLayout
    private var webView: WebView? = null
    private var externalLinkDialog: AlertDialog? = null
    private var appId: String? = null
    private var signIn: SignIn? = null
    private var session: MiniAppSession? = null
    private var barColor = Color.WHITE
    private var pendingFiles: ValueCallback<Array<Uri>>? = null
    private val pickFiles = registerForActivityResult(ActivityResultContracts.StartActivityForResult(), ::onFilesPicked)
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appId = intent.getStringExtra(EXTRA_APP_ID)
        running += this
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        root = FrameLayout(this)
        setContentView(root)
        applyBarColor(systemThemeColor(isNight()))
        ViewCompat.setOnApplyWindowInsetsListener(root, ::applyInsets)
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    val view = webView
                    if (view != null && view.canGoBack()) view.goBack() else finish()
                }
            },
        )
        if (!MiniAppSession.isWebViewSupported()) {
            showMessage(R.string.kipkit_update_webview)
            return
        }
        val host = (application as RuntimeHostProvider).runtimeHost
        WebView.setWebContentsDebuggingEnabled(host.developerMode)
        signIn = host.signIn
        val requestedId = appId
        lifecycleScope.launch {
            val app = requestedId?.let { host.installedApp(it) }
            if (app == null) showMessage(R.string.kipkit_app_not_found) else open(app, host)
        }
    }

    private fun open(
        app: InstalledApp,
        host: RuntimeHost,
    ) {
        val view = WebView(this)
        view.setBackgroundColor(barColor)
        webView = view
        root.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        session = MiniAppSession(app, host, this).also { it.start(view, lifecycleScope) }
        host.appOpened(app.id)
    }

    override fun onExternalLink(uri: Uri) {
        if (externalLinkDialog?.isShowing == true) return
        externalLinkDialog =
            AlertDialog
                .Builder(this)
                .setTitle(R.string.kipkit_open_link_title)
                .setMessage(uri.toString().take(MAX_LINK_CHARACTERS))
                .setPositiveButton(R.string.kipkit_open_link_confirm) { _, _ -> openInBrowser(uri) }
                .setNegativeButton(R.string.kipkit_open_link_cancel, null)
                .show()
    }

    override fun onPageColor(color: Int?): Unit = applyBarColor(color ?: systemThemeColor(isNight()))

    override fun isInForeground(): Boolean = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

    override fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun openAuthPage(url: String): Boolean = openInSystemBrowser(this, url)

    override fun showFileChooser(
        params: WebChromeClient.FileChooserParams,
        callback: ValueCallback<Array<Uri>>,
    ): Boolean {
        if (!isInForeground()) return false
        pendingFiles?.onReceiveValue(null)
        pendingFiles = callback
        return try {
            pickFiles.launch(params.createIntent())
            true
        } catch (_: ActivityNotFoundException) {
            pendingFiles = null
            false
        }
    }

    private fun onFilesPicked(result: ActivityResult) {
        val callback = pendingFiles ?: return
        pendingFiles = null
        callback.onReceiveValue(pickedUris(result.resultCode, result.data))
    }

    private fun isNight(): Boolean = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    /** Paints what shows behind the system bars (the web content itself stays inside their insets) and picks icons that contrast. */
    private fun applyBarColor(color: Int) {
        barColor = color
        root.setBackgroundColor(color)
        window.setBackgroundDrawable(ColorDrawable(color))
        webView?.setBackgroundColor(color)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = isLightColor(color)
        controller.isAppearanceLightNavigationBars = isLightColor(color)
    }

    override fun onRendererGone() {
        destroyWebView()
        showMessage(R.string.kipkit_app_crashed)
    }

    private fun openInBrowser(uri: Uri) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: ActivityNotFoundException) {
            // No browser installed: nothing else to do.
        }
    }

    private fun showMessage(messageId: Int) {
        val padding = (MESSAGE_PADDING_DP * resources.displayMetrics.density).toInt()
        val message =
            TextView(this).apply {
                setText(messageId)
                setTextColor(if (isLightColor(barColor)) Color.BLACK else Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(padding, padding, padding, padding)
            }
        root.addView(message, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    private fun applyInsets(
        view: View,
        insets: WindowInsetsCompat,
    ): WindowInsetsCompat {
        val bars =
            insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime(),
            )
        view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
        return WindowInsetsCompat.CONSUMED
    }

    override fun onPause() {
        appId?.let { signIn?.appPaused(it) }
        session?.emit("pause")
        webView?.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        appId?.let { signIn?.appResumed(it) }
        session?.emit("resume")
        webView?.onResume()
    }

    override fun onDestroy() {
        running -= this
        appId?.let { signIn?.cancel(it) }
        externalLinkDialog?.dismiss()
        destroyWebView()
        super.onDestroy()
    }

    private fun closeNow() {
        appId?.let { signIn?.cancel(it) }
        destroyWebView()
        finishAndRemoveTask()
    }

    private fun destroyWebView() {
        val view = webView ?: return
        webView = null
        session = null
        root.removeView(view)
        view.destroy()
    }

    public companion object {
        public fun intent(
            context: Context,
            appId: String,
        ): Intent = Intent(context, MiniAppActivity::class.java).putExtra(EXTRA_APP_ID, appId)

        // Changed on the main thread only; read from any thread by isOpen.
        private val running = CopyOnWriteArraySet<MiniAppActivity>()

        /** Whether a window of [appId] is open: its files must stay in place until it closes. Any thread. */
        public fun isOpen(appId: String): Boolean = running.any { it.appId == appId }

        /** Whether any app window exists, even in the background: replacing the launcher would kill it. Any thread. */
        public fun anyOpen(): Boolean = running.isNotEmpty()

        /** Destroys the WebView and closes every open [MiniAppActivity] of [appId], before its data is cleared or removed. Main thread only. */
        public fun close(appId: String) {
            running.filter { it.appId == appId }.forEach(MiniAppActivity::closeNow)
        }

        /**
         * Best effort: puts the newest open window of [appId] back on top, closing the Custom Tab above it. Android may refuse
         * this while the app is in the background; the sign-in page then offers a link back. Any thread.
         */
        internal fun bringToFront(appId: String) {
            Handler(Looper.getMainLooper()).post {
                val owner = running.lastOrNull { it.appId == appId } ?: return@post
                val intent =
                    Intent(owner, MiniAppActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
                    )
                owner.startActivity(intent.putExtra(EXTRA_APP_ID, appId))
            }
        }
    }
}
