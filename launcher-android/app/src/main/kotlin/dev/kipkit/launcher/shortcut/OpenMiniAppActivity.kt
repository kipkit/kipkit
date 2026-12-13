package dev.kipkit.launcher.shortcut

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import dev.kipkit.launcher.KipkitApplication
import dev.kipkit.launcher.R
import dev.kipkit.launcher.openApp
import kotlinx.coroutines.launch

/** Target of home-screen shortcuts: opens the app if it is still installed, then goes away. Has no UI. */
class OpenMiniAppActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appId = intent.getStringExtra(EXTRA_APP_ID)
        val store = (application as KipkitApplication).container.storage.apps
        lifecycleScope.launch {
            if (appId != null && store.find(appId) != null) {
                openApp(this@OpenMiniAppActivity, appId)
            } else {
                Toast.makeText(this@OpenMiniAppActivity, R.string.shortcut_app_removed, Toast.LENGTH_LONG).show()
            }
            finish()
        }
    }
}
