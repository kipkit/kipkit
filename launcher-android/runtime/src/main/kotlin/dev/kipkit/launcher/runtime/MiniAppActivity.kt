package dev.kipkit.launcher.runtime

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this).apply { setBackgroundColor(Color.WHITE) }
        setContentView(root)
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
        val appId = intent.getStringExtra(EXTRA_APP_ID)
        lifecycleScope.launch {
            val app = appId?.let { host.installedApp(it) }
            if (app == null) showMessage(R.string.kipkit_app_not_found) else open(app, host)
        }
    }

    private fun open(
        app: InstalledApp,
        host: RuntimeHost,
    ) {
        val view = WebView(this)
        webView = view
        root.addView(view, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        MiniAppSession(app, host, this).start(view, lifecycleScope)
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
                setTextColor(Color.BLACK)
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
        webView?.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView?.onResume()
    }

    override fun onDestroy() {
        externalLinkDialog?.dismiss()
        destroyWebView()
        super.onDestroy()
    }

    private fun destroyWebView() {
        val view = webView ?: return
        webView = null
        root.removeView(view)
        view.destroy()
    }

    public companion object {
        public fun intent(
            context: Context,
            appId: String,
        ): Intent = Intent(context, MiniAppActivity::class.java).putExtra(EXTRA_APP_ID, appId)
    }
}
