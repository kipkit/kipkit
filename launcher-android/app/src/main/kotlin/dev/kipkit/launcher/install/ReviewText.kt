package dev.kipkit.launcher.install

import dev.kipkit.launcher.R
import dev.kipkit.launcher.text.UiText
import dev.kipkit.launcher.text.uiText

private const val KIBIBYTE = 1024.0
private const val MEBIBYTE = KIBIBYTE * KIBIBYTE

/** The size of a package in the largest unit that keeps it readable; the phone's language writes the number. */
fun formatSize(bytes: Long): UiText =
    when {
        bytes >= MEBIBYTE -> uiText(R.string.size_megabytes, bytes / MEBIBYTE)
        bytes >= KIBIBYTE -> uiText(R.string.size_kilobytes, bytes / KIBIBYTE)
        else -> uiText(R.string.size_bytes, bytes)
    }

/** What a user should read for [code]: the technical `E_*` code stays in the expandable details. */
fun describeFailure(code: String): UiText =
    UiText.Res(
        when (code) {
            "E_REF_INVALID" -> R.string.failure_ref_invalid
            "E_REGISTRY_INSECURE" -> R.string.failure_registry_insecure
            "E_REGISTRY_UNREACHABLE" -> R.string.failure_registry_unreachable
            "E_REGISTRY_NOT_FOUND" -> R.string.failure_registry_not_found
            "E_REGISTRY_TOO_LARGE", "E_REGISTRY_INVALID", "E_REGISTRY_PROTOCOL" -> R.string.failure_registry_unusable
            "E_INTEGRITY", "E_METADATA_MISMATCH" -> R.string.failure_integrity
            "E_SIG_MISSING", "E_SIG_DIGEST", "E_SIG_INVALID" -> R.string.failure_signature
            "E_KEY_MISMATCH" -> R.string.failure_key_mismatch
            "E_DOWNGRADE" -> R.string.failure_downgrade
            "E_INSTALL_FAILED" -> R.string.failure_install_failed
            else -> if (code.startsWith("E_PKG_") || code == "E_MANIFEST_INVALID") R.string.failure_package else R.string.failure_generic
        },
    )
