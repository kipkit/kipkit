package dev.kipkit.launcher.auth

import android.os.Bundle
import androidx.activity.ComponentActivity
import dev.kipkit.launcher.KipkitApplication

/**
 * Receives `dev.kipkit.launcher:/auth/callback` and `/auth/return` (docs/specs/launcher-android.md#sign-in).
 * It has no UI and hands the link over at once. The link carries codes, so it is never logged.
 */
class AuthCallbackActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val link = intent.dataString
        val signIn = (application as KipkitApplication).container.runtimeHost.signIn
        if (link != null) signIn.onSchemeLink(link)
        finish()
    }
}
