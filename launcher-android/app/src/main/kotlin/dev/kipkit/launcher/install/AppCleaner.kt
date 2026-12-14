package dev.kipkit.launcher.install

import dev.kipkit.launcher.runtime.AppKeyValueStore
import dev.kipkit.launcher.storage.AppStore
import java.io.File

/** Wipes what an app stored in the WebView under its origin. The runtime provides the real one. */
fun interface WebDataWiper {
    suspend fun clear(appId: String)
}

/** Cancels the app's alarms and removes its shown notifications, and with [deleteChannel] its channel. */
fun interface NotificationWiper {
    suspend fun clear(
        appId: String,
        deleteChannel: Boolean,
    )
}

/** Clear data and uninstall (SEC-STO-03). Web storage goes first, while the app is still known. */
class AppCleaner(
    private val store: AppStore,
    private val keyValueStore: AppKeyValueStore,
    private val webData: WebDataWiper,
    private val notifications: NotificationWiper,
    private val appsDirectory: File,
) {
    /** Web storage, key-value, schedules and notifications. The app and its files stay. */
    suspend fun clearData(appId: String) = wipe(appId, deleteChannel = false)

    /**
     * Everything [clearData] removes, plus the app's rows, its notification channel and its directory.
     * An app from a registry stays in the library (name, registry, code and icon only) so it can be installed again.
     */
    suspend fun uninstall(appId: String) {
        val app = store.find(appId) ?: return
        wipe(appId, deleteChannel = true)
        if (app.registryBase != null && app.code != null) {
            store.keepInLibrary(app, File(appsDirectory, "${app.label}/${app.version}/${app.icon}"))
        }
        store.remove(appId)
        File(appsDirectory, app.label).deleteRecursively()
    }

    private suspend fun wipe(
        appId: String,
        deleteChannel: Boolean,
    ) {
        webData.clear(appId)
        keyValueStore.clear(appId)
        notifications.clear(appId, deleteChannel)
        store.clearSchedules(appId)
    }
}
