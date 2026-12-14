package dev.kipkit.launcher.storage

/** A row of `tasks`: a manifest task and how its runs went. [lastRun] is epoch ms of the last attempt, `null` before the first. */
public data class StoredTask(
    val appId: String,
    val taskId: String,
    val script: String,
    val every: String,
    val at: String?,
    val requiresNetwork: Boolean,
    val lastRun: Long?,
    val failures: Int,
    val enabled: Boolean,
)

private fun TaskEntity.toStored(): StoredTask = StoredTask(appId, taskId, script, every, at, requiresNetwork, lastRun, failures, enabled)

/** Background tasks of every app. Rows are written by the install (`AppRepository.save`) and go with the app. */
public class TaskRepository internal constructor(
    private val dao: TaskDao,
) {
    public suspend fun all(): List<StoredTask> = dao.all().map(TaskEntity::toStored)

    public suspend fun forApp(appId: String): List<StoredTask> = dao.forApp(appId).map(TaskEntity::toStored)

    public suspend fun find(
        appId: String,
        taskId: String,
    ): StoredTask? = dao.find(appId, taskId)?.toStored()

    public suspend fun recordRun(
        appId: String,
        taskId: String,
        lastRun: Long,
        failures: Int,
        enabled: Boolean,
    ): Unit = dao.recordRun(appId, taskId, lastRun, failures, enabled)
}
