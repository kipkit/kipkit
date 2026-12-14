package dev.kipkit.launcher.selfupdate

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

internal const val LAUNCHER_CHECK_INTERVAL_MILLIS = 6L * 60 * 60 * 1000
private val APK_NAME = Regex("^kipkit-(.+)\\.apk$")

/** Where the updater keeps the time of its last check and the user's channel. */
interface UpdatePreferences {
    var lastCheck: Long
    var channel: ReleaseChannel
}

sealed interface LauncherUpdateState {
    data class Ready(
        val version: String,
    ) : LauncherUpdateState

    data class Installing(
        val version: String,
    ) : LauncherUpdateState

    data class Failed(
        val message: String,
    ) : LauncherUpdateState
}

/**
 * Finds, downloads and checks the next launcher version (docs/specs/launcher-android.md#launcher-updates).
 * Installing is the platform's job: [takeReady] hands over the checked file.
 */
class LauncherUpdater(
    private val repo: String,
    private val directory: File,
    private val download: ReleaseSource,
    private val installed: () -> ApkFacts,
    private val inspect: (File) -> ApkFacts?,
    private val preferences: UpdatePreferences,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val mutableState = MutableStateFlow<LauncherUpdateState?>(null)
    private val lock = Mutex()

    val state: StateFlow<LauncherUpdateState?> = mutableState.asStateFlow()

    val isEnabled: Boolean get() = repo.isNotBlank()

    /** Removes partial and unusable files; keeps the newest checked APK as the ready update. */
    suspend fun restore() =
        lock.withLock {
            if (!isEnabled) return@withLock
            val self = installed()
            val usable =
                directory.listFiles().orEmpty().mapNotNull { file ->
                    val version = APK_NAME.matchEntire(file.name)?.groupValues?.get(1)
                    if (version == null || rejectApk(inspect(file), version, self) != null) {
                        file.delete()
                        null
                    } else {
                        version to file
                    }
                }
            val newest = pickUpdate(usable.map { (version, _) -> placeholder(version) }, self.versionName, ReleaseChannel.NIGHTLY)
            usable.filter { (version, _) -> version != newest?.version }.forEach { (_, file) -> file.delete() }
            if (newest != null) mutableState.value = LauncherUpdateState.Ready(newest.version)
        }

    /** Checks the feed when due and downloads a newer release of the user's channel. Failures wait for the next check. */
    suspend fun checkDue() =
        lock.withLock {
            if (!isEnabled || mutableState.value is LauncherUpdateState.Ready) return@withLock
            if (now() - preferences.lastCheck < LAUNCHER_CHECK_INTERVAL_MILLIS) return@withLock
            preferences.lastCheck = now()
            val self = installed()
            try {
                val releases = parseReleases(download.fetchFeed(feedUrl(repo)))
                val release = pickUpdate(releases, self.versionName, preferences.channel) ?: return@withLock
                directory.mkdirs()
                val target = File(directory, "kipkit-${release.version}.apk")
                download.downloadApk(release, target)
                if (rejectApk(inspect(target), release.version, self) != null) {
                    target.delete()
                } else {
                    mutableState.value = LauncherUpdateState.Ready(release.version)
                }
            } catch (_: UpdateException) {
                // Offline, rate limited or a bad release: the next check tries again.
            }
        }

    /**
     * The ready APK, marked as installing. It stays on disk until the outcome: a failure deletes it, and after a
     * successful install the new version's [restore] deletes it (no longer newer).
     */
    fun takeReady(): File? {
        val ready = mutableState.value as? LauncherUpdateState.Ready ?: return null
        val file = File(directory, "kipkit-${ready.version}.apk")
        if (!file.isFile) {
            mutableState.value = null
            return null
        }
        mutableState.value = LauncherUpdateState.Installing(ready.version)
        return file
    }

    /** Android did not install: the file is deleted and the next check downloads again (SEC-UPD-06). */
    fun installFailed(message: String) {
        val installing = mutableState.value as? LauncherUpdateState.Installing
        if (installing != null) File(directory, "kipkit-${installing.version}.apk").delete()
        mutableState.value = LauncherUpdateState.Failed(message)
    }

    /** The user cancelled, or a background attempt needed the user: the file stays and the banner comes back. */
    fun installDeferred() {
        val installing = mutableState.value as? LauncherUpdateState.Installing ?: return
        mutableState.value = LauncherUpdateState.Ready(installing.version)
    }

    fun dismissFailure() {
        if (mutableState.value is LauncherUpdateState.Failed) mutableState.value = null
    }
}

internal fun feedUrl(repo: String): String = "https://api.github.com/repos/$repo/releases?per_page=30"

private fun placeholder(version: String) = LauncherRelease(version, ReleaseChannel.STABLE, "", 0, "")
