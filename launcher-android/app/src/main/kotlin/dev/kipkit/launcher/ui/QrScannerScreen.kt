package dev.kipkit.launcher.ui

import android.Manifest
import android.content.pm.PackageManager
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeCallback
import com.journeyapps.barcodescanner.BarcodeResult
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.DefaultDecoderFactory
import dev.kipkit.launcher.R

private val FRAME_SIDE = 260.dp
private val SCRIM = Color(0xB3000000)

/**
 * Embedded ZXing scanner: no Google Play Services. Asks for the camera only when this screen opens. The camera fills the screen,
 * dimmed around a square frame in the brand colours; the title and the close button sit on top.
 */
@Composable
fun QrScannerScreen(
    onResult: (String) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var hasCamera by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var wasDenied by remember { mutableStateOf(false) }
    val requestCamera =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            hasCamera = granted
            wasDenied = !granted
        }
    LaunchedEffect(Unit) { if (!hasCamera) requestCamera.launch(Manifest.permission.CAMERA) }
    if (hasCamera) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            Scanner(onResult)
            Viewfinder()
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                ScannerBar(onClose)
                Box(modifier = Modifier.weight(1f))
                Hint()
            }
        }
    } else {
        CameraDenied(wasDenied, onClose) { requestCamera.launch(Manifest.permission.CAMERA) }
    }
}

@Composable
private fun ScannerBar(onClose: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Space.xs, vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose, modifier = Modifier.size(Space.touch)) {
            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.scan_close), tint = Color.White)
        }
        Text(
            stringResource(R.string.scan_title),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.padding(horizontal = Space.s),
        )
    }
}

@Composable
private fun Hint() {
    Text(
        stringResource(R.string.scan_hint),
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White,
        textAlign = TextAlign.Center,
        modifier =
            Modifier
                .padding(horizontal = Space.l, vertical = Space.xl)
                .clip(RoundedCornerShape(Corners.control))
                .background(SCRIM)
                .padding(horizontal = Space.m, vertical = Space.s),
    )
}

/** The dimmed screen with a clear square in the middle, and the brand's blue corners and spark on it. */
@Composable
private fun Viewfinder() {
    val corner = kipkit.spark
    Canvas(modifier = Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val side = FRAME_SIDE.toPx().coerceAtMost(size.minDimension * 0.8f)
        val topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f - 24.dp.toPx())
        val radius = CornerRadius(Corners.card.toPx())
        drawRect(SCRIM)
        drawRoundRect(Color.Transparent, topLeft, Size(side, side), radius, blendMode = BlendMode.Clear)
        val arm = side * 0.2f
        val stroke = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
        val r = radius.x

        fun bracket(
            x: Float,
            y: Float,
            dx: Float,
            dy: Float,
        ) {
            val path =
                androidx.compose.ui.graphics.Path().apply {
                    moveTo(x + dx * (r + arm), y)
                    lineTo(x + dx * r, y)
                    quadraticTo(x, y, x, y + dy * r)
                    lineTo(x, y + dy * (r + arm))
                }
            drawPath(path, corner, style = stroke)
        }
        bracket(topLeft.x, topLeft.y, 1f, 1f)
        bracket(topLeft.x + side, topLeft.y, -1f, 1f)
        bracket(topLeft.x, topLeft.y + side, 1f, -1f)
        bracket(topLeft.x + side, topLeft.y + side, -1f, -1f)
    }
}

@Composable
private fun CameraDenied(
    wasDenied: Boolean,
    onClose: () -> Unit,
    onAsk: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(kipkit.background)
                .statusBarsPadding()
                .navigationBarsPadding(),
    ) {
        ScreenBar(title = stringResource(R.string.scan_title), onBack = onClose)
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.m, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TileMark(size = 96.dp)
            Text(
                stringResource(if (wasDenied) R.string.scan_denied else R.string.scan_waiting),
                style = MaterialTheme.typography.bodyLarge,
                color = kipkit.ink,
                textAlign = TextAlign.Center,
            )
            PrimaryButton(stringResource(R.string.scan_allow), onAsk)
        }
    }
}

@Composable
private fun Scanner(onResult: (String) -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val view =
        remember { mutableStateOf<DecoratedBarcodeView?>(null) }
    DisposableEffect(lifecycle, view.value) {
        val scanner = view.value
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> scanner?.resume()
                    Lifecycle.Event.ON_PAUSE -> scanner?.pause()
                    else -> Unit
                }
            }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) scanner?.resume()
        onDispose {
            lifecycle.removeObserver(observer)
            scanner?.pause()
        }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            DecoratedBarcodeView(context).also { scanner ->
                scanner.barcodeView.decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE))
                scanner.setStatusText("")
                scanner.viewFinder.visibility = View.GONE
                scanner.decodeSingle(
                    object : BarcodeCallback {
                        override fun barcodeResult(result: BarcodeResult) {
                            result.text?.let(onResult)
                        }
                    },
                )
                view.value = scanner
            }
        },
    )
}
