package dev.kipkit.launcher.storage

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val PREFERENCES_NAME = "kipkit_settings"
private const val DEVELOPER_MODE_KEY = "developer_mode"

/** Launcher settings: the default registry (a `registries` row) and developer mode (read synchronously by the runtime). */
public class SettingsStore internal constructor(
    context: Context,
    private val registries: RegistryDao,
    private val now: () -> Long,
) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val developerModeState = MutableStateFlow(preferences.getBoolean(DEVELOPER_MODE_KEY, false))

    public val developerMode: StateFlow<Boolean> = developerModeState.asStateFlow()

    public fun setDeveloperMode(enabled: Boolean) {
        preferences.edit().putBoolean(DEVELOPER_MODE_KEY, enabled).apply()
        developerModeState.value = enabled
    }

    public fun observeDefaultRegistry(): Flow<String?> = registries.observeDefaultBase()

    public suspend fun defaultRegistry(): String? = registries.defaultBase()

    /** [base] must already be a validated registry base URL; `null` clears the default. */
    public suspend fun setDefaultRegistry(base: String?): Unit = registries.setDefault(base, now())
}
