package dev.kipkit.launcher.runtime

import android.net.Uri
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Denies camera, microphone and location (SEC-RT-17). `<input type=file>` opens the system picker only while the app holds
 * `files.read`, checked against the host registry on every request (SEC-RT-18).
 */
internal class MiniAppChromeClient(
    private val events: MiniAppEvents,
    private val scope: CoroutineScope,
    private val mayPickFiles: suspend () -> Boolean,
) : WebChromeClient() {
    override fun onPermissionRequest(request: PermissionRequest) = request.deny()

    override fun onGeolocationPermissionsShowPrompt(
        origin: String,
        callback: GeolocationPermissions.Callback,
    ) = callback.invoke(origin, false, false)

    override fun onShowFileChooser(
        webView: WebView,
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: FileChooserParams,
    ): Boolean {
        scope.launch {
            if (!openFileChooser(mayPickFiles) { events.showFileChooser(fileChooserParams, filePathCallback) }) {
                filePathCallback.onReceiveValue(null)
            }
        }
        return true
    }
}

/** SEC-RT-18: the picker is shown only while `files.read` is granted; `false` means the page gets no files. */
internal suspend fun openFileChooser(
    mayPickFiles: suspend () -> Boolean,
    show: () -> Boolean,
): Boolean = mayPickFiles() && show()
