package dev.kipkit.launcher.selfupdate

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import dev.kipkit.launcher.KipkitApplication
import java.io.File
import java.security.MessageDigest

private const val EXTRA_INTERACTIVE = "dev.kipkit.launcher.selfupdate.INTERACTIVE"
private const val PREFERENCES_NAME = "kipkit_launcher_update"
private const val LAST_CHECK_KEY = "last_check"
private const val CHANNEL_KEY = "channel"
private const val LAST_RUN_VERSION_KEY = "last_run_version"

/** Hands a checked APK to Android's `PackageInstaller` (docs/specs/launcher-android.md#launcher-updates). */
class SelfInstaller(
    private val context: Context,
) {
    /** True on Android 12+ once Kipkit installed itself: Android then updates it without asking. */
    fun canInstallSilently(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val source = runCatching { context.packageManager.getInstallSourceInfo(context.packageName) }.getOrNull()
        return source?.installingPackageName == context.packageName
    }

    /** Starts the install; the outcome reaches [LauncherUpdateReceiver]. [interactive] lets Android ask the user. */
    fun install(
        apk: File,
        interactive: Boolean,
    ) {
        val installer = context.packageManager.packageInstaller
        val params =
            PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("kipkit.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                session.commit(statusReceiver(sessionId, interactive).intentSender)
            }
        } catch (error: Exception) {
            installer.abandonSession(sessionId)
            throw error
        }
    }

    private fun statusReceiver(
        sessionId: Int,
        interactive: Boolean,
    ): PendingIntent {
        val intent = Intent(context, LauncherUpdateReceiver::class.java).putExtra(EXTRA_INTERACTIVE, interactive)
        // Android adds the status extras, so the intent must be mutable; it is explicit and goes to a private receiver.
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(context, sessionId, intent, PendingIntent.FLAG_UPDATE_CURRENT or mutable)
    }

    fun installedFacts(): ApkFacts = facts(context.packageManager.getPackageInfo(context.packageName, signingFlags()))

    fun inspect(apk: File): ApkFacts? = context.packageManager.getPackageArchiveInfo(apk.path, signingFlags())?.let(::facts)
}

/** Receives the install outcome. Not exported: only Android, through our own PendingIntent, can reach it. */
class LauncherUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val updater = (context.applicationContext as KipkitApplication).container.launcherUpdater
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> Unit // Android restarts the process; the new version cleans up.
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = confirmIntent(intent)
                if (intent.getBooleanExtra(EXTRA_INTERACTIVE, false) && confirm != null) {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } else {
                    context.packageManager.packageInstaller.abandonSession(sessionId)
                    updater.installDeferred()
                }
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> updater.installDeferred()
            else ->
                updater.installFailed(
                    intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Android did not install the update",
                )
        }
    }

    private fun confirmIntent(intent: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_INTENT)
        }
}

/** Update settings in SharedPreferences; a channel this build does not know (old `alpha`, `nightly`) reads as stable. */
class SharedUpdatePreferences(
    context: Context,
) : UpdatePreferences {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    override var lastCheck: Long
        get() = preferences.getLong(LAST_CHECK_KEY, 0)
        set(value) = preferences.edit().putLong(LAST_CHECK_KEY, value).apply()

    override var channel: ReleaseChannel
        get() = ReleaseChannel.fromId(preferences.getString(CHANNEL_KEY, null)) ?: ReleaseChannel.STABLE
        set(value) = preferences.edit().putString(CHANNEL_KEY, value.id).apply()

    override var lastRunVersion: String?
        get() = preferences.getString(LAST_RUN_VERSION_KEY, null)
        set(value) = preferences.edit().putString(LAST_RUN_VERSION_KEY, value).apply()
}

@Suppress("DEPRECATION")
private fun signingFlags(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

@Suppress("DEPRECATION")
private fun facts(info: PackageInfo): ApkFacts {
    val signatures: Array<Signature>? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.signingInfo?.apkContentsSigners else info.signatures
    val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
    return ApkFacts(
        packageName = info.packageName,
        versionName = info.versionName.orEmpty(),
        versionCode = versionCode,
        signers = signatures.orEmpty().map { sha256Hex(it.toByteArray()) }.toSet(),
    )
}

private fun sha256Hex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
