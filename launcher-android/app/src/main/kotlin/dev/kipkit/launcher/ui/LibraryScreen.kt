package dev.kipkit.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kipkit.launcher.coreregistry.CatalogEntry
import dev.kipkit.launcher.library.CatalogState
import dev.kipkit.launcher.library.RegistryShelf
import dev.kipkit.launcher.library.StoreFilter
import dev.kipkit.launcher.library.StoreItem
import dev.kipkit.launcher.library.StoreSort
import dev.kipkit.launcher.library.filterStore
import dev.kipkit.launcher.library.newForYou
import dev.kipkit.launcher.library.storeItems
import dev.kipkit.launcher.storage.RemovedApp
import java.io.File
import java.net.URI

private val LIST_ICON = 56.dp
private val CARD_WIDTH = 164.dp

/** Everything the library screen can ask for. */
class LibraryActions(
    /** Opens the page of an app that is not on the phone yet, ready to install. */
    val onInstall: (base: String, code: String) -> Unit,
    /** Opens the page of an app that is on the phone. */
    val onOpenInstalled: (appId: String) -> Unit,
    val onForget: (appId: String) -> Unit,
    val onRetry: () -> Unit,
    val onBack: () -> Unit,
)

internal fun hostOf(base: String): String = runCatching { URI(base).host }.getOrNull() ?: base

private fun letterOf(name: String): String = name.take(1).uppercase()

/** "Find apps": a small store. Search, a row of apps that are new to the user, then every app with filters and a sort. */
@Composable
fun LibraryScreen(
    removed: List<RemovedApp>?,
    shelves: List<RegistryShelf>,
    installedIds: Set<String>,
    removedIcon: (String) -> File,
    catalogIcon: suspend (String, CatalogEntry) -> ByteArray?,
    actions: LibraryActions,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(StoreFilter.All) }
    var sort by rememberSaveable { mutableStateOf(StoreSort.AToZ) }
    val all = storeItems(shelves, installedIds)
    val shown = filterStore(all, query, filter, sort)
    val isBrowsing = query.isBlank() && filter == StoreFilter.All
    val newRow = if (isBrowsing) newForYou(all.sortedBy { it.entry.name.lowercase() }) else emptyList()
    val hasSeveralSources = shelves.count { it.state is CatalogState.Loaded } > 1
    val open: (StoreItem) -> Unit = { item ->
        if (item.isInstalled) actions.onOpenInstalled(item.entry.id) else actions.onInstall(item.base, item.entry.code)
    }
    Column(modifier = Modifier.fillMaxSize().background(kipkit.background).statusBarsPadding()) {
        ScreenBar(title = "Find apps", onBack = actions.onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                androidx.compose.foundation.layout
                    .PaddingValues(bottom = Space.xl),
        ) {
            item { SearchField(query, onChange = { query = it }) }
            item { Filters(filter, onSelect = { filter = it }) }
            if (newRow.isNotEmpty()) {
                item { SectionTitle("New for you") }
                item { NewRow(newRow, catalogIcon, open) }
            }
            if (!removed.isNullOrEmpty() && isBrowsing) {
                item { SectionTitle("Installed before") }
                items(removed, key = { "removed:${it.id}" }) { app -> RemovedRow(app, removedIcon(app.id), actions) }
            }
            if (all.isNotEmpty()) {
                item { AllAppsHeader(shown.size, sort, onSort = { sort = it }) }
                if (shown.isEmpty()) item { Note(if (query.isBlank()) "Nothing here yet." else "No app matches \"${query.trim()}\".") }
                items(shown, key = { "${it.base}:${it.entry.code}" }) { item ->
                    StoreRow(item, hasSeveralSources, catalogIcon) { open(item) }
                }
            }
            shelves.forEach { shelf -> shelfStatus(shelf, actions) }
            if (shelves.isEmpty() && removed.isNullOrEmpty()) {
                item {
                    Note(
                        "There is no list of apps to show yet. Ask whoever gave you Kipkit for a code, or choose where to find apps in Settings.",
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text("Search apps", color = kipkit.muted) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = kipkit.muted) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onChange("") }, modifier = Modifier.size(Space.touch)) {
                    Icon(Icons.Default.Clear, contentDescription = "Clear search", tint = kipkit.muted)
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(Corners.control),
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedContainerColor = kipkit.surface,
                unfocusedContainerColor = kipkit.surface,
                focusedBorderColor = kipkit.primary,
                unfocusedBorderColor = kipkit.line,
                focusedTextColor = kipkit.ink,
                unfocusedTextColor = kipkit.ink,
                cursorColor = kipkit.primary,
            ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.m).heightIn(min = Space.button),
    )
}

@Composable
private fun Filters(
    filter: StoreFilter,
    onSelect: (StoreFilter) -> Unit,
) {
    LazyRow(
        contentPadding =
            androidx.compose.foundation.layout
                .PaddingValues(horizontal = Space.m, vertical = Space.s),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        item { FilterPill("All", filter == StoreFilter.All, { onSelect(StoreFilter.All) }) }
        item { FilterPill("Not installed", filter == StoreFilter.NotInstalled, { onSelect(StoreFilter.NotInstalled) }) }
        item { FilterPill("Installed", filter == StoreFilter.Installed, { onSelect(StoreFilter.Installed) }) }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = kipkit.ink,
        modifier = Modifier.padding(start = Space.m, end = Space.m, top = Space.m, bottom = Space.s),
    )
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = kipkit.muted,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.l),
    )
}

