package dev.kipkit.launcher.install

import dev.kipkit.launcher.corepackage.PackageResult
import dev.kipkit.launcher.coreregistry.PackageDownload
import dev.kipkit.launcher.coreregistry.RegistryApp
import dev.kipkit.launcher.coreregistry.RegistryClient
import dev.kipkit.launcher.coreregistry.RegistryReference
import dev.kipkit.launcher.coreregistry.RegistryResult
import dev.kipkit.launcher.coreregistry.parseReference
import dev.kipkit.launcher.storage.AppInstall
import dev.kipkit.launcher.storage.AppSource
import dev.kipkit.launcher.storage.AppStore
import dev.kipkit.launcher.storage.RegistryRecord
import dev.kipkit.launcher.storage.StoredApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Local failure with no spec code of its own (disk or database error while installing). */
internal const val INSTALL_FAILED = "E_INSTALL_FAILED"
private const val METADATA_MISMATCH = "E_METADATA_MISMATCH"

interface InstallSettings {
    suspend fun defaultRegistry(): String?

    fun isDeveloperMode(): Boolean
}

/** [appsDirectory] is `filesDir/apps`; [stagingDirectory] is `cacheDir`, on the same filesystem so the final rename is atomic. */
class InstallDirectories(
    val appsDirectory: File,
    val stagingDirectory: File,
)

/** What a confirmed install needs, fixed while the user reviewed the sheet. */
private class Pending(
    val reference: RegistryReference,
    val registryName: String,
    val app: RegistryApp,
    val review: InstallReview,
    val client: RegistryClient,
)

private sealed interface Step<out T> {
    data class Done<out T>(
        val value: T,
    ) : Step<T>

    data class Stopped(
        val failure: InstallFailure,
    ) : Step<Nothing>
}

private inline fun <T> Step<T>.getOrReturn(exit: (Step.Stopped) -> Nothing): T =
    when (this) {
        is Step.Done -> value
        is Step.Stopped -> exit(this)
    }

/**
 * Install state machine of docs/specs/launcher-android.md#installation. Any failure leaves no app,
 * no database rows and no files behind (SEC-PKG-13).
 */
