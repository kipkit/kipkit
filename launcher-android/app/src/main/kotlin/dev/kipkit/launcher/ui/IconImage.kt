package dev.kipkit.launcher.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_ICON_PIXELS = 256

private fun sampleSizeFor(
    width: Int,
    height: Int,
): Int {
    var sample = 1
    while (maxOf(width, height) / (sample * 2) >= MAX_ICON_PIXELS) sample *= 2
    return sample
}

/** Decodes untrusted PNG bytes at a bounded size so a huge image cannot exhaust memory. */
internal fun decodeIcon(bytes: ByteArray): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight) }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
}

@Composable
fun IconImage(
    bytes: ByteArray?,
    fallbackLetter: String,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val icon by produceState<ImageBitmap?>(initialValue = null, bytes) {
        value = bytes?.let { withContext(Dispatchers.Default) { decodeIcon(it) } }
    }
    IconBox(icon, fallbackLetter, size, modifier)
}

@Composable
fun IconImage(
    file: File,
    fallbackLetter: String,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val icon by produceState<ImageBitmap?>(initialValue = null, file) {
        value = withContext(Dispatchers.IO) { if (file.isFile) decodeIcon(file.readBytes()) else null }
    }
    IconBox(icon, fallbackLetter, size, modifier)
}

@Composable
internal fun IconBox(
    icon: ImageBitmap?,
    fallbackLetter: String,
    size: Dp,
    modifier: Modifier,
) {
    val shape = RoundedCornerShape(size / 4.5f)
    Box(
        modifier = modifier.size(size).clip(shape).background(kipkit.primaryTint),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Image(bitmap = icon, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        } else {
            Text(
                text = fallbackLetter.uppercase(),
                style = MaterialTheme.typography.headlineMedium,
                color = kipkit.onPrimaryTint,
            )
        }
    }
}
