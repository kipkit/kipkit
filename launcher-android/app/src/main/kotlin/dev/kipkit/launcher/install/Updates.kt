package dev.kipkit.launcher.install

import dev.kipkit.launcher.corepackage.Manifest
import dev.kipkit.launcher.corepackage.isNewerVersion
import dev.kipkit.launcher.storage.AppDeclaration
import dev.kipkit.launcher.storage.AppSource
import dev.kipkit.launcher.storage.StoredApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** How often one app is checked at most: docs/specs/registry-protocol.md#updates. */
const val UPDATE_CHECK_INTERVAL_MILLIS = 60 * 60 * 1000L

sealed interface UpdateDecision {
    /** Not newer, or not the same app. */
    data object None : UpdateDecision

    /** Newer and asks for nothing the user has not seen: install without asking. */
    data object Silent : UpdateDecision

    /** Newer but declares permissions or network hosts the installed version did not: only through the review sheet. */
    data class NeedsConsent(
        val addedPermissions: List<String>,
        val addedHosts: List<String>,
    ) : UpdateDecision
}

/** SEC-PKG-14: an automatic update never adds a permission or a network host, and never replaces one app with another. */
fun decideUpdate(
    installed: StoredApp,
    declared: AppDeclaration,
    offered: Manifest,
): UpdateDecision {
    if (offered.id != installed.id || !isNewerVersion(offered.version, installed.version)) return UpdateDecision.None
    val addedPermissions = offered.permissions.distinct().filterNot { it in declared.permissions }
    val addedHosts = networkRulesOf(offered).map { it.pattern }.filterNot { it in declared.networkPatterns }
    return if (addedPermissions.isEmpty() && addedHosts.isEmpty()) {
        UpdateDecision.Silent
    } else {
        UpdateDecision.NeedsConsent(addedPermissions, addedHosts)
    }
}

sealed interface UpdateResult {
    data object UpToDate : UpdateResult

    data class Updated(
        val version: String,
    ) : UpdateResult

    data class NeedsConsent(
        val version: String,
    ) : UpdateResult

    /** Network, registry or package failure: nothing changed; the next check tries again. */
    data class Failed(
        val code: String,
    ) : UpdateResult
}

fun interface AppUpdater {
    suspend fun update(app: StoredApp): UpdateResult
}

/** Looks for updates of registry apps, at most once per [UPDATE_CHECK_INTERVAL_MILLIS] per app. */
class AppUpdates(
    private val installedApps: suspend () -> List<StoredApp>,
    private val updater: AppUpdater,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val lastCheck = mutableMapOf<String, Long>()
    private val choosing = Mutex()
    private val mutableAwaitingConsent = MutableStateFlow<Map<String, String>>(emptyMap())

    /** App id to the newer version that waits for the user's consent. */
    val awaitingConsent: StateFlow<Map<String, String>> = mutableAwaitingConsent.asStateFlow()

    /** Checks the registry apps that are due; only [appId] when given. */
    suspend fun checkDue(appId: String? = null) {
        val due =
            choosing.withLock {
                val time = now()
                installedApps()
                    .filter { it.source == AppSource.REGISTRY && (appId == null || it.id == appId) }
                    .filter { app -> lastCheck[app.id]?.let { time - it < UPDATE_CHECK_INTERVAL_MILLIS } != true }
                    .onEach { lastCheck[it.id] = time }
            }
        for (app in due) {
            when (val result = updater.update(app)) {
                is UpdateResult.NeedsConsent -> mutableAwaitingConsent.update { it + (app.id to result.version) }
                is UpdateResult.Updated, UpdateResult.UpToDate -> mutableAwaitingConsent.update { it - app.id }
                is UpdateResult.Failed -> Unit
            }
        }
    }
}
