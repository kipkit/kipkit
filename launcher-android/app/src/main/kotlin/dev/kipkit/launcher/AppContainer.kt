package dev.kipkit.launcher

import android.app.Application
import dev.kipkit.launcher.coreregistry.RegistryClient
import dev.kipkit.launcher.install.AppCleaner
import dev.kipkit.launcher.install.AppUpdates
import dev.kipkit.launcher.install.InstallDirectories
import dev.kipkit.launcher.install.InstallSettings
import dev.kipkit.launcher.install.Installer
import dev.kipkit.launcher.install.NotificationWiper
import dev.kipkit.launcher.install.TaskWiper
import dev.kipkit.launcher.install.WebDataWiper
import dev.kipkit.launcher.install.sweepOrphans
import dev.kipkit.launcher.library.LibraryCatalogs
import dev.kipkit.launcher.notify.LauncherNotifications
import dev.kipkit.launcher.runtime.AppKeyValueStore
import dev.kipkit.launcher.runtime.InstalledApp
import dev.kipkit.launcher.runtime.MiniAppActivity
import dev.kipkit.launcher.runtime.MiniAppWebData
import dev.kipkit.launcher.runtime.RuntimeHost
import dev.kipkit.launcher.runtime.auth.SignIn
import dev.kipkit.launcher.scheduler.MAX_CONSECUTIVE_FAILURES
import dev.kipkit.launcher.scheduler.TaskEngine
import dev.kipkit.launcher.selfupdate.LauncherUpdater
import dev.kipkit.launcher.selfupdate.ReleaseChannel
import dev.kipkit.launcher.selfupdate.SelfInstaller
import dev.kipkit.launcher.selfupdate.SharedUpdatePreferences
import dev.kipkit.launcher.selfupdate.UpdateCheck
import dev.kipkit.launcher.selfupdate.UpdateDownload
import dev.kipkit.launcher.shortcut.AppShortcuts
import dev.kipkit.launcher.storage.LauncherStorage
import dev.kipkit.launcher.tasks.BackgroundTasks
import dev.kipkit.launcher.tasks.TaskScheduling
import dev.kipkit.launcher.ui.UiPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File

/** Wires `:storage`, the install flow and the runtime together. One per process. */
class AppContainer(
    private val application: Application,
) {
    val storage = LauncherStorage(application)
    val uiPreferences = UiPreferences(application)
    private val directories = InstallDirectories(storage.apps.appsDirectory, application.cacheDir)

    val installer =
        Installer(
            store = storage.apps,
            settings =
                object : InstallSettings {
                    override suspend fun defaultRegistry(): String? = storage.settings.defaultRegistry()

                    override fun isDeveloperMode(): Boolean = storage.settings.developerMode.value
                },
            directories = directories,
            isOpen = MiniAppActivity::isOpen,
            onPlaced = ::syncTasks,
        )

    val updates = AppUpdates(installedApps = { storage.apps.all() }, updater = { installer.update(it) })

    val notifications = LauncherNotifications(application, storage.apps, storage.schedules)

    private val taskScheduling = TaskScheduling(application, storage.apps, storage.tasks)

    val backgroundTasks =
        BackgroundTasks(
            storage.apps,
            storage.tasks,
            storage.keyValueStore,
            notifications,
            taskScheduling,
            TaskEngine(OkHttpClient()),
            stoppedNotice = { taskId ->
                application.getString(R.string.task_stopped_title) to
                    application.getString(R.string.task_stopped_body, taskId, MAX_CONSECUTIVE_FAILURES)
            },
        )

    val cleaner =
        AppCleaner(
            store = storage.apps,
            keyValueStore = storage.keyValueStore,
            webData = WebDataWiper { appId -> clearWebData(appId) },
            notifications = NotificationWiper { appId, deleteChannel -> notifications.clear(appId, deleteChannel) },
            appsDirectory = directories.appsDirectory,
            tasks = TaskWiper { appId -> taskScheduling.cancel(appId) },
        )

    val shortcuts = AppShortcuts(application)

    val catalogs = LibraryCatalogs({ RegistryClient(developerMode = it) }, { storage.settings.developerMode.value })

    val runtimeHost: RuntimeHost =
        object : RuntimeHost {
            override suspend fun installedApp(appId: String): InstalledApp? = storage.apps.installedApp(appId)

            override val keyValueStore: AppKeyValueStore = storage.keyValueStore

            override val signIn = SignIn()

            override val notifications = this@AppContainer.notifications

            override val developerMode: Boolean get() = storage.settings.developerMode.value

            override fun appOpened(appId: String) = checkUpdates(appId)
        }

    /** Completes once leftovers of an interrupted install are gone; no install starts before that. */
    val startup: Deferred<Unit> =
        CoroutineScope(SupervisorJob() + Dispatchers.IO).async {
            storage.settings.seedDefaultRegistry(BuildConfig.DEFAULT_REGISTRY)
            sweepOrphans(directories, storage.apps.all())
        }

    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val selfInstaller = SelfInstaller(application)

    /** Updates the launcher itself; off when the build has no release repository (debug builds). */
    val launcherUpdater =
        LauncherUpdater(
            repo = BuildConfig.UPDATE_REPO,
            directory = File(application.cacheDir, "launcher-update"),
            download = UpdateDownload(OkHttpClient()),
            installed = selfInstaller::installedFacts,
            inspect = selfInstaller::inspect,
            preferences = SharedUpdatePreferences(application),
        )

    private val launcherRestored: Deferred<Unit> = background.async { launcherUpdater.restore() }

    init {
        background.launch { notifications.reregisterAll() }
        background.launch { runCatching { taskScheduling.syncAll() }.onFailure { if (it is CancellationException) throw it } }
    }

    /** Registers the background tasks of an app that was just installed or updated; a failure here must not undo the install. */
    private suspend fun syncTasks(appId: String) {
        try {
            taskScheduling.sync(appId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // The next launcher start registers them again.
        }
    }

    /** Checks for a launcher update now, for the Settings button. */
    suspend fun checkLauncherNow(): UpdateCheck =
        withContext(Dispatchers.IO) {
            launcherRestored.await()
            launcherUpdater.checkNow()
        }

    /** Switches the launcher's release channel and checks it at once. */
    suspend fun setLauncherChannel(channel: ReleaseChannel): UpdateCheck =
        withContext(Dispatchers.IO) {
            launcherRestored.await()
            launcherUpdater.setChannel(channel)
            launcherUpdater.checkNow()
        }

    fun checkLauncherUpdate() {
        background.launch {
            launcherRestored.await()
            launcherUpdater.checkDue()
        }
    }

    /**
     * Installs the downloaded launcher update. Not [interactive]: only when Android will not ask the user and no app
     * window exists, because installing restarts the launcher.
     */
    fun installLauncherUpdate(interactive: Boolean) {
        if (!interactive && (!selfInstaller.canInstallSilently() || MiniAppActivity.anyOpen())) return
        val apk = launcherUpdater.takeReady() ?: return
        background.launch {
            try {
                selfInstaller.install(apk, interactive)
            } catch (error: Exception) {
                launcherUpdater.installFailed(error.message ?: "Could not start the update")
            }
        }
    }

    /** Looks for updates of the apps that are due (only [appId] when given), after the startup sweep. */
    fun checkUpdates(appId: String? = null) {
        background.launch {
            startup.await()
            updates.checkDue(appId)
        }
    }

    private suspend fun clearWebData(appId: String) {
        val app = storage.apps.installedApp(appId) ?: return
        withContext(Dispatchers.IO) { MiniAppWebData.clear(application, app) }
    }
}
