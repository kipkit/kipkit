package dev.kipkit.launcher.tasks

import dev.kipkit.launcher.runtime.AppKeyValueStore
import dev.kipkit.launcher.runtime.TaskHostCalls
import dev.kipkit.launcher.runtime.notify.NotificationBackend
import dev.kipkit.launcher.scheduler.MAX_CONSECUTIVE_FAILURES
import dev.kipkit.launcher.scheduler.TaskEngine
import dev.kipkit.launcher.scheduler.TaskJob
import dev.kipkit.launcher.scheduler.TaskOutcome
import dev.kipkit.launcher.scheduler.stateAfterRun
import dev.kipkit.launcher.storage.AppRepository
import dev.kipkit.launcher.storage.StoredTask
import dev.kipkit.launcher.storage.TaskRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

private const val MAX_SCRIPT_BYTES = 512L * 1024
private const val REASON_NO_SCRIPT = "the task script is missing"

/**
 * One run of one task, for the WorkManager worker (docs/specs/launcher-android.md#background-tasks). Everything is re-read
 * from the launcher's own database first: the app may have been uninstalled, lost `background`, or the task been switched off
 * since the work was queued. Runs one at a time, so the phone is not busy with several JavaScript contexts at once.
 */
class BackgroundTasks(
    private val apps: AppRepository,
    private val tasks: TaskRepository,
    private val keyValueStore: AppKeyValueStore,
    private val notifications: NotificationBackend,
    private val scheduling: TaskScheduling,
    private val engine: TaskEngine,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private val serial = Mutex()

    suspend fun run(
        appId: String,
        taskId: String,
    ): Unit =
        serial.withLock {
            val row = tasks.find(appId, taskId)
            val app = apps.installedApp(appId)
            if (row == null || app == null || !row.enabled || "background" !in app.grantedPermissions) {
                scheduling.sync(appId)
                return@withLock
            }
            val now = nowMillis()
            val script = readScript(app.directory, row)
            val outcome =
                if (script == null) {
                    TaskOutcome.Failed(REASON_NO_SCRIPT)
                } else {
                    val calls = TaskHostCalls(appId, keyValueStore, notifications) { apps.installedApp(appId)?.grantedPermissions }
                    engine.run(TaskJob(taskId, script, now, row.lastRun), calls, app.networkHosts)
                }
            val state = stateAfterRun(row.failures, outcome is TaskOutcome.Success)
            tasks.recordRun(appId, taskId, now, state.failures, state.enabled)
            if (!state.enabled) {
                // Tell the user first: syncing cancels this very work, which cancels this coroutine at its next suspension.
                notifications.show(
                    appId,
                    "Background task stopped",
                    "Kipkit turned off \"$taskId\" after $MAX_CONSECUTIVE_FAILURES failed runs in a row. Updating the app turns it on again.",
                    "task-stopped:$taskId",
                )
                scheduling.sync(appId)
            }
        }

    /** The script of [row], or `null` if it is missing, too big, or its path leaves the app directory. */
    private fun readScript(
        directory: File,
        row: StoredTask,
    ): String? {
        val root = directory.canonicalFile
        val file = File(root, row.script).canonicalFile
        if (!file.toPath().startsWith(root.toPath()) || !file.isFile || file.length() > MAX_SCRIPT_BYTES) return null
        return file.readText(Charsets.UTF_8)
    }
}
