package dev.kipkit.launcher.shortcut

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import dev.kipkit.launcher.storage.StoredApp
import java.io.File

internal const val ACTION_OPEN_APP = "dev.kipkit.launcher.OPEN_APP"
internal const val EXTRA_APP_ID = "dev.kipkit.launcher.APP_ID"

private const val ADAPTIVE_LAYER_PIXELS = 432
private const val ADAPTIVE_SAFE_PIXELS = 288
private const val UNINSTALLED_MESSAGE = "Uninstalled"
private const val EDGE_INSET_PIXELS = 4

fun shortcutId(appId: String): String = "app:$appId"

/** Home-screen shortcuts that open an installed app. */
class AppShortcuts(
    private val context: Context,
) {
    val isPinSupported: Boolean get() = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    /** Asks the launcher to pin a shortcut; the system shows its own confirmation. Returns `false` if it could not be asked. */
    fun requestPin(
        app: StoredApp,
        iconFile: File,
    ): Boolean {
        val intent =
            Intent(context, OpenMiniAppActivity::class.java)
                .setAction(ACTION_OPEN_APP)
                .putExtra(EXTRA_APP_ID, app.id)
        val shortcut =
            ShortcutInfoCompat
                .Builder(context, shortcutId(app.id))
                .setShortLabel(app.name)
                .setLongLabel(app.name)
                .setIcon(IconCompat.createWithAdaptiveBitmap(adaptiveIcon(iconFile)))
                .setIntent(intent)
                .build()
        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }

    /** Greys out the pinned shortcut of an uninstalled app and drops any dynamic one. */
    fun disable(appId: String) {
        val ids = listOf(shortcutId(appId))
        ShortcutManagerCompat.removeDynamicShortcuts(context, ids)
        ShortcutManagerCompat.disableShortcuts(context, ids, UNINSTALLED_MESSAGE)
    }
}

/** The icon in the 72 dp safe zone of a 108 dp adaptive layer, on the colour of its own edge so every mask looks full. */
private fun adaptiveIcon(iconFile: File): Bitmap {
    val layer = createBitmap(ADAPTIVE_LAYER_PIXELS, ADAPTIVE_LAYER_PIXELS)
    val icon = iconFile.takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.path) } ?: return layer.also { it.eraseColor(Color.LTGRAY) }
    val canvas = Canvas(layer)
    canvas.drawColor(edgeColor(icon))
    val offset = (ADAPTIVE_LAYER_PIXELS - ADAPTIVE_SAFE_PIXELS) / 2
    val target = Bitmap.createScaledBitmap(icon, ADAPTIVE_SAFE_PIXELS, ADAPTIVE_SAFE_PIXELS, true)
    canvas.drawBitmap(target, offset.toFloat(), offset.toFloat(), null)
    return layer
}

private fun edgeColor(icon: Bitmap): Int {
    val middleX = icon.width / 2
    val middleY = icon.height / 2
    val samples =
        listOf(
            icon.getPixel(middleX, EDGE_INSET_PIXELS.coerceAtMost(icon.height - 1)),
            icon.getPixel(middleX, (icon.height - 1 - EDGE_INSET_PIXELS).coerceAtLeast(0)),
            icon.getPixel(EDGE_INSET_PIXELS.coerceAtMost(icon.width - 1), middleY),
            icon.getPixel((icon.width - 1 - EDGE_INSET_PIXELS).coerceAtLeast(0), middleY),
        ).filter { Color.alpha(it) == 0xFF }
    if (samples.isEmpty()) return Color.WHITE
    return Color.rgb(
        samples.map(Color::red).average().toInt(),
        samples.map(Color::green).average().toInt(),
        samples.map(Color::blue).average().toInt(),
    )
}
