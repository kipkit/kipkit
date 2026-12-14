package dev.kipkit.launcher.tasks

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.kipkit.launcher.KipkitApplication

/**
 * WorkManager entry of a background task. It always reports success: a failed run is counted by [BackgroundTasks]
 * (5 in a row switch the task off), and WorkManager's own retry and backoff would only make runs more frequent.
 */
class TaskWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val appId = inputData.getString(KEY_APP_ID) ?: return Result.success()
        val taskId = inputData.getString(KEY_TASK_ID) ?: return Result.success()
        (applicationContext as KipkitApplication).container.backgroundTasks.run(appId, taskId)
        return Result.success()
    }
}