@Composable
private fun AllAppsHeader(
    count: Int,
    sort: StoreSort,
    onSort: (StoreSort) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = Space.m, end = Space.xs, top = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("All apps ($count)", style = MaterialTheme.typography.titleMedium, color = kipkit.ink, modifier = Modifier.weight(1f))
        Box {
            QuietButton(if (sort == StoreSort.AToZ) "Sort: A to Z" else "Sort: Z to A", onClick = { isOpen = true })
            DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
                DropdownMenuItem(text = { Text("A to Z") }, onClick = {
                    onSort(StoreSort.AToZ)
                    isOpen = false
                })
                DropdownMenuItem(text = { Text("Z to A") }, onClick = {
                    onSort(StoreSort.ZToA)
                    isOpen = false
                })
            }
        }
    }
}

@Composable
private fun NewRow(
    items: List<StoreItem>,
    catalogIcon: suspend (String, CatalogEntry) -> ByteArray?,
    onOpen: (StoreItem) -> Unit,
) {
    LazyRow(
        contentPadding =
            androidx.compose.foundation.layout
                .PaddingValues(horizontal = Space.m),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        items(items, key = { "new:${it.base}:${it.entry.code}" }) { item ->
            val icon by produceState<ByteArray?>(null, item.base, item.entry) { value = catalogIcon(item.base, item.entry) }
            Column(
                modifier =
                    Modifier
                        .width(CARD_WIDTH)
                        .clip(RoundedCornerShape(Corners.card))
                        .background(kipkit.surface)
                        .clickable { onOpen(item) }
                        .padding(Space.m),
                verticalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                IconImage(icon, letterOf(item.entry.name), 56.dp)
                Text(
                    item.entry.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = kipkit.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    item.entry.description ?: "Version ${item.entry.version}",
                    style = MaterialTheme.typography.bodySmall,
                    color = kipkit.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun StoreRow(
    item: StoreItem,
    showSource: Boolean,
    catalogIcon: suspend (String, CatalogEntry) -> ByteArray?,
    onClick: () -> Unit,
) {
    val icon by produceState<ByteArray?>(null, item.base, item.entry) { value = catalogIcon(item.base, item.entry) }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(
                    onClick = onClick,
                ).heightIn(min = 72.dp)
                .padding(horizontal = Space.m, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        IconImage(icon, letterOf(item.entry.name), LIST_ICON)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                item.entry.name,
                style = MaterialTheme.typography.titleSmall,
                color = kipkit.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            item.entry.description?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = kipkit.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (showSource) {
                Text(
                    "From ${hostOf(item.base)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = kipkit.muted,
                    maxLines = 1,
                )
            }
        }
        if (item.isInstalled) {
            SecondaryButton("Open", onClick)
        } else {
            PrimaryButton("Install", onClick)
        }
    }
}

@Composable
private fun RemovedRow(
    app: RemovedApp,
    icon: File,
    actions: LibraryActions,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = Space.m, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        IconImage(icon, letterOf(app.name), LIST_ICON)
        Column(modifier = Modifier.weight(1f)) {
            Text(app.name, style = MaterialTheme.typography.titleSmall, color = kipkit.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("From ${hostOf(app.registryBase)}", style = MaterialTheme.typography.bodySmall, color = kipkit.muted, maxLines = 1)
        }
        QuietButton("Forget", { actions.onForget(app.id) })
        PrimaryButton("Install", { actions.onInstall(app.registryBase, app.code) })
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.shelfStatus(
    shelf: RegistryShelf,
    actions: LibraryActions,
) {
    when (val state = shelf.state) {
        CatalogState.Loading ->
            item(key = "loading:${shelf.base}") {
                Box(modifier = Modifier.fillMaxWidth().padding(Space.l), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = kipkit.primary)
                }
            }
        is CatalogState.Failed ->
            item(key = "failed:${shelf.base}") {
                Column(modifier = Modifier.fillMaxWidth().padding(Space.m), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Could not load apps from ${hostOf(shelf.base)}. ${state.message}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = kipkit.muted,
                        textAlign = TextAlign.Center,
                    )
                    QuietButton("Try again", actions.onRetry)
                }
            }
        is CatalogState.NoCatalog ->
            item(key = "nocatalog:${shelf.base}") {
                Text(
                    "${hostOf(shelf.base)} does not show a list. Its apps come with a code, a link or a QR code.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = kipkit.muted,
                    modifier = Modifier.padding(Space.m),
                )
            }
        is CatalogState.Loaded -> Unit
    }
}

/** A row of the sample apps, used by the introduction. */
@Composable
internal fun CatalogRow(
    base: String,
    entry: CatalogEntry,
    isInstalled: Boolean,
    catalogIcon: suspend (String, CatalogEntry) -> ByteArray?,
    actions: LibraryActions,
) {
    StoreRow(StoreItem(base, "", entry, isInstalled), showSource = false, catalogIcon) {
        if (isInstalled) actions.onOpenInstalled(entry.id) else actions.onInstall(base, entry.code)
    }
}
