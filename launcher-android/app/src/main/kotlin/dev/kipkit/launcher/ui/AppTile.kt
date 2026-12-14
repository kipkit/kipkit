package dev.kipkit.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.kipkit.launcher.install.GridEntry
import dev.kipkit.launcher.install.InstallTile
import dev.kipkit.launcher.install.TilePhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val ICON_SIZE = 64.dp
private val TILE_SIZE = 76.dp
private val CANCEL_BADGE_SIZE = 22.dp
private val CANCEL_CROSS_SIZE = 9.dp
private val UPDATE_BADGE_SIZE = 14.dp
private const val CROSS_STROKE_PX = 3f
private const val UNFILLED_SCRIM_ALPHA = 0.7f
private const val FILL_SMOOTHING_MILLIS = 300
private const val SHIMMER_MILLIS = 1400
private const val SHIMMER_ALPHA = 0.35f
private const val POP_PEAK_SCALE = 1.15f
private const val POP_RISE_MILLIS = 90
private const val SHAKE_STEP_MILLIS = 55
private const val FADE_OUT_MILLIS = 150
private val SHAKE_OFFSETS_DP = listOf(-9f, 9f, -7f, 7f, -3f, 0f)
private val GREYSCALE = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

private val InstallTile?.isGrey get() =
    this != null &&
        (phase == TilePhase.Downloading || phase == TilePhase.Working || phase == TilePhase.Failed)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(
    entry: GridEntry,
    iconFile: File?,
    canPin: Boolean,
    /** A newer version that waits for consent, or `null`. */
    update: String?,
    actions: HomeActions,
) {
    val tile = entry.tile
    val app = entry.app
    var isMenuOpen by remember { mutableStateOf(false) }
    val motion = rememberTileMotion(tile, actions.onTileAnimationEnd)
    val openable = app?.takeIf { !tile.isGrey }
    val onClick: () -> Unit =
        when {
            openable != null -> {
                { actions.onOpen(openable) }
            }
            tile?.phase == TilePhase.Downloading -> actions.onCancelInstall
            else -> {
                {}
            }
        }
    Box {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .graphicsLayer {
                        scaleX = motion.scale
                        scaleY = motion.scale
                        translationX = motion.shake.dp.toPx()
                        alpha = motion.alpha
                    }.combinedClickable(onClick = onClick, onLongClick = { if (openable != null) isMenuOpen = true }),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(TILE_SIZE)) {
                TileIcon(entry, iconFile)
                if (tile?.phase == TilePhase.Downloading) CancelBadge()
                if (update != null && tile == null) UpdateBadge()
            }
            Text(
                text = entry.name,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (app != null) {
            DropdownMenu(expanded = isMenuOpen, onDismissRequest = { isMenuOpen = false }) {
                MenuItem("Open", onDismiss = { isMenuOpen = false }) { actions.onOpen(app) }
                if (update != null) MenuItem("Update to $update", onDismiss = { isMenuOpen = false }) { actions.onUpdate(app) }
                if (canPin) MenuItem("Add to home screen", onDismiss = { isMenuOpen = false }) { actions.onAddToHomeScreen(app) }
                MenuItem("Clear data", onDismiss = { isMenuOpen = false }) { actions.onClearData(app) }
                MenuItem("Uninstall", onDismiss = { isMenuOpen = false }) { actions.onUninstall(app) }
            }
        }
    }
}

/** What the tile animations currently apply to its layer. */
private class TileMotion(
    val scale: Float,
    val shake: Float,
    val alpha: Float,
)

