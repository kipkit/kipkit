package dev.kipkit.launcher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.kipkit.launcher.coreregistry.CatalogEntry
import dev.kipkit.launcher.coreregistry.RegistryResult
import dev.kipkit.launcher.coreregistry.parseRegistryBase
import dev.kipkit.launcher.install.AppPageModel
import dev.kipkit.launcher.install.InstallReview
import dev.kipkit.launcher.install.InstallState
import dev.kipkit.launcher.install.appPageOf
import dev.kipkit.launcher.install.authorFingerprint
import dev.kipkit.launcher.install.describeFailure
import dev.kipkit.launcher.install.shareLink
import dev.kipkit.launcher.library.CatalogState
import dev.kipkit.launcher.library.RegistryShelf
import dev.kipkit.launcher.library.registriesToBrowse
import dev.kipkit.launcher.selfupdate.LauncherUpdateState
import dev.kipkit.launcher.selfupdate.ReleaseChannel
import dev.kipkit.launcher.selfupdate.UpdateCheck
import dev.kipkit.launcher.storage.AppSource
import dev.kipkit.launcher.storage.RemovedApp
import dev.kipkit.launcher.storage.StoredApp
import dev.kipkit.launcher.text.UiText
import dev.kipkit.launcher.ui.ThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

private const val MAX_INPUT_CHARACTERS = 2048
private const val SUBSCRIPTION_TIMEOUT_MILLIS = 5_000L

