package dev.kipkit.launcher.notify

import android.content.Context
import androidx.core.content.edit

private const val PREFERENCES = "notifications"
private const val KEY_ASKED = "permission_asked"

/** Remembers that the system notification prompt was shown: it is asked once (docs/specs/launcher-android.md#notifications-and-tasks). */
internal class PermissionPromptRecord(
    context: Context,
) {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    /** `true` the first time only. */
    @Synchronized
    fun takeOnce(): Boolean {
        if (preferences.getBoolean(KEY_ASKED, false)) return false
        preferences.edit { putBoolean(KEY_ASKED, true) }
        return true
    }
}
