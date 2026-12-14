package dev.kipkit.launcher.storage

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val PREFERENCES_NAME = "kipkit_settings"
private const val DEVELOPER_MODE_KEY = "developer_mode"
private const val ONBOARDING_SEEN_KEY = "onboarding_seen"
private const val DEFAULT_REGISTRY_SEEDED_KEY = "default_registry_seeded"

/** Launcher settings: the default registry (a `registries` row) and developer mode (read synchronously by the runtime). */
public class SettingsStore internal constructor(
    context: Context,
    private val registries: RegistryDao,
    private val now: () -> Long,
) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val developerModeState = MutableStateFlow(preferences.getBoolean(DEVELOPER_MODE_KEY, false))

    public val developerMode: StateFlow<Boolean> = developerModeState.asStateFlow()

    private val onboardingSeenState = MutableStateFlow(preferences.getBoolean(ONBOARDING_SEEN_KEY, false))

    /** Whether the first-run screen was shown and closed (docs/specs/launcher-android.md#first-run). */
    public val onboardingSeen: StateFlow<Boolean> = onboardingSeenState.asStateFlow()

    public fun markOnboardingSeen() {
        preferences.edit().putBoolean(ONBOARDING_SEEN_KEY, true).apply()
        onboardingSeenState.value = true
    }

    public fun setDeveloperMode(enabled: Boolean) {
        preferences.edit().putBoolean(DEVELOPER_MODE_KEY, enabled).apply()
        developerModeState.value = enabled
    }

    public fun observeDefaultRegistry(): Flow<String?> = registries.observeDefaultBase()

    public suspend fun defaultRegistry(): String? = registries.defaultBase()

    /** [base] must already be a validated registry base URL; `null` clears the default. */
    public suspend fun setDefaultRegistry(base: String?): Unit = registries.setDefault(base, now())

    /**
     * Makes [base] the default registry the first time only, and only when the user has none: a registry saved by the user,
     * or cleared on purpose later, always wins. `null` or blank (debug builds) does nothing and leaves the choice open.
     */
    public suspend fun seedDefaultRegistry(base: String?) {
        if (base.isNullOrBlank() || preferences.getBoolean(DEFAULT_REGISTRY_SEEDED_KEY, false)) return
        if (registries.defaultBase() == null) registries.setDefault(base, now())
        preferences.edit().putBoolean(DEFAULT_REGISTRY_SEEDED_KEY, true).apply()
    }
}
