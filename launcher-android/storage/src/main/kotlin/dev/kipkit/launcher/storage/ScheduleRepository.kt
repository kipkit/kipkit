package dev.kipkit.launcher.storage

import dev.kipkit.launcher.runtime.notify.Repeat

/** A row of `schedules`: [atMillis] is the next time it fires. */
public data class StoredSchedule(
    val appId: String,
    val id: String,
    val atMillis: Long,
    val repeat: Repeat?,
    val title: String,
    val body: String,
)

private fun ScheduleEntity.toStored(): StoredSchedule = StoredSchedule(appId, id, at, repeat?.let(Repeat::fromWireName), title, body)

private fun StoredSchedule.toEntity(): ScheduleEntity = ScheduleEntity(appId, id, atMillis, repeat?.wireName, title, body)

/** Scheduled notifications of every app. */
public class ScheduleRepository internal constructor(
    private val dao: ScheduleDao,
) {
    /** Inserts or replaces by id. Throws [dev.kipkit.launcher.runtime.QuotaExceededException] past 64 schedules for the app (SEC-STO-02). */
    public suspend fun put(schedule: StoredSchedule): Unit = dao.put(schedule.toEntity())

    public suspend fun find(
        appId: String,
        id: String,
    ): StoredSchedule? = dao.find(appId, id)?.toStored()

    public suspend fun list(appId: String): List<StoredSchedule> = dao.list(appId).map(ScheduleEntity::toStored)

    public suspend fun all(): List<StoredSchedule> = dao.all().map(ScheduleEntity::toStored)

    public suspend fun moveTo(
        appId: String,
        id: String,
        atMillis: Long,
    ): Unit = dao.updateAt(appId, id, atMillis)

    public suspend fun delete(
        appId: String,
        id: String,
    ): Unit = dao.delete(appId, id)
}
