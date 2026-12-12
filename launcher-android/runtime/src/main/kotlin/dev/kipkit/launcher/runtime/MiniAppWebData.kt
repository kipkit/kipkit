package dev.kipkit.launcher.runtime

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.webkit.ProfileStore
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewFeature
import java.util.concurrent.CountDownLatch

/** SEC-STO-03, web part: what an app stored in the WebView. */
public object MiniAppWebData {
    /**
     * Deletes everything the app's web pages stored (localStorage, IndexedDB, caches, cookies, ...).
     * Off the main thread it returns when the deletion is done; on the main thread it only starts it.
     * Close the app's [MiniAppActivity] first.
     *
     * Each app has its own WebView profile and this deletes that profile's browsing data.
     * `WebStorage.deleteOrigin` is not enough: it leaves localStorage behind. A WebView without profile
     * support has no way to wipe a single origin completely, so there everything is erased, for every app.
     */
    @Suppress("UNUSED_PARAMETER")
    public fun clear(
        context: Context,
        app: InstalledApp,
    ) {
        val mainLooper = Looper.getMainLooper()
        if (Looper.myLooper() == mainLooper) {
            wipe(app, onDone = {})
            return
        }
        val done = CountDownLatch(1)
        Handler(mainLooper).post { wipe(app, onDone = done::countDown) }
        done.await()
    }

    private fun wipe(
        app: InstalledApp,
        onDone: () -> Unit,
    ) {
        if (areProfilesSupported() && WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
            val profile = ProfileStore.getInstance().getProfile(profileName(app.label))
            if (profile == null) {
                onDone()
                return
            }
            WebStorageCompat.deleteBrowsingData(profile.webStorage, { it.run() }, onDone)
            return
        }
        WebStorage.getInstance().deleteAllData()
        CookieManager.getInstance().removeAllCookies { onDone() }
        CookieManager.getInstance().flush()
    }
}
