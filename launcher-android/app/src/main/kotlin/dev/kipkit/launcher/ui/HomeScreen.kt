package dev.kipkit.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kipkit.launcher.corepackage.isNewerVersion
import dev.kipkit.launcher.install.InstallTile
import dev.kipkit.launcher.install.gridEntries
import dev.kipkit.launcher.selfupdate.LauncherUpdateState
import dev.kipkit.launcher.storage.StoredApp
import java.io.File

private val SKELETON_ICON = 56.dp

/** Everything the home screen can ask for. */
class HomeActions(
    val onAdd: () -> Unit,
    val onSettings: () -> Unit,
    val onLibrary: () -> Unit,
    val onOpen: (StoredApp) -> Unit,
    val onAddToHomeScreen: (StoredApp) -> Unit,
    val onClearData: (StoredApp) -> Unit,
    val onUninstall: (StoredApp) -> Unit,
    val onUpdate: (StoredApp) -> Unit,
    val onCancelInstall: () -> Unit,
    val onTileAnimationEnd: () -> Unit,
    val onInstallLauncherUpdate: () -> Unit,
    val onDismissLauncherNotice: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    apps: List<StoredApp>?,
    /** App id to a newer version that waits for consent. */
    updates: Map<String, String>,
    launcherUpdate: LauncherUpdateState?,
    installTile: InstallTile?,
    isResolving: Boolean,
    iconFileOf: (StoredApp) -> File,
    canPin: Boolean,
    snackbarHostState: SnackbarHostState,
    actions: HomeActions,
) {
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("kipkit") },
                navigationIcon = { TextButton(onClick = actions.onLibrary) { Text("Library") } },
                actions = { TextButton(onClick = actions.onSettings) { Text("Settings") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = actions.onAdd, text = { Text("Add app") }, icon = {}) },
    ) { contentPadding ->
        val entries = gridEntries(apps.orEmpty(), installTile)
        Box(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
            if (apps != null && entries.isEmpty() && !isResolving) {
                Text("No apps yet", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.align(Alignment.Center))
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(96.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (launcherUpdate != null && launcherUpdate !is LauncherUpdateState.Failed) {
                    item(span = { GridItemSpan(maxLineSpan) }) { LauncherUpdateCard(launcherUpdate, actions) }
                }
                if (isResolving) {
                    item(span = { GridItemSpan(maxLineSpan) }) { ResolvingCard() }
                }
                items(entries, key = { it.appId }) { entry ->
                    val update = entry.app?.let { app -> updates[app.id]?.takeIf { isNewerVersion(it, app.version) } }
                    AppTile(entry, entry.app?.let(iconFileOf), canPin, update, actions)
                }
            }
        }
    }
}

@Composable
private fun ResolvingCard() {
    Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            SkeletonBlock(Modifier.size(SKELETON_ICON))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                SkeletonBlock(Modifier.fillMaxWidth(0.5f).height(16.dp))
                SkeletonBlock(Modifier.fillMaxWidth(0.8f).height(12.dp))
            }
        }
    }
}

@Composable
private fun LauncherUpdateCard(
    update: LauncherUpdateState,
    actions: HomeActions,
) {
    Card(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (update) {
                is LauncherUpdateState.Ready -> {
                    Text("Kipkit ${update.version} is ready", modifier = Modifier.weight(1f))
                    Button(onClick = actions.onInstallLauncherUpdate) { Text("Install") }
                }
                is LauncherUpdateState.Installing ->
                    Text("Installing Kipkit ${update.version}…", modifier = Modifier.padding(vertical = 12.dp))
                is LauncherUpdateState.Updated -> {
                    Text("Kipkit was updated to ${update.version}", modifier = Modifier.weight(1f))
                    TextButton(onClick = actions.onDismissLauncherNotice) { Text("OK") }
                }
                is LauncherUpdateState.Failed -> Unit
            }
        }
    }
}

@Composable
private fun SkeletonBlock(modifier: Modifier) {
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)))
}
