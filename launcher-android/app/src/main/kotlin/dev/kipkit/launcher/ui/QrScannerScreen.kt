package dev.kipkit.launcher.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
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

/** Embedded ZXing scanner: no Google Play Services. Asks for the camera only when this screen opens. */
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
    Scaffold { contentPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
            if (hasCamera) {
                Scanner(onResult)
            } else {
                CameraDenied(wasDenied) { requestCamera.launch(Manifest.permission.CAMERA) }
            }
            FilledTonalButton(onClick = onClose, modifier = Modifier.align(Alignment.TopStart).padding(8.dp)) { Text("Close") }
        }
    }
}

@Composable
private fun CameraDenied(
    wasDenied: Boolean,
    onAsk: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (wasDenied) "Camera access is needed to scan a QR code." else "Waiting for camera access.")
        Button(onClick = onAsk) { Text("Allow camera") }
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
