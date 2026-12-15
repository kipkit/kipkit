package dev.kipkit.launcher.install

import java.util.Locale

private const val KIBIBYTE = 1024.0
private const val MEBIBYTE = KIBIBYTE * KIBIBYTE

fun formatSize(bytes: Long): String =
    when {
        bytes >= MEBIBYTE -> String.format(Locale.ROOT, "%.1f MB", bytes / MEBIBYTE)
        bytes >= KIBIBYTE -> String.format(Locale.ROOT, "%.0f KB", bytes / KIBIBYTE)
        else -> "$bytes B"
    }

/** What a user should read for [code]: the technical `E_*` code stays in the expandable details. */
fun describeFailure(code: String): String =
    when (code) {
        "E_REF_INVALID" -> "That is not a Kipkit app code or link. Check it and try again."
        "E_REGISTRY_INSECURE" -> "That address is not secure. It has to start with https."
        "E_REGISTRY_UNREACHABLE" -> "Could not reach it. Check your internet connection and the address."
        "E_REGISTRY_NOT_FOUND" -> "No app was found with that code or link."
        "E_REGISTRY_TOO_LARGE", "E_REGISTRY_INVALID", "E_REGISTRY_PROTOCOL" ->
            "The answer was something this version of Kipkit cannot use."
        "E_INTEGRITY", "E_METADATA_MISMATCH" -> "The download does not match what was announced. Nothing was installed."
        "E_SIG_MISSING", "E_SIG_DIGEST", "E_SIG_INVALID" -> "The app's signature is missing or does not check out. Nothing was installed."
        "E_KEY_MISMATCH" -> "This update is signed by a different author than the app you have. Nothing was installed."
        "E_DOWNGRADE" -> "This version is not newer than the one already installed."
        "E_INSTALL_FAILED" -> "The app could not be saved on this device. Nothing was installed."
        else ->
            if (code.startsWith("E_PKG_") || code == "E_MANIFEST_INVALID") {
                "The app package is damaged or breaks the rules. Nothing was installed."
            } else {
                "Something went wrong. Nothing was installed."
            }
    }
