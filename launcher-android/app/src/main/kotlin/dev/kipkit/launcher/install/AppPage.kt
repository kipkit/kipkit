package dev.kipkit.launcher.install

import dev.kipkit.launcher.corepackage.isNewerVersion
import dev.kipkit.launcher.storage.AppDeclaration
import dev.kipkit.launcher.storage.AppSource
import dev.kipkit.launcher.storage.StoredApp
import java.net.URI

/** What the app page is for: asking to install, asking to update, or showing an app that is already here. */
enum class PageMode {
    Install,
    Update,
    Installed,
}

/** Everything an app's own page shows. Built from the registry metadata or from what is stored for an installed app. */
class AppPageModel(
    val appId: String,
    val mode: PageMode,
    val name: String,
    val version: String,
    /** The version on the phone, for an update. */
    val installedVersion: String?,
    val authorName: String?,
    val authorFingerprint: String?,
    val description: String?,
    val sizeBytes: Long?,
    val permissions: List<String>,
    val hosts: List<String>,
    val allowsLocalNetwork: Boolean,
    val registryName: String?,
    val registryHost: String?,
    val shareLink: String?,
    val iconBytes: ByteArray?,
) {
    val canShare: Boolean get() = shareLink != null
}

internal fun hostOfBase(base: String?): String? = base?.let { runCatching { URI(it).host }.getOrNull() ?: it }

/** The page that asks "Install X?" (or "Update X?") for what the registry offers. */
fun appPageOf(review: InstallReview): AppPageModel =
    AppPageModel(
        appId = review.appId,
        mode = if (review.installedVersion == null) PageMode.Install else PageMode.Update,
        name = review.name,
        version = review.version,
        installedVersion = review.installedVersion,
        authorName = review.authorName,
        authorFingerprint = review.authorFingerprint,
        description = review.description,
        sizeBytes = review.sizeBytes,
        permissions = review.permissions,
        hosts = review.networkHosts,
        allowsLocalNetwork = review.allowsLocalNetwork,
        registryName = review.registryName,
        registryHost = hostOfBase(review.registryBase),
        shareLink = shareLink(review.registryBase, review.code),
        iconBytes = review.icon,
    )

/** Whether opening [review] should show the page of the app that is already installed instead of asking to install it. */
fun isAlreadyInstalled(review: InstallReview): Boolean {
    val installed = review.installedVersion ?: return false
    return !isNewerVersion(review.version, installed)
}

/**
 * The page of an installed app. Access comes from what the phone stored when the app was installed (that is what it can use);
 * [described] adds the description, author and size when the registry answered, and is ignored if it belongs to another app.
 */
fun appPageOf(
    app: StoredApp,
    declaration: AppDeclaration?,
    described: InstallReview?,
    fingerprint: String,
): AppPageModel {
    val patterns = declaration?.networkPatterns.orEmpty()
    val allowsLocal = patterns.containsAll(LOCAL_NETWORK_PATTERNS)
    val extra = described?.takeIf { it.appId == app.id }
    return AppPageModel(
        appId = app.id,
        mode = PageMode.Installed,
        name = app.name,
        version = app.version,
        installedVersion = app.version,
        authorName = extra?.authorName,
        authorFingerprint = extra?.authorFingerprint ?: fingerprint,
        description = extra?.description,
        sizeBytes = extra?.sizeBytes,
        permissions = declaration?.permissions.orEmpty().toList(),
        hosts = patterns.filterNot { it in LOCAL_NETWORK_PATTERNS }.sorted(),
        allowsLocalNetwork = allowsLocal,
        registryName = extra?.registryName,
        registryHost = hostOfBase(app.registryBase),
        shareLink = if (app.source == AppSource.REGISTRY) shareLink(app.registryBase, app.code) else null,
        iconBytes = null,
    )
}
