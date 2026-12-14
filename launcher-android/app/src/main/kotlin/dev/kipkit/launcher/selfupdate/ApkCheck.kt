package dev.kipkit.launcher.selfupdate

/** What the launcher reads from an APK, or from itself. [signers] are SHA-256 hex of the signing certificates; empty when Android does not expose them. */
data class ApkFacts(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val signers: Set<String>,
)

/** Null when [apk] may replace [installed] as [expectedVersion]; otherwise why not (SEC-UPD-05). */
fun rejectApk(
    apk: ApkFacts?,
    expectedVersion: String,
    installed: ApkFacts,
): String? =
    when {
        apk == null -> "Not a readable APK"
        apk.packageName != installed.packageName -> "Another app (${apk.packageName})"
        apk.versionName != expectedVersion -> "Version ${apk.versionName} differs from the release $expectedVersion"
        apk.versionCode <= installed.versionCode -> "Version code ${apk.versionCode} is not higher than ${installed.versionCode}"
        // Android rejects another key at install time anyway; this check only saves a doomed prompt.
        apk.signers.isNotEmpty() && installed.signers.isNotEmpty() && apk.signers != installed.signers -> "Signed with another key"
        else -> null
    }
