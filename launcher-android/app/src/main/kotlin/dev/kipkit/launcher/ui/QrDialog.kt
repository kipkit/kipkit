package dev.kipkit.launcher.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.QRCodeWriter
import dev.kipkit.launcher.R

private val QR_SIZE = 240.dp

/** What the QR dialog shows: the app's name and the link that installs it. */
data class QrRequest(
    val name: String,
    val link: String,
)

/** The install link of an app as a QR code, black on white, so another phone can scan it. */
@Composable
fun QrDialog(
    request: QrRequest,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val image = remember(request.link) { qrImage(request.link) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.qr_title, request.name)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.m),
            ) {
                Text(stringResource(R.string.qr_body), style = MaterialTheme.typography.bodyMedium)
                if (image != null) {
                    Image(
                        bitmap = image,
                        contentDescription = stringResource(R.string.qr_image_cd, request.name),
                        filterQuality = FilterQuality.None,
                        modifier =
                            Modifier
                                .size(QR_SIZE)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White)
                                .padding(8.dp),
                    )
                }
                Text(
                    request.link,
                    style = MaterialTheme.typography.bodySmall,
                    color = kipkit.muted,
                    textAlign = TextAlign.Center,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = onShare) { Text(stringResource(R.string.action_share)) } },
    )
}

/** One pixel per module; the dialog scales it up without smoothing so it stays sharp. `null` if the link does not fit. */
private fun qrImage(link: String): ImageBitmap? {
    val matrix =
        try {
            QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))
        } catch (_: WriterException) {
            return null
        }
    val width = matrix.width
    val height = matrix.height
    val pixels = IntArray(width * height) { i -> if (matrix[i % width, i / width]) BLACK else WHITE }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private const val BLACK = 0xFF000000.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()
