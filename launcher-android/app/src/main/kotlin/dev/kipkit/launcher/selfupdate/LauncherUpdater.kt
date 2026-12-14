package dev.kipkit.launcher.selfupdate

import dev.kipkit.launcher.corepackage.isNewerVersion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

internal const val LAUNCHER_CHECK_INTERVAL_MILLIS = 6L * 60 * 60 * 1000
private val APK_NAME = Regex("^kipkit-(.+)\\.apk$")

/** Where the updater keeps the time of its last check, the user's channel and the version that ran last. */
interface UpdatePreferences {
    var lastCheck: Long
    var channel: ReleaseChannel
    var lastRunVersion: String?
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

    /** This start is the first one after an update to [version]. */
    data class Updated(
        val version: String,
    ) : LauncherUpdateState
}

/** What a check the user asked for found. */
sealed interface UpdateCheck {
    data object Off : UpdateCheck

    data object UpToDate : UpdateCheck

    data class Ready(
        val version: String,
    ) : UpdateCheck

    data class Failed(
        val message: String,
    ) : UpdateCheck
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
    private val mutableChannel = MutableStateFlow(preferences.channel)
    private val lock = Mutex()

    val state: StateFlow<LauncherUpdateState?> = mutableState.asStateFlow()

    val channel: StateFlow<ReleaseChannel> = mutableChannel.asStateFlow()

    val isEnabled: Boolean get() = repo.isNotBlank()

    /** Removes partial and unusable files; keeps the newest checked APK as the ready update. */
    suspend fun restore() =
        lock.withLock {
            if (!isEnabled) return@withLock
            val self = installed()
            val previous = preferences.lastRunVersion
            preferences.lastRunVersion = self.versionName
            if (previous != null && isNewerVersion(self.versionName, previous)) {
                mutableState.value = LauncherUpdateState.Updated(self.versionName)
            }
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
            val newest = pickUpdate(usable.map { (version, _) -> placeholder(version) }, self.versionName, ReleaseChannel.BETA)
            usable.filter { (version, _) -> version != newest?.version }.forEach { (_, file) -> file.delete() }
            if (newest != null) mutableState.value = LauncherUpdateState.Ready(newest.version)
        }

    /** Checks the feed when due and downloads a newer release of the user's channel. Failures wait for the next check. */
    suspend fun checkDue() =
        lock.withLock {
            if (!isEnabled || mutableState.value is LauncherUpdateState.Ready) return@withLock
            if (now() - preferences.lastCheck < LAUNCHER_CHECK_INTERVAL_MILLIS) return@withLock
            check()
        }

    /** Checks the feed now, whatever the interval, and says what it found. */
    suspend fun checkNow(): UpdateCheck =
        lock.withLock {
            if (!isEnabled) return@withLock UpdateCheck.Off
            (mutableState.value as? LauncherUpdateState.Ready)?.let { return@withLock UpdateCheck.Ready(it.version) }
            check()
        }

    /**
     * Switches channel. A downloaded update of the old channel is dropped, so leaving beta never installs a beta;
     * an installed beta stays until a newer stable release exists (no downgrades).
     */
    suspend fun setChannel(channel: ReleaseChannel) =
        lock.withLock {
            if (channel == preferences.channel) return@withLock
            preferences.channel = channel
            mutableChannel.value = channel
            preferences.lastCheck = 0
            if (mutableState.value is LauncherUpdateState.Ready) {
                directory.listFiles().orEmpty().forEach { it.delete() }
                mutableState.value = null
            }
        }

    private fun check(): UpdateCheck {
        preferences.lastCheck = now()
        val self = installed()
        return try {
            val releases = parseReleases(download.fetchFeed(feedUrl(repo)))
            val release = pickUpdate(releases, self.versionName, preferences.channel) ?: return UpdateCheck.UpToDate
            directory.mkdirs()
            val target = File(directory, "kipkit-${release.version}.apk")
            download.downloadApk(release, target)
            val rejection = rejectApk(inspect(target), release.version, self)
            if (rejection != null) {
                target.delete()
                UpdateCheck.Failed(rejection)
            } else {
                mutableState.value = LauncherUpdateState.Ready(release.version)
                UpdateCheck.Ready(release.version)
            }
        } catch (error: UpdateException) {
            // Offline, rate limited or a bad release: the next check tries again.
            UpdateCheck.Failed(error.message ?: error.code)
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

    /** Hides a failure or the "updated" notice once the user has seen it. */
    fun dismissNotice() {
        val current = mutableState.value
        if (current is LauncherUpdateState.Failed || current is LauncherUpdateState.Updated) mutableState.value = null
    }
}

internal fun feedUrl(repo: String): String = "https://api.github.com/repos/$repo/releases?per_page=30"

private fun placeholder(version: String) = LauncherRelease(version, ReleaseChannel.STABLE, "", 0, "")