class LauncherViewModel(
    private val container: AppContainer,
) : ViewModel() {
    private val settings = container.storage.settings
    private var installJob: Job? = null
    private val mutableJustInstalled = MutableStateFlow<String?>(null)
    private var resolveJob: Job? = null
    private val mutablePermissionRequests = Channel<Unit>(Channel.CONFLATED)
    private var installingReview: InstallReview? = null

    val installState: StateFlow<InstallState> = container.installer.state

    /** The app that was just installed, while its tile plays the short "installed" moment; `null` otherwise. */
    val justInstalled: StateFlow<String?> = mutableJustInstalled.asStateFlow()

    val themeMode: StateFlow<ThemeMode> = container.uiPreferences.themeMode

    fun setThemeMode(mode: ThemeMode) = container.uiPreferences.setThemeMode(mode)

    val isPinSupported: Boolean get() = container.shortcuts.isPinSupported

    /** Emits when the system notification prompt should be shown, after installing an app that declares `notifications`. */
    val notificationPermissionRequests: Flow<Unit> = mutablePermissionRequests.receiveAsFlow()

    init {
        viewModelScope.launch {
            installState.collect { state ->
                if (state is InstallState.Installed) mutableJustInstalled.value = state.appId
                askNotificationPermissionAfter(state)
            }
        }
    }

    /** `null` until the first read of the database. */
    val apps: StateFlow<List<StoredApp>?> =
        container.storage.apps
            .observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS), null)

    val defaultRegistry: StateFlow<String?> =
        settings.observeDefaultRegistry().stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS), null)

    val developerMode: StateFlow<Boolean> = settings.developerMode

    /** `true` once the first-run screen has been closed; read once, when the launcher opens. */
    val isOnboardingSeen: Boolean get() = settings.onboardingSeen.value

    fun finishOnboarding() = settings.markOnboardingSeen()

    /** App id to the newer version that waits for the user's consent (it declares new permissions or network hosts). */
    val updatesAwaitingConsent: StateFlow<Map<String, String>> = container.updates.awaitingConsent

    /** The launcher home is visible: look for updates of the apps that are due. */
    fun checkUpdates() {
        container.checkUpdates()
        container.checkLauncherUpdate()
    }

    val launcherUpdate: StateFlow<LauncherUpdateState?> = container.launcherUpdater.state

    fun installLauncherUpdate() = container.installLauncherUpdate(interactive = true)

    fun installLauncherUpdateInBackground() = container.installLauncherUpdate(interactive = false)

    fun dismissLauncherNotice() = container.launcherUpdater.dismissNotice()

    val launcherChannel: StateFlow<ReleaseChannel> = container.launcherUpdater.channel

    val isLauncherUpdaterOn: Boolean get() = container.launcherUpdater.isEnabled

    suspend fun checkLauncherNow(): UpdateCheck = container.checkLauncherNow()

    suspend fun setLauncherChannel(channel: ReleaseChannel): UpdateCheck = container.setLauncherChannel(channel)

    /** Shows the review sheet of the newer version, which lists what it asks for. */
    fun reviewUpdate(app: StoredApp) {
        val base = app.registryBase ?: return
        val code = app.code ?: return
        submit("$base/i/$code")
    }

    private fun askNotificationPermissionAfter(state: InstallState) {
        if (state is InstallState.Downloading) installingReview = state.review
        if (state !is InstallState.Installed) return
        val declaresNotifications = installingReview?.let { it.appId == state.appId && "notifications" in it.permissions } == true
        if (declaresNotifications && container.notifications.isPromptDueAfterInstall()) mutablePermissionRequests.trySend(Unit)
    }

    /** A pasted code or link, a scanned QR, a `kipkit://install` link or shared text. */
    fun submit(input: String) {
        val text = input.trim().take(MAX_INPUT_CHARACTERS)
        if (text.isEmpty()) return
        resolveJob?.cancel()
        resolveJob =
            viewModelScope.launch {
                container.startup.await()
                container.installer.resolve(text)
            }
    }

    fun confirmInstall() {
        installJob = viewModelScope.launch { container.installer.confirm() }
    }

    /** Stops a download in progress and leaves nothing behind. Ignored once the app is being placed on disk. */
    fun cancelInstall() {
        if (installState.value is InstallState.Downloading) installJob?.cancel()
    }

    /** The tile's "installed" moment is over. */
    fun finishTileAnimation() {
        mutableJustInstalled.value = null
    }

    /** Closes the install page; also stops a lookup that has not answered yet. */
    fun dismissInstall() {
        resolveJob?.cancel()
        container.installer.dismiss()
    }

    /** The page of an installed app from what the phone stored: what it can use is what was granted at install. */
    suspend fun localPage(app: StoredApp): AppPageModel =
        appPageOf(app, container.storage.apps.declaration(app.id), described = null, fingerprint = authorFingerprint(app.pinnedKey))

    /** The same page with the description, author and size the registry gives now; `null` when it cannot be reached. */
    suspend fun describedPage(app: StoredApp): AppPageModel? {
        val described = container.installer.describe(app) ?: return null
        return appPageOf(app, container.storage.apps.declaration(app.id), described, authorFingerprint(app.pinnedKey))
    }

    fun shareLinkOf(app: StoredApp): String? = if (app.source == AppSource.REGISTRY) shareLink(app.registryBase, app.code) else null

    fun iconFile(app: StoredApp): File = File(container.storage.apps.directoryOf(app), app.icon)

    fun uninstall(appId: String) {
        closeApp(appId)
        viewModelScope.launch {
            container.cleaner.uninstall(appId)
            container.shortcuts.disable(appId)
        }
    }

    fun clearData(appId: String) {
        closeApp(appId)
        viewModelScope.launch { container.cleaner.clearData(appId) }
    }

    /** Apps removed from this device that their registry can install again; `null` until the first read. */
    val removedApps: StateFlow<List<RemovedApp>?> =
        container.storage.apps
            .observeLibrary()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS), null)

    private val mutableShelves = MutableStateFlow<List<RegistryShelf>>(emptyList())

    /** The catalog of every registry the user has used, loaded by [loadLibrary]. */
    val shelves: StateFlow<List<RegistryShelf>> = mutableShelves.asStateFlow()

    private var libraryJob: Job? = null

    fun loadLibrary() {
        libraryJob?.cancel()
        libraryJob =
            viewModelScope.launch {
                val bases =
                    registriesToBrowse(
                        settings.defaultRegistry(),
                        container.storage.apps.all(),
                        container.storage.apps
                            .observeLibrary()
                            .first(),
                    )
                mutableShelves.value = bases.map { RegistryShelf(it, CatalogState.Loading) }
                bases.forEach { base ->
                    launch {
                        val state = container.catalogs.load(base)
                        mutableShelves.update { shelves -> shelves.map { if (it.base == base) it.copy(state = state) else it } }
                    }
                }
            }
    }

    suspend fun catalogIcon(
        base: String,
        entry: CatalogEntry,
    ): ByteArray? = container.catalogs.icon(base, entry)

    fun removedIcon(appId: String): File = container.storage.apps.libraryIcon(appId)

    /** Opens the review sheet, as a pasted link would. */
    fun installFromLibrary(
        base: String,
        code: String,
    ) = submit("$base/i/$code")

    fun forget(appId: String) {
        viewModelScope.launch { container.storage.apps.forget(appId) }
    }

    fun addToHomeScreen(app: StoredApp): Boolean = container.shortcuts.requestPin(app, iconFile(app))

    fun setDeveloperMode(enabled: Boolean) = settings.setDeveloperMode(enabled)

    /** Saves the default registry; returns a message for the user when [raw] is not acceptable. Blank clears it. */
    suspend fun saveDefaultRegistry(raw: String): UiText? {
        if (raw.isBlank()) {
            settings.setDefaultRegistry(null)
            return null
        }
        return when (val parsed = parseRegistryBase(raw, settings.developerMode.value)) {
            is RegistryResult.Success -> {
                settings.setDefaultRegistry(parsed.value)
                null
            }
            is RegistryResult.Failure -> describeFailure(parsed.code.name)
        }
    }

    companion object {
        val Factory =
            viewModelFactory {
                initializer { LauncherViewModel((this[APPLICATION_KEY] as KipkitApplication).container) }
            }
    }
}
