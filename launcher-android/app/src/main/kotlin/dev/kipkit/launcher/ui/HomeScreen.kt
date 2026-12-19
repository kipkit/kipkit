package dev.kipkit.launcher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kipkit.launcher.R
import dev.kipkit.launcher.corepackage.isNewerVersion
import dev.kipkit.launcher.selfupdate.LauncherUpdateState
import dev.kipkit.launcher.storage.StoredApp
import java.io.File

/** Everything the home screen can ask for. */
class HomeActions(
    val onAdd: () -> Unit,
    val onSettings: () -> Unit,
    val onLibrary: () -> Unit,
    val onOpen: (StoredApp) -> Unit,
    val onInfo: (StoredApp) -> Unit,
    val onShare: (StoredApp) -> Unit,
    val onShowQr: (StoredApp) -> Unit,
    val onAddToHomeScreen: (StoredApp) -> Unit,
    val onClearData: (StoredApp) -> Unit,
    val onUninstall: (StoredApp) -> Unit,
    val onUpdate: (StoredApp) -> Unit,
    val onTileAnimationEnd: () -> Unit,
    val onInstallLauncherUpdate: () -> Unit,
    val onDismissLauncherNotice: () -> Unit,
)

@Composable
fun HomeScreen(
    apps: List<StoredApp>?,
    /** App id to a newer version that waits for consent. */
    updates: Map<String, String>,
    launcherUpdate: LauncherUpdateState?,
    /** The app that was just installed, whose tile shows the short "installed" moment. */
    justInstalled: String?,
    iconFileOf: (StoredApp) -> File,
    canPin: Boolean,
    canShare: (StoredApp) -> Boolean,
    snackbarHostState: SnackbarHostState,
    actions: HomeActions,
) {
    Box(modifier = Modifier.fillMaxSize().background(kipkit.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopBar(actions)
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (apps != null && apps.isEmpty()) EmptyHome(launcherUpdate, actions)
                if (!apps.isNullOrEmpty()) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(96.dp),
                        contentPadding = PaddingValues(horizontal = Space.m, vertical = Space.s),
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (launcherUpdate != null && launcherUpdate !is LauncherUpdateState.Failed) {
                            item(span = { GridItemSpan(maxLineSpan) }) { LauncherUpdateCard(launcherUpdate, actions) }
                        }
                        items(apps, key = { it.id }) { app ->
                            val update = updates[app.id]?.takeIf { isNewerVersion(it, app.version) }
                            AppTile(app, iconFileOf(app), canPin, canShare(app), update, isNew = app.id == justInstalled, actions)
                        }
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                stringResource(R.string.home_hint_long_press),
                                style = MaterialTheme.typography.bodySmall,
                                color = kipkit.muted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(vertical = Space.l),
                            )
                        }
                    }
                }
                SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
            }
            BottomActions(actions)
        }
    }
}

@Composable
private fun TopBar(actions: HomeActions) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = Space.l, end = Space.xs)
                .padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("kipkit", style = MaterialTheme.typography.displaySmall, color = kipkit.ink, modifier = Modifier.weight(1f))
        IconButton(onClick = actions.onSettings, modifier = Modifier.size(Space.touch)) {
            Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.home_settings), tint = kipkit.ink)
        }
    }
}

@Composable
private fun BottomActions(actions: HomeActions) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(kipkit.background)
                .navigationBarsPadding()
                .padding(horizontal = Space.m, vertical = Space.m),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        SecondaryButton(stringResource(R.string.home_find_apps), actions.onLibrary, Modifier.weight(1f), icon = Icons.Default.Search)
        PrimaryButton(stringResource(R.string.home_add_with_code), actions.onAdd, Modifier.weight(1.3f), icon = Icons.Default.Add)
    }
}

@Composable
private fun EmptyHome(
    launcherUpdate: LauncherUpdateState?,
    actions: HomeActions,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = Space.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (launcherUpdate != null && launcherUpdate !is LauncherUpdateState.Failed) {
            LauncherUpdateCard(launcherUpdate, actions)
            Box(Modifier.size(Space.l))
        }
        TileMark(size = 120.dp)
        Text(
            stringResource(R.string.home_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            color = kipkit.ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Space.l),
        )
        Text(
            stringResource(R.string.home_empty_body),
            style = MaterialTheme.typography.bodyLarge,
            color = kipkit.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Space.s),
        )
    }
}

/**
 * Kipkit's mark in miniature: a block of tiles with one pulled out in the spark colour. The same idea as the app icon,
 * and the one flourish of the launcher: used for empty states and the introduction.
 */
@Composable
fun TileMark(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val tile = kipkit.primaryTint
    val lifted = kipkit.primary
    val spark = kipkit.spark
    Canvas(modifier = modifier.size(size)) {
        val unit = this.size.minDimension / 5f
        val gap = unit * 0.28f
        val side = unit * 2f - gap / 2
        val radius = CornerRadius(side * 0.26f)

        fun tileAt(
            column: Int,
            row: Int,
            colour: Color,
            lift: Offset = Offset.Zero,
        ) = drawRoundRect(
            colour,
            topLeft = Offset(unit * 0.5f + column * (side + gap), unit * 0.5f + row * (side + gap)) + lift,
            size = Size(side, side),
            cornerRadius = radius,
        )
        tileAt(0, 0, tile)
        tileAt(1, 0, tile)
        tileAt(0, 1, tile)
        tileAt(1, 1, lifted, Offset(unit * 0.55f, -unit * 0.55f))
        drawCircle(spark, radius = unit * 0.34f, center = Offset(unit * 0.5f + side * 2 + gap + unit * 0.2f, unit * 0.5f - unit * 0.05f))
    }
}

@Composable
private fun LauncherUpdateCard(
    update: LauncherUpdateState,
    actions: HomeActions,
) {
    Card(modifier = Modifier.fillMaxWidth().padding(bottom = Space.s)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = Space.m, end = Space.s, top = Space.s, bottom = Space.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            when (update) {
                is LauncherUpdateState.Ready -> {
                    Text(stringResource(R.string.launcher_update_ready, update.version), color = kipkit.ink, modifier = Modifier.weight(1f))
                    PrimaryButton(stringResource(R.string.action_update), actions.onInstallLauncherUpdate)
                }
                is LauncherUpdateState.Installing ->
                    Text(
                        stringResource(R.string.launcher_update_installing, update.version),
                        color = kipkit.ink,
                        modifier = Modifier.padding(vertical = Space.m),
                    )
                is LauncherUpdateState.Updated -> {
                    Text(stringResource(R.string.launcher_update_done, update.version), color = kipkit.ink, modifier = Modifier.weight(1f))
                    QuietButton(stringResource(R.string.action_ok), actions.onDismissLauncherNotice)
                }
                is LauncherUpdateState.Failed -> Unit
            }
        }
    }
}
