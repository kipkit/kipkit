package dev.kipkit.launcher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.kipkit.launcher.coreregistry.RegistryResult
import dev.kipkit.launcher.coreregistry.parseRegistryBase
import dev.kipkit.launcher.install.InstallState
import dev.kipkit.launcher.install.describeFailure
import dev.kipkit.launcher.storage.StoredApp
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

private const val MAX_INPUT_CHARACTERS = 2048
private const val SUBSCRIPTION_TIMEOUT_MILLIS = 5_000L

class LauncherViewModel(
    private val container: AppContainer,
) : ViewModel() {
    private val settings = container.storage.settings

    val installState: StateFlow<InstallState> = container.installer.state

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
        viewModelScope.launch { container.installer.confirm() }
    }

    fun dismissInstall() = container.installer.dismiss()

    fun iconFile(app: StoredApp): File = File(container.storage.apps.directoryOf(app), app.icon)

    fun uninstall(appId: String) {
        viewModelScope.launch { container.cleaner.uninstall(appId) }
    }

    fun clearData(appId: String) {
        viewModelScope.launch { container.cleaner.clearData(appId) }
    }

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
