package dev.kipkit.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kipkit.launcher.storage.StoredApp
import java.io.File

private val ICON_SIZE = 64.dp
private val RING_SIZE = 76.dp
private const val SETTLE_START_SCALE = 0.6f

/** The ring around an icon while its app is being installed. */
sealed interface TileProgress {
    data class Determinate(
        val fraction: Float,
    ) : TileProgress

    data object Indeterminate : TileProgress
}

@Composable
private fun ProgressRing(progress: TileProgress) {
    when (progress) {
        TileProgress.Indeterminate -> CircularProgressIndicator(modifier = Modifier.size(RING_SIZE), strokeWidth = 3.dp)
        is TileProgress.Determinate -> {
            val fraction by animateFloatAsState(progress.fraction, label = "download progress")
            CircularProgressIndicator(progress = { fraction }, modifier = Modifier.size(RING_SIZE), strokeWidth = 3.dp)
        }
    }
}

@Composable
private fun TileLayout(
    name: String,
    modifier: Modifier,
    icon: @Composable () -> Unit,
    progress: TileProgress?,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(RING_SIZE)) {
            icon()
            if (progress != null) ProgressRing(progress)
        }
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** An app being installed that is not in the grid yet. */
@Composable
fun InstallingTile(
    name: String,
    iconBytes: ByteArray?,
    progress: TileProgress,
) {
    TileLayout(
        name = name,
        modifier = Modifier,
        icon = { IconImage(iconBytes, name.take(1), ICON_SIZE) },
        progress = progress,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(
    app: StoredApp,
    iconFile: File,
    progress: TileProgress?,
    isSettling: Boolean,
    onOpen: () -> Unit,
    onClearData: () -> Unit,
    onUninstall: () -> Unit,
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    val scale = remember { Animatable(if (isSettling) SETTLE_START_SCALE else 1f) }
    LaunchedEffect(Unit) { scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
    Box {
        TileLayout(
            name = app.name,
            modifier = Modifier.scale(scale.value).combinedClickable(onClick = onOpen, onLongClick = { isMenuOpen = true }),
            icon = { IconImage(iconFile, app.name.take(1), ICON_SIZE) },
            progress = progress,
        )
        DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
            MenuItem("Open", onDismiss = { isMenuOpen = false }, onClick = onOpen)
            MenuItem("Clear data", onDismiss = { isMenuOpen = false }, onClick = onClearData)
            MenuItem("Uninstall", onDismiss = { isMenuOpen = false }, onClick = onUninstall)
        }
    }
}

@Composable
private fun MenuItem(
    label: String,
    onDismiss: () -> Unit,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = {
            onDismiss()
            onClick()
        },
    )
}
