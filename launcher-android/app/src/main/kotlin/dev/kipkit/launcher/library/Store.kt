package dev.kipkit.launcher.library

import dev.kipkit.launcher.coreregistry.CatalogEntry

/** One app of the store list: a catalog entry with where it comes from and whether it is on this phone. */
data class StoreItem(
    val base: String,
    val registryName: String,
    val entry: CatalogEntry,
    val isInstalled: Boolean,
)

enum class StoreFilter {
    All,
    NotInstalled,
    Installed,
}

enum class StoreSort {
    AToZ,
    ZToA,
}

/** The "New for you" row is only worth a row when the list is long enough that it is not the whole list. */
const val NEW_ROW_MIN_APPS = 5
const val NEW_ROW_MAX_APPS = 6

fun storeItems(
    shelves: List<RegistryShelf>,
    installedIds: Set<String>,
): List<StoreItem> =
    shelves
        .flatMap { shelf ->
            val loaded = shelf.state as? CatalogState.Loaded ?: return@flatMap emptyList()
            loaded.entries.map { StoreItem(shelf.base, loaded.name, it, it.id in installedIds) }
        }.distinctBy { it.entry.id }

/** Search by name or description, then filter, then sort. A blank [query] keeps everything. */
fun filterStore(
    items: List<StoreItem>,
    query: String,
    filter: StoreFilter,
    sort: StoreSort,
): List<StoreItem> {
    val words =
        query
            .trim()
            .lowercase()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
    val matching =
        items.filter { item ->
            val haystack = (item.entry.name + " " + item.entry.description.orEmpty()).lowercase()
            words.all { it in haystack } &&
                when (filter) {
                    StoreFilter.All -> true
                    StoreFilter.NotInstalled -> !item.isInstalled
                    StoreFilter.Installed -> item.isInstalled
                }
        }
    val byName = matching.sortedBy { it.entry.name.lowercase() }
    return if (sort == StoreSort.ZToA) byName.reversed() else byName
}

/** Apps the user does not have yet, in the registry's own order, for the "New for you" row; empty when the list is short. */
fun newForYou(items: List<StoreItem>): List<StoreItem> =
    if (items.size < NEW_ROW_MIN_APPS) emptyList() else items.filterNot { it.isInstalled }.take(NEW_ROW_MAX_APPS)
