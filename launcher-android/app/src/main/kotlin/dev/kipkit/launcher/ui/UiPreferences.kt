package dev.kipkit.launcher.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val PREFERENCES_NAME = "kipkit_ui"
private const val THEME_KEY = "theme_mode"

/** How the launcher looks, kept apart from `:storage` because it is about this screen only. */
class UiPreferences(
    context: Context,
) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val mutableTheme = MutableStateFlow(themeModeOf(preferences.getString(THEME_KEY, null)))

    val themeMode: StateFlow<ThemeMode> = mutableTheme.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        preferences.edit().putString(THEME_KEY, mode.name).apply()
        mutableTheme.value = mode
    }
}

/** An unknown or missing stored value means the phone's own setting. */
internal fun themeModeOf(stored: String?): ThemeMode = ThemeMode.entries.firstOrNull { it.name == stored } ?: ThemeMode.System
