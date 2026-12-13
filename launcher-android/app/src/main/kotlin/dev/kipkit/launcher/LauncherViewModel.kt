package dev.kipkit.launcher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.kipkit.launcher.coreregistry.RegistryResult
import dev.kipkit.launcher.coreregistry.parseRegistryBase
import dev.kipkit.launcher.install.InstallState
import dev.kipkit.launcher.install.InstallTile
import dev.kipkit.launcher.install.TilePhase
import dev.kipkit.launcher.install.describeFailure
import dev.kipkit.launcher.install.nextTile
import dev.kipkit.launcher.storage.StoredApp
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private val mutableInstallTile = MutableStateFlow<InstallTile?>(null)

    val installState: StateFlow<InstallState> = container.installer.state

    /** The grey tile of the app being installed; `null` when none is. */
    val installTile: StateFlow<InstallTile?> = mutableInstallTile.asStateFlow()

    val isPinSupported: Boolean get() = container.shortcuts.isPinSupported

    init {
        viewModelScope.launch {
            installState.collect { state -> mutableInstallTile.update { nextTile(it, state) } }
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

    /** A pasted code or link, a scanned QR, a `kipkit://install` link or shared text. */
    fun submit(input: String) {
        val text = input.trim().take(MAX_INPUT_CHARACTERS)
        if (text.isEmpty()) return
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
        if (mutableInstallTile.value?.phase == TilePhase.Downloading) installJob?.cancel()
    }

    /** The tile's pop or shake is over. */
    fun finishTileAnimation() = mutableInstallTile.update { tile -> tile?.takeIf { it.isRunning } }

    fun dismissInstall() = container.installer.dismiss()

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

    fun addToHomeScreen(app: StoredApp): Boolean = container.shortcuts.requestPin(app, iconFile(app))

    fun setDeveloperMode(enabled: Boolean) = settings.setDeveloperMode(enabled)

    /** Saves the default registry; returns a message for the user when [raw] is not acceptable. Blank clears it. */
    suspend fun saveDefaultRegistry(raw: String): String? {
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