/** Pop when the install is done, shake and fade when it failed; both end with [onEnd]. No motion when animations are off. */
@Composable
private fun rememberTileMotion(
    tile: InstallTile?,
    onEnd: () -> Unit,
): TileMotion {
    val animationsEnabled = rememberAnimationsEnabled()
    val scale = remember { Animatable(1f) }
    val shake = remember { Animatable(0f) }
    val alpha = remember { Animatable(1f) }
    val phase = tile?.phase
    LaunchedEffect(phase) {
        when {
            phase != TilePhase.Done && phase != TilePhase.Failed -> Unit
            !animationsEnabled -> onEnd()
            phase == TilePhase.Done -> {
                scale.animateTo(POP_PEAK_SCALE, tween(POP_RISE_MILLIS))
                scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
                onEnd()
            }
            else -> {
                SHAKE_OFFSETS_DP.forEach { shake.animateTo(it, tween(SHAKE_STEP_MILLIS)) }
                alpha.animateTo(0f, tween(FADE_OUT_MILLIS))
                onEnd()
            }
        }
    }
    return TileMotion(scale.value, shake.value, alpha.value)
}

@Composable
private fun TileIcon(
    entry: GridEntry,
    iconFile: File?,
) {
    val tile = entry.tile
    val bitmap = rememberIcon(tile?.icon, iconFile)
    val shape = RoundedCornerShape(ICON_SIZE / 4)
    Box(modifier = Modifier.size(ICON_SIZE).clip(shape)) {
        val greyscale = if (tile.isGrey) Modifier.graphicsLayer { colorFilter = GREYSCALE } else Modifier
        IconBox(bitmap, entry.name.take(1), ICON_SIZE, greyscale)
        when (tile?.phase) {
            TilePhase.Downloading -> Unfilled(tile.fraction)
            TilePhase.Working -> if (rememberAnimationsEnabled()) Shimmer()
            else -> Unit
        }
    }
}

/** Decodes from [bytes] (the registry icon) or [file] (the stored one); keeps showing the last icon while the other loads. */
@Composable
private fun rememberIcon(
    bytes: ByteArray?,
    file: File?,
): ImageBitmap? =
    produceState<ImageBitmap?>(initialValue = null, bytes, file) {
        val decoded =
            withContext(Dispatchers.IO) {
                bytes?.let(::decodeIcon) ?: file?.takeIf { it.isFile }?.let { decodeIcon(it.readBytes()) }
            }
        if (decoded != null) value = decoded
    }.value

/** Veils the part of the grey icon the download has not reached yet; the veil sinks as bytes arrive. */
@Composable
private fun Unfilled(fraction: Float) {
    val filled by animateFloatAsState(fraction, tween(FILL_SMOOTHING_MILLIS, easing = LinearEasing), label = "download fill")
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(1f - filled)
                    .align(Alignment.TopStart)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = UNFILLED_SCRIM_ALPHA)),
        )
    }
}

@Composable
private fun Shimmer() {
    val sweep by rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(tween(SHIMMER_MILLIS, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmer sweep",
    )
    Box(
        modifier =
            Modifier.fillMaxSize().drawBehind {
                val centre = size.width * sweep
                val band = size.width * 0.5f
                drawRect(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = SHIMMER_ALPHA), Color.Transparent),
                        startX = centre - band,
                        endX = centre + band,
                    ),
                    topLeft = Offset.Zero,
                )
            },
    )
}

@Composable
private fun BoxScope.CancelBadge() {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .align(Alignment.TopEnd)
                .size(CANCEL_BADGE_SIZE)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.inverseSurface),
    ) {
        val stroke = MaterialTheme.colorScheme.inverseOnSurface
        Canvas(Modifier.size(CANCEL_CROSS_SIZE)) {
            drawLine(stroke, Offset.Zero, Offset(size.width, size.height), strokeWidth = CROSS_STROKE_PX)
            drawLine(stroke, Offset(size.width, 0f), Offset(0f, size.height), strokeWidth = CROSS_STROKE_PX)
        }
    }
}

/** A dot on the icon: a newer version waits for the user to review it (long press → Update). */
@Composable
private fun BoxScope.UpdateBadge() {
    Box(
        modifier =
            Modifier
                .align(Alignment.TopEnd)
                .size(UPDATE_BADGE_SIZE)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
    )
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
