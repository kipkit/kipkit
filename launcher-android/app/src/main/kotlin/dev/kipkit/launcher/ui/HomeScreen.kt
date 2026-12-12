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
import androidx.compose.material3.Card
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.kipkit.launcher.install.InstallReview
import dev.kipkit.launcher.install.InstallState
import dev.kipkit.launcher.storage.StoredApp
import java.io.File

private val SKELETON_ICON = 56.dp

/** What the grid shows for an install in progress, if anything. */
private class InstallProgress(
    val appId: String,
    val name: String,
    val icon: ByteArray?,
    val ring: TileProgress,
)

private fun progressOf(state: InstallState): InstallProgress? =
    when (state) {
        is InstallState.Downloading -> installProgress(state.review, TileProgress.Determinate(state.progress))
        is InstallState.Verifying -> installProgress(state.review, TileProgress.Indeterminate)
        is InstallState.Installing -> installProgress(state.review, TileProgress.Indeterminate)
        else -> null
    }

private fun installProgress(
    review: InstallReview,
    ring: TileProgress,
): InstallProgress = InstallProgress(review.appId, review.name, review.icon, ring)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    apps: List<StoredApp>?,
    installState: InstallState,
    iconFileOf: (StoredApp) -> File,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onOpen: (StoredApp) -> Unit,
    onClearData: (StoredApp) -> Unit,
    onUninstall: (StoredApp) -> Unit,
) {
    val installing = progressOf(installState)
    val settlingId = installing?.appId
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("kipkit") },
                actions = { TextButton(onClick = onSettings) { Text("Settings") } },
            )
        },
        floatingActionButton = { ExtendedFloatingActionButton(onClick = onAdd, text = { Text("Add app") }, icon = {}) },
    ) { contentPadding ->
        val isEmpty = apps != null && apps.isEmpty() && installing == null && installState !is InstallState.Resolving
        Box(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
            if (isEmpty) {
                Text("No apps yet", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.align(Alignment.Center))
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(96.dp),
                contentPadding =
                    androidx.compose.foundation.layout
                        .PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (installState is InstallState.Resolving) {
                    item(span = { GridItemSpan(maxLineSpan) }) { ResolvingCard() }
                }
                val isNewApp = installing != null && apps.orEmpty().none { it.id == installing.appId }
                if (installing != null && isNewApp) {
                    item(key = "installing") { InstallingTile(installing.name, installing.icon, installing.ring) }
                }
                items(apps.orEmpty(), key = { it.id }) { app ->
                    AppTile(
                        app = app,
                        iconFile = iconFileOf(app),
                        progress = installing?.takeIf { it.appId == app.id }?.ring,
                        isSettling = app.id == settlingId,
                        onOpen = { onOpen(app) },
                        onClearData = { onClearData(app) },
                        onUninstall = { onUninstall(app) },
                    )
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
private fun SkeletonBlock(modifier: Modifier) {
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)))
}
