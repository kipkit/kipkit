package dev.kipkit.launcher.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.kipkit.launcher.KipkitApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private fun BroadcastReceiver.runAsync(
    context: Context,
    work: suspend (LauncherNotifications) -> Unit,
) {
    val pending = goAsync()
    val notifications = (context.applicationContext as KipkitApplication).container.notifications
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        try {
            work(notifications)
        } finally {
            pending.finish()
        }
    }
}

/** A scheduled alarm went off. The intent has only the ids; everything else is read from the database. Not exported. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val appId = intent.getStringExtra(EXTRA_APP_ID)
        val scheduleId = intent.getStringExtra(EXTRA_SCHEDULE_ID)
        if (appId == null || scheduleId == null) return
        runAsync(context) { it.fire(appId, scheduleId) }
    }
}

/** Alarms do not survive a reboot or an update of the launcher: register them again. Not exported. */
class RestoreAlarmsReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        runAsync(context) { it.reregisterAll() }
    }
}
