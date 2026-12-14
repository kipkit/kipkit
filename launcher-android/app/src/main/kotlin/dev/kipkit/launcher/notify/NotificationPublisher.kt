package dev.kipkit.launcher.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.kipkit.launcher.R
import dev.kipkit.launcher.runtime.MiniAppActivity
import dev.kipkit.launcher.storage.AppRepository
import dev.kipkit.launcher.storage.StoredApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val LARGE_ICON_PIXELS = 192
private const val OPEN_SCHEME = "kipkit-open"

/** One channel per app, named after it, so the user can mute an app from system settings. */
internal fun channelId(appId: String): String = "app:$appId"

/**
 * Builds and shows notifications as docs/specs/launcher-android.md#notifications-and-tasks says: the app's text as plain text,
 * the launcher's small icon, the app's icon and its **name as sub-text**, so a notification cannot pass itself off as another app.
 */
internal class NotificationPublisher(
    private val context: Context,
    private val apps: AppRepository,
) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun areEnabled(): Boolean = manager.areNotificationsEnabled()

    /** Posts under ([tag], [id]) of this process; the same pair replaces the notification already shown. */
    suspend fun show(
        appId: String,
        title: String,
        body: String,
        tag: String,
        id: Int,
    ) {
        if (!areEnabled()) return
        val app = apps.find(appId) ?: return
        manager.createNotificationChannel(NotificationChannel(channelId(appId), app.name, NotificationManager.IMPORTANCE_DEFAULT))
        val icon = withContext(Dispatchers.IO) { loadIcon(File(apps.directoryOf(app), app.icon)) }
        manager.notify(tag, id, build(app, title, body, icon))
    }

    fun removeShown(appId: String) {
        val channel = channelId(appId)
        manager.activeNotifications.filter { it.notification.channelId == channel }.forEach { manager.cancel(it.tag, it.id) }
    }

    fun deleteChannel(appId: String) = manager.deleteNotificationChannel(channelId(appId))

    private fun build(
        app: StoredApp,
        title: String,
        body: String,
        icon: Bitmap?,
    ): Notification =
        NotificationCompat
            .Builder(context, channelId(app.id))
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.brand_tile_top))
            .setLargeIcon(icon)
            .setSubText(app.name)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openIntent(app.id))
            .setAutoCancel(true)
            .build()

    // The data makes the intent unique per app: PendingIntents are told apart by data, not by extras.
    private fun openIntent(appId: String): PendingIntent {
        val intent =
            MiniAppActivity
                .intent(context, appId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .setData(Uri.fromParts(OPEN_SCHEME, appId, null))
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun loadIcon(file: File): Bitmap? =
        BitmapFactory.decodeFile(file.path)?.let { Bitmap.createScaledBitmap(it, LARGE_ICON_PIXELS, LARGE_ICON_PIXELS, true) }
}
