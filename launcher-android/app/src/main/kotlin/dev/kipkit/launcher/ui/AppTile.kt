package dev.kipkit.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kipkit.launcher.R
import dev.kipkit.launcher.storage.StoredApp
import java.io.File

private val ICON_SIZE = 64.dp
private val UPDATE_BADGE_SIZE = 14.dp
private val SPARK_BADGE_SIZE = 24.dp

/** The whole "installed" moment: the tile settles into place while a yellow spark shows and fades. */
private const val INSTALLED_MOMENT_MILLIS = 360
private const val START_SCALE = 0.78f
private val SETTLE = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1.25f)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(
    app: StoredApp,
    iconFile: File,
    canPin: Boolean,
    canShare: Boolean,
    /** A newer version that waits for consent, or `null`. */
    update: String?,
    /** Just installed: play the short "installed" moment. */
    isNew: Boolean,
    actions: HomeActions,
) {
    var isMenuOpen by remember { mutableStateOf(false) }
    val moment = rememberInstalledMoment(isNew, actions.onTileAnimationEnd)
    Box {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = Space.xs)
                    .graphicsLayer {
                        scaleX = moment.scale
                        scaleY = moment.scale
                    }.clip(MaterialTheme.shapes.medium)
                    .combinedClickable(onClick = { actions.onOpen(app) }, onLongClick = { isMenuOpen = true })
                    .heightIn(min = Space.touch)
                    .padding(vertical = Space.s),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(ICON_SIZE + 8.dp)) {
                IconImage(iconFile, app.name.take(1), ICON_SIZE)
                if (moment.spark > 0f) SparkBadge(moment.spark)
                if (update != null && !isNew) UpdateBadge()
            }
            Text(
                text = app.name,
                style = MaterialTheme.typography.labelMedium,
                color = kipkit.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Space.xs),
            )
        }
        DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
            MenuItem(stringResource(R.string.action_open), onDismiss = { isMenuOpen = false }) { actions.onOpen(app) }
            MenuItem(stringResource(R.string.menu_about), onDismiss = { isMenuOpen = false }) { actions.onInfo(app) }
            if (canShare) MenuItem(stringResource(R.string.action_share), onDismiss = { isMenuOpen = false }) { actions.onShare(app) }
            if (canShare) MenuItem(stringResource(R.string.menu_show_qr), onDismiss = { isMenuOpen = false }) { actions.onShowQr(app) }
            if (update !=
                null
            ) {
                MenuItem(stringResource(R.string.menu_update_to, update), onDismiss = { isMenuOpen = false }) { actions.onUpdate(app) }
            }
            if (canPin) {
                MenuItem(
                    stringResource(R.string.menu_add_to_home),
                    onDismiss = { isMenuOpen = false },
                ) { actions.onAddToHomeScreen(app) }
            }
            MenuItem(stringResource(R.string.menu_clear_data), onDismiss = { isMenuOpen = false }) { actions.onClearData(app) }
            MenuItem(stringResource(R.string.menu_uninstall), onDismiss = { isMenuOpen = false }) { actions.onUninstall(app) }
        }
    }
}

private class InstalledMoment(
    val scale: Float,
    /** 0 when the spark is hidden, else its opacity. */
    val spark: Float,
)

/** Plays once when [isNew] turns on, in [INSTALLED_MOMENT_MILLIS]; with the system *remove animations* setting there is none. */
@Composable
private fun rememberInstalledMoment(
    isNew: Boolean,
    onEnd: () -> Unit,
): InstalledMoment {
    val animationsEnabled = rememberAnimationsEnabled()
    val progress = remember { Animatable(1f) }
    LaunchedEffect(isNew) {
        if (!isNew) return@LaunchedEffect
        if (animationsEnabled) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(INSTALLED_MOMENT_MILLIS, easing = SETTLE))
        }
        onEnd()
    }
    val running = isNew && animationsEnabled && progress.value < 1f
    val scale = if (running) START_SCALE + (1f - START_SCALE) * progress.value else 1f
    val spark = if (running) (1f - progress.value * progress.value).coerceIn(0.15f, 1f) else 0f
    return InstalledMoment(scale, spark)
}

@Composable
private fun BoxScope.SparkBadge(alpha: Float) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .align(Alignment.TopEnd)
                .size(SPARK_BADGE_SIZE)
                .graphicsLayer { this.alpha = alpha }
                .clip(CircleShape)
                .background(kipkit.spark),
    ) {
        Icon(Icons.Default.Check, contentDescription = null, tint = Brand.ink, modifier = Modifier.size(16.dp))
    }
}

/** A dot on the icon: a newer version waits for the user to review it (long press, then Update). */
@Composable
private fun BoxScope.UpdateBadge() {
    Box(
        modifier =
            Modifier
                .align(Alignment.TopEnd)
                .size(UPDATE_BADGE_SIZE + 4.dp)
                .clip(CircleShape)
                .background(kipkit.background),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = Modifier.size(UPDATE_BADGE_SIZE).clip(CircleShape).background(kipkit.primary))
    }
}

@Composable
private fun MenuItem(
    label: String,
    onDismiss: () -> Unit,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
        modifier = Modifier.heightIn(min = Space.touch),
        onClick = {
            onDismiss()
            onClick()
        },
    )
}
