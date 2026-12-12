package dev.kipkit.launcher.install

import dev.kipkit.launcher.runtime.AppKeyValueStore
import dev.kipkit.launcher.storage.AppStore
import java.io.File

/** Wipes what an app stored in the WebView under its origin. The runtime provides the real one. */
fun interface WebDataWiper {
    suspend fun clear(appId: String)
}

/** Clear data and uninstall (SEC-STO-03). Web storage goes first, while the app is still known. */
class AppCleaner(
    private val store: AppStore,
    private val keyValueStore: AppKeyValueStore,
    private val webData: WebDataWiper,
    private val appsDirectory: File,
) {
    /** Web storage, key-value and schedules. The app and its files stay. */
    suspend fun clearData(appId: String) {
        webData.clear(appId)
        keyValueStore.clear(appId)
        store.clearSchedules(appId)
    }

    /** Everything [clearData] removes, plus the app's rows and its directory. */
    suspend fun uninstall(appId: String) {
        val app = store.find(appId) ?: return
        clearData(appId)
        store.remove(appId)
        File(appsDirectory, app.label).deleteRecursively()
    }
}