class Installer(
    private val store: AppStore,
    private val settings: InstallSettings,
    private val directories: InstallDirectories,
    private val clientFor: (developerMode: Boolean) -> RegistryClient = { RegistryClient(developerMode = it) },
    private val now: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** Whether a window of the app is open; its old version directory is then kept until the next startup sweep. */
    private val isOpen: (appId: String) -> Boolean = { false },
    /** Called once an install or update is saved, so the app's background tasks can be registered with the system. */
    private val onPlaced: suspend (appId: String) -> Unit = {},
) {
    private val mutableState = MutableStateFlow<InstallState>(InstallState.Idle)
    private var pending: Pending? = null

    /** One install or update places files at a time. */
    private val placing = Mutex()

    val state: StateFlow<InstallState> = mutableState.asStateFlow()

    /** `resolving → reviewing`, or `failed`. [input] is a pasted code, link, `kipkit://` link or scanned QR text. */
    suspend fun resolve(input: String) {
        mutableState.value = InstallState.Resolving
        pending = null
        when (val step = withContext(io) { guarded { fetchPending(input) } }) {
            is Step.Stopped -> mutableState.value = InstallState.Failed(step.failure)
            is Step.Done -> {
                pending = step.value
                mutableState.value = InstallState.Reviewing(step.value.review)
            }
        }
    }

    /**
     * `downloading → verifying → installing → installed`, or `failed`. Only valid while reviewing.
     * Cancelling the caller during download or verification stops the work, leaves nothing behind and returns to idle;
     * once files are being placed the install runs to its end.
     */
    suspend fun confirm() {
        val current = pending
        if (current == null || mutableState.value !is InstallState.Reviewing) return
        pending = null
        val step =
            try {
                withContext(io) { guarded { placing.withLock { install(current) { mutableState.value = it } } } }
            } catch (cancelled: CancellationException) {
                mutableState.value = InstallState.Idle
                throw cancelled
            }
        mutableState.value =
            when (step) {
                is Step.Stopped -> InstallState.Failed(step.failure)
                is Step.Done -> InstallState.Installed(step.value)
            }
    }

    /** Back to idle: cancels a review, or clears a finished or failed install. Ignored while an install is running. */
    fun dismiss() {
        if (mutableState.value is InstallState.Downloading ||
            mutableState.value is InstallState.Verifying ||
            mutableState.value is InstallState.Installing
        ) {
            return
        }
        pending = null
        mutableState.value = InstallState.Idle
    }

    /**
     * Automatic update of [app] from its registry (docs/specs/registry-protocol.md#updates), without the review sheet and
     * without touching [state]. Installs only when [decideUpdate] says nothing new needs the user's consent.
     */
    suspend fun update(app: StoredApp): UpdateResult {
        val base = app.registryBase
        val code = app.code
        if (app.source != AppSource.REGISTRY || base == null || code == null) return UpdateResult.UpToDate
        return withContext(io) {
            try {
                checkAndUpdate(app, RegistryReference(base, code))
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                UpdateResult.Failed(INSTALL_FAILED)
            }
        }
    }

    /**
     * What the registry says about an installed [app] now (description, author, size), for its page. Changes no state and
     * returns `null` when the registry cannot be reached: the page then shows what is stored on this phone.
     */
    suspend fun describe(app: StoredApp): InstallReview? {
        val base = app.registryBase
        val code = app.code
        if (app.source != AppSource.REGISTRY || base == null || code == null) return null
        return withContext(io) {
            try {
                val client = clientFor(settings.isDeveloperMode())
                val offered = (client.fetchApp(base, code) as? RegistryResult.Success)?.value
                val registry = (client.fetchRegistry(base) as? RegistryResult.Success)?.value
                if (offered == null || offered.manifest.id != app.id) {
                    null
                } else {
                    reviewOf(RegistryReference(base, code), registry?.name ?: base, offered, null, app)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
        }
    }

    private suspend fun checkAndUpdate(
        app: StoredApp,
        reference: RegistryReference,
    ): UpdateResult {
        val client = clientFor(settings.isDeveloperMode())
        val offered =
            when (val fetched = client.fetchApp(reference.base, reference.code)) {
                is RegistryResult.Success -> fetched.value
                is RegistryResult.Failure -> return UpdateResult.Failed(fetched.code.name)
            }
        val declared = store.declaration(app.id) ?: return UpdateResult.UpToDate
        when (decideUpdate(app, declared, offered.manifest)) {
            UpdateDecision.None -> return UpdateResult.UpToDate
            is UpdateDecision.NeedsConsent -> return UpdateResult.NeedsConsent(offered.manifest.version)
            UpdateDecision.Silent -> Unit
        }
        val registryName =
            when (val fetched = client.fetchRegistry(reference.base)) {
                is RegistryResult.Success -> fetched.value.name
                is RegistryResult.Failure -> return UpdateResult.Failed(fetched.code.name)
            }
        val pending = Pending(reference, registryName, offered, reviewOf(reference, registryName, offered, null, app), client)
        return when (val step = placing.withLock { install(pending) {} }) {
            is Step.Stopped -> UpdateResult.Failed(step.failure.code)
            is Step.Done -> UpdateResult.Updated(offered.manifest.version)
        }
    }

    private suspend fun fetchPending(input: String): Step<Pending> {
        val developerMode = settings.isDeveloperMode()
        val reference =
            when (val parsed = parseReference(input, settings.defaultRegistry(), developerMode)) {
                is RegistryResult.Success -> parsed.value
                is RegistryResult.Failure -> return stop(parsed.code.name, parsed.message)
            }
        val client = clientFor(developerMode)
        val registry =
            when (val fetched = client.fetchRegistry(reference.base)) {
                is RegistryResult.Success -> fetched.value
                is RegistryResult.Failure -> return stop(fetched.code.name, fetched.message)
            }
        val app =
            when (val fetched = client.fetchApp(reference.base, reference.code)) {
                is RegistryResult.Success -> fetched.value
                is RegistryResult.Failure -> return stop(fetched.code.name, fetched.message)
            }
        val icon = (client.fetchIcon(reference.base, app) as? RegistryResult.Success)?.value
        val installed = store.find(app.manifest.id)
        val review = reviewOf(reference, registry.name, app, icon, installed)
        return Step.Done(Pending(reference, registry.name, app, review, client))
    }

    private fun reviewOf(
        reference: RegistryReference,
        registryName: String,
        app: RegistryApp,
        icon: ByteArray?,
        installed: StoredApp?,
    ): InstallReview =
        InstallReview(
            appId = app.manifest.id,
            code = reference.code,
            registryBase = reference.base,
            registryName = registryName,
            name = app.manifest.name,
            version = app.manifest.version,
            authorName = app.manifest.author.name,
            authorFingerprint = authorFingerprint(app.signature.publicKey),
            description = app.manifest.description,
            sizeBytes = app.size,
            permissions = app.manifest.permissions,
            networkHosts = app.manifest.network.connect,
            allowsLocalNetwork = app.manifest.network.lan,
            icon = icon,
            installedVersion = installed?.version,
        )

    /** [report] receives the progress states; the review-sheet flow shows them, automatic updates ignore them. */
    private suspend fun install(
        pending: Pending,
        report: (InstallState) -> Unit,
    ): Step<String> {
        val review = pending.review
        report(InstallState.Downloading(review, progress = 0f))
        val valid = download(pending, report).getOrReturn { return it }
        report(InstallState.Verifying(review))
        val installed = store.find(valid.manifest.id)
        val pinnedKey = verify(pending, valid, installed).getOrReturn { return it }
        currentCoroutineContext().ensureActive()
        report(InstallState.Installing(review))
        return withContext(NonCancellable) { place(pending, valid, pinnedKey, installed) }
    }

    private suspend fun download(
        pending: Pending,
        report: (InstallState) -> Unit,
    ): Step<PackageResult.Valid> {
        val size = pending.app.size.toFloat()
        val job = currentCoroutineContext().job
        val download =
            pending.client.downloadPackage(pending.reference.base, pending.app) { bytes ->
                job.ensureActive()
                report(InstallState.Downloading(pending.review, (bytes / size).coerceIn(0f, 1f)))
            }
        return when (download) {
            is PackageDownload.Verified -> Step.Done(download.validated)
            is PackageDownload.Failed -> stop(download.code.name, download.message)
            is PackageDownload.InvalidPackage -> stop(download.code.name, download.message)
        }
    }

    private fun verify(
        pending: Pending,
        valid: PackageResult.Valid,
        installed: StoredApp?,
    ): Step<String> {
        if (valid.signature.publicKey != pending.app.signature.publicKey) {
            return stop(METADATA_MISMATCH, "Package is signed with a different key than the one the sheet showed")
        }
        return when (val trust = decideTrust(installed, valid)) {
            is TrustDecision.Accepted -> Step.Done(trust.pinnedKey)
            is TrustDecision.Rejected -> Step.Stopped(trust.failure)
        }
    }

    private suspend fun place(
        pending: Pending,
        valid: PackageResult.Valid,
        pinnedKey: String,
        installed: StoredApp?,
    ): Step<String> {
        val manifest = valid.manifest
        val label = appLabel(manifest.id)
        val staging = File(directories.stagingDirectory, "$STAGING_PREFIX${UUID.randomUUID()}")
        val target = File(directories.appsDirectory, "$label/${manifest.version}")
        try {
            writePackageFiles(staging, valid.files)
            moveIntoPlace(staging, target)
            store.save(record(pending, valid, label, pinnedKey, installed))
        } catch (_: Exception) {
            deleteWithEmptyParent(target)
            return stop(INSTALL_FAILED, "Could not save the app on this device")
        } finally {
            staging.deleteRecursively()
        }
        if (installed != null && installed.version != manifest.version && !isOpen(manifest.id)) {
            File(directories.appsDirectory, "${installed.label}/${installed.version}").deleteRecursively()
        }
        onPlaced(manifest.id)
        return Step.Done(manifest.id)
    }

    private fun record(
        pending: Pending,
        valid: PackageResult.Valid,
        label: String,
        pinnedKey: String,
        installed: StoredApp?,
    ): AppInstall {
        val manifest = valid.manifest
        val timestamp = now()
        val app =
            StoredApp(
                id = manifest.id,
                label = label,
                name = manifest.name,
                version = manifest.version,
                registryBase = pending.reference.base,
                code = pending.reference.code,
                pinnedKey = pinnedKey,
                entry = manifest.entry,
                icon = manifest.icon,
                installedAt = installed?.installedAt ?: timestamp,
                updatedAt = timestamp,
                source = AppSource.REGISTRY,
                autoUpdate = installed?.autoUpdate ?: false,
            )
        return AppInstall(
            app,
            manifest.permissions,
            networkRulesOf(manifest),
            RegistryRecord(pending.reference.base, pending.registryName),
            tasksOf(manifest),
        )
    }

    private suspend fun <T> guarded(block: suspend () -> Step<T>): Step<T> =
        try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            stop(INSTALL_FAILED, "Unexpected error while installing")
        }

    private fun stop(
        code: String,
        message: String,
    ): Step.Stopped = Step.Stopped(InstallFailure(code, message))
}
