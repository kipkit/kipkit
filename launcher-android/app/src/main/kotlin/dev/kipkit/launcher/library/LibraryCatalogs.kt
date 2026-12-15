package dev.kipkit.launcher.library

import dev.kipkit.launcher.coreregistry.CatalogEntry
import dev.kipkit.launcher.coreregistry.RegistryClient
import dev.kipkit.launcher.coreregistry.RegistryErrorCode
import dev.kipkit.launcher.coreregistry.RegistryResult
import dev.kipkit.launcher.install.describeFailure
import dev.kipkit.launcher.storage.RemovedApp
import dev.kipkit.launcher.storage.StoredApp
import dev.kipkit.launcher.text.UiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

private const val MAX_CACHED_ICONS = 200

/** What one registry offers for browsing. */
sealed interface CatalogState {
    data object Loading : CatalogState

    data class Loaded(
        val name: String,
        val entries: List<CatalogEntry>,
    ) : CatalogState

    /** The registry publishes no `apps.json`: its apps install only by code, link or QR. */
    data class NoCatalog(
        val name: String,
    ) : CatalogState

    data class Failed(
        val message: UiText,
    ) : CatalogState
}

data class RegistryShelf(
    val base: String,
    val state: CatalogState,
)

/** Registries to browse: the default one first, then those installed and removed apps came from, each once. */
fun registriesToBrowse(
    defaultRegistry: String?,
    installed: List<StoredApp>,
    removed: List<RemovedApp>,
): List<String> = (listOfNotNull(defaultRegistry) + installed.mapNotNull { it.registryBase } + removed.map { it.registryBase }).distinct()

/** Reads registry catalogs and their icons off the main thread, with the same transport rules as installing. */
class LibraryCatalogs(
    private val clientFor: (developerMode: Boolean) -> RegistryClient,
    private val isDeveloperMode: () -> Boolean,
) {
    private val icons = ConcurrentHashMap<String, ByteArray>()

    suspend fun load(base: String): CatalogState =
        withContext(Dispatchers.IO) {
            val client = clientFor(isDeveloperMode())
            val name =
                when (val registry = client.fetchRegistry(base)) {
                    is RegistryResult.Success -> registry.value.name
                    is RegistryResult.Failure -> return@withContext CatalogState.Failed(describeFailure(registry.code.name))
                }
            when (val catalog = client.fetchCatalog(base)) {
                is RegistryResult.Success -> CatalogState.Loaded(name, catalog.value)
                is RegistryResult.Failure ->
                    if (catalog.code == RegistryErrorCode.E_REGISTRY_NOT_FOUND) {
                        CatalogState.NoCatalog(name)
                    } else {
                        CatalogState.Failed(describeFailure(catalog.code.name))
                    }
            }
        }

    /** `null` when the icon is missing or not a valid PNG; the list then shows the first letter. */
    suspend fun icon(
        base: String,
        entry: CatalogEntry,
    ): ByteArray? {
        val key = "$base/${entry.code}/${entry.version}"
        icons[key]?.let { return it }
        val bytes =
            withContext(Dispatchers.IO) {
                (clientFor(isDeveloperMode()).fetchIcon(base, entry.code, entry.iconUrl) as? RegistryResult.Success)?.value
            } ?: return null
        if (icons.size >= MAX_CACHED_ICONS) icons.clear()
        icons[key] = bytes
        return bytes
    }
}
