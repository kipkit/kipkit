package dev.kipkit.launcher.tasks

import android.content.Context
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import dev.kipkit.launcher.scheduler.TaskPlan
import dev.kipkit.launcher.scheduler.firstDailyDelay
import dev.kipkit.launcher.scheduler.planOf
import dev.kipkit.launcher.scheduler.zonedNow
import dev.kipkit.launcher.storage.AppRepository
import dev.kipkit.launcher.storage.StoredTask
import dev.kipkit.launcher.storage.TaskRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.util.concurrent.TimeUnit

internal const val KEY_APP_ID = "appId"
internal const val KEY_TASK_ID = "taskId"
private const val TAG_APP = "kipkit-app:"
private const val TAG_TASK = "kipkit-task:"
private const val TAG_PLAN = "kipkit-plan:"
private const val MIN_PERIOD_MINUTES = 15L

/** Id of the unique work of one task, so a task is queued at most once. */
internal fun workName(
    appId: String,
    taskId: String,
): String = "kipkit-task|$appId|$taskId"

/**
 * Keeps WorkManager in step with the `tasks` table (docs/specs/launcher-android.md#background-tasks): one unique periodic work
 * per enabled task of an app that holds `background`. Work whose plan did not change is left alone, so its timing survives
 * launcher restarts; the worker re-checks everything when it runs.
 */
class TaskScheduling(
    context: Context,
    private val apps: AppRepository,
    private val tasks: TaskRepository,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private val work = WorkManager.getInstance(context.applicationContext)

    /** Registers the tasks [appId] should run and cancels the rest (removed by an update, disabled, or no `background`). */
    suspend fun sync(appId: String) =
        withContext(Dispatchers.IO) {
            val app = apps.installedApp(appId)
            val rows = tasks.forApp(appId)
            val active = if (app != null && "background" in app.grantedPermissions) rows.filter { it.enabled } else emptyList()
            val activeIds = active.map { it.taskId }.toSet()
            for (info in work.getWorkInfosByTag(TAG_APP + appId).get()) {
                val taskId = info.tags.firstOrNull { it.startsWith(TAG_TASK) }?.removePrefix(TAG_TASK)
                if (!info.state.isFinished && taskId !in activeIds) work.cancelWorkById(info.id)
            }
            active.forEach(::enqueue)
        }

    suspend fun syncAll() {
        for (appId in tasks.all().map { it.appId }.distinct()) sync(appId)
    }

    /** Uninstall (SEC-BG-06), or a task switched off: nothing of [appId] stays queued. */
    suspend fun cancel(appId: String) =
        withContext(Dispatchers.IO) {
            work.cancelAllWorkByTag(TAG_APP + appId).result.get()
            Unit
        }

    private fun enqueue(task: StoredTask) {
        val plan = planOf(task.every, task.at) ?: return
        val signature = "${task.every}|${task.at}|${task.requiresNetwork}"
        val name = workName(task.appId, task.taskId)
        val queued = work.getWorkInfosForUniqueWork(name).get().firstOrNull { !it.state.isFinished }
        if (queued != null && (TAG_PLAN + signature) in queued.tags) return
        val request =
            when (plan) {
                is TaskPlan.Interval ->
                    PeriodicWorkRequest.Builder(
                        TaskWorker::class.java,
                        maxOf(plan.minutes, MIN_PERIOD_MINUTES),
                        TimeUnit.MINUTES,
                    )
                is TaskPlan.DailyAt ->
                    PeriodicWorkRequest
                        .Builder(TaskWorker::class.java, plan.everyDays, TimeUnit.DAYS)
                        .setInitialDelay(firstDailyDelay(plan, zonedNow(nowMillis(), zone())))
            }.setInputData(
                Data
                    .Builder()
                    .putString(KEY_APP_ID, task.appId)
                    .putString(KEY_TASK_ID, task.taskId)
                    .build(),
            ).setConstraints(
                Constraints
                    .Builder()
                    .setRequiredNetworkType(if (task.requiresNetwork) NetworkType.CONNECTED else NetworkType.NOT_REQUIRED)
                    .build(),
            ).addTag(TAG_APP + task.appId)
                .addTag(TAG_TASK + task.taskId)
                .addTag(TAG_PLAN + signature)
                .build()
        work.enqueueUniquePeriodicWork(name, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
    }
}
