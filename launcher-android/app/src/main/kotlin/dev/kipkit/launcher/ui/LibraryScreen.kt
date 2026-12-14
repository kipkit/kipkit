package dev.kipkit.launcher.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kipkit.launcher.coreregistry.CatalogEntry
import dev.kipkit.launcher.library.CatalogState
import dev.kipkit.launcher.library.RegistryShelf
import dev.kipkit.launcher.storage.RemovedApp
import java.io.File
import java.net.URI

private val LIST_ICON = 40.dp

/** Everything the library screen can ask for. */
class LibraryActions(
    val onInstall: (base: String, code: String) -> Unit,
    val onForget: (appId: String) -> Unit,
    val onRetry: () -> Unit,
    val onBack: () -> Unit,
)

private fun hostOf(base: String): String = runCatching { URI(base).host }.getOrNull() ?: base

private fun letterOf(name: String): String = name.take(1).uppercase()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    removed: List<RemovedApp>?,
    shelves: List<RegistryShelf>,
    installedIds: Set<String>,
    removedIcon: (String) -> File,
    catalogIcon: suspend (String, CatalogEntry) -> ByteArray?,
    actions: LibraryActions,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Library") },
                navigationIcon = { TextButton(onClick = actions.onBack) { Text("Back") } },
            )
        },
    ) { contentPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
            if (removed != null && removed.isEmpty() && shelves.isEmpty()) {
                Text(
                    "Apps you remove stay here, ready to install again. Set a default registry in Settings to see its apps.",
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )
            }
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                if (!removed.isNullOrEmpty()) removedSection(removed, removedIcon, actions)
                shelves.forEach { shelf -> shelfSection(shelf, installedIds, catalogIcon, actions) }
            }
        }
    }
}

private fun LazyListScope.sectionHeader(
    title: String,
    subtitle: String?,
) {
    item {
        ListItem(
            headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
            supportingContent = subtitle?.let { { Text(it) } },
        )
    }
}

private fun LazyListScope.removedSection(
    removed: List<RemovedApp>,
    removedIcon: (String) -> File,
    actions: LibraryActions,
) {
    sectionHeader("Removed from this phone", null)
    items(removed, key = { "removed:${it.id}" }) { app ->
        ListItem(
            leadingContent = { IconImage(removedIcon(app.id), letterOf(app.name), LIST_ICON) },
            headlineContent = { Text(app.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = { Text("From ${hostOf(app.registryBase)}") },
            trailingContent = {
                Row {
                    TextButton(onClick = { actions.onForget(app.id) }) { Text("Forget") }
                    FilledTonalButton(onClick = { actions.onInstall(app.registryBase, app.code) }) { Text("Install") }
                }
            },
        )
    }
}

private fun LazyListScope.shelfSection(
    shelf: RegistryShelf,
    installedIds: Set<String>,
    catalogIcon: suspend (String, CatalogEntry) -> ByteArray?,
    actions: LibraryActions,
) {
    val host = hostOf(shelf.base)
    when (val state = shelf.state) {
        CatalogState.Loading -> {
            sectionHeader(host, null)
            item(key = "loading:${shelf.base}") {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        }
        is CatalogState.Failed -> {
            sectionHeader(host, state.message)
            item(
                key = "retry:${shelf.base}",
            ) { TextButton(onClick = actions.onRetry, modifier = Modifier.padding(start = 8.dp)) { Text("Try again") } }
        }
        is CatalogState.NoCatalog -> sectionHeader(state.name, "$host does not list its apps. They install by code, link or QR.")
        is CatalogState.Loaded -> {
            sectionHeader(state.name, if (state.entries.isEmpty()) "$host lists no apps yet." else host)
            items(state.entries, key = { "${shelf.base}:${it.code}" }) { entry ->
                CatalogRow(shelf.base, entry, entry.id in installedIds, catalogIcon, actions)
            }
        }
    }
}

@Composable
internal fun CatalogRow(
    base: String,
    entry: CatalogEntry,
    isInstalled: Boolean,
    catalogIcon: suspend (String, CatalogEntry) -> ByteArray?,
    actions: LibraryActions,
) {
    val icon by produceState<ByteArray?>(initialValue = null, base, entry) { value = catalogIcon(base, entry) }
    ListItem(
        leadingContent = { IconImage(icon, letterOf(entry.name), LIST_ICON) },
        headlineContent = { Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = entry.description?.let { { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
        trailingContent = {
            if (isInstalled) {
                Text("Installed", style = MaterialTheme.typography.labelLarge)
            } else {
                FilledTonalButton(onClick = { actions.onInstall(base, entry.code) }) { Text("Install") }
            }
        },
    )
}
