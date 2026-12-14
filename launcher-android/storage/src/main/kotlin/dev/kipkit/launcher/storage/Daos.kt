package dev.kipkit.launcher.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import dev.kipkit.launcher.runtime.QuotaExceededException
import dev.kipkit.launcher.runtime.notify.isWithinScheduleQuota
import kotlinx.coroutines.flow.Flow

@Dao
internal abstract class AppDao {
    @Query("SELECT * FROM apps ORDER BY name COLLATE NOCASE, id")
    abstract fun observeAll(): Flow<List<AppEntity>>

    @Query("SELECT * FROM apps WHERE id = :appId")
    abstract suspend fun find(appId: String): AppEntity?

    @Query("SELECT * FROM apps")
    abstract suspend fun all(): List<AppEntity>

    @Query("SELECT permission FROM grants WHERE appId = :appId AND granted = 1")
    abstract suspend fun grantedPermissions(appId: String): List<String>

    @Query("SELECT * FROM grants WHERE appId = :appId")
    abstract suspend fun grants(appId: String): List<GrantEntity>

    @Query("SELECT pattern FROM network_rules WHERE appId = :appId ORDER BY pattern")
    abstract suspend fun networkPatterns(appId: String): List<String>

    @Upsert
    abstract suspend fun upsertApp(app: AppEntity)

    @Query("DELETE FROM grants WHERE appId = :appId")
    abstract suspend fun deleteGrants(appId: String)

    @Query("DELETE FROM network_rules WHERE appId = :appId")
    abstract suspend fun deleteNetworkRules(appId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertGrants(grants: List<GrantEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertNetworkRules(rules: List<NetworkRuleEntity>)

    @Query("DELETE FROM tasks WHERE appId = :appId")
    abstract suspend fun deleteTasks(appId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertTasks(tasks: List<TaskEntity>)

    @Upsert
    abstract suspend fun upsertRegistry(registry: RegistryEntity)

    @Query("SELECT * FROM registries WHERE base = :base")
    abstract suspend fun findRegistry(base: String): RegistryEntity?

    @Query("DELETE FROM apps WHERE id = :appId")
    abstract suspend fun deleteApp(appId: String)

    @Query("DELETE FROM schedules WHERE appId = :appId")
    abstract suspend fun deleteSchedules(appId: String)

    @Query("SELECT * FROM library ORDER BY removedAt DESC")
    abstract fun observeLibrary(): Flow<List<LibraryEntity>>

    @Upsert
    abstract suspend fun upsertLibrary(entry: LibraryEntity)

    @Query("DELETE FROM library WHERE appId = :appId")
    abstract suspend fun deleteLibrary(appId: String)

    @Transaction
    open suspend fun save(
        app: AppEntity,
        declaredPermissions: List<String>,
        networkRules: List<NetworkRuleEntity>,
        registry: RegistryEntity?,
        tasks: List<TaskEntity>,
    ) {
        val grantsBefore = grants(app.id).associate { it.permission to it.granted }
        deleteLibrary(app.id)
        upsertApp(app)
        deleteGrants(app.id)
        insertGrants(mergeGrants(declaredPermissions, grantsBefore).map { GrantEntity(app.id, it.first, it.second) })
        deleteNetworkRules(app.id)
        insertNetworkRules(networkRules)
        deleteTasks(app.id)
        insertTasks(tasks)
        if (registry != null && findRegistry(registry.base) == null) upsertRegistry(registry)
    }
}

@Dao
internal abstract class KvDao {
    @Query("SELECT value FROM kv WHERE appId = :appId AND `key` = :key")
    abstract suspend fun get(
        appId: String,
        key: String,
    ): String?

    @Query("SELECT COALESCE(SUM(bytes), 0) FROM kv WHERE appId = :appId AND `key` <> :key")
    abstract suspend fun bytesExcluding(
        appId: String,
        key: String,
    ): Long

    @Upsert
    abstract suspend fun upsert(entry: KvEntity)

    @Query("DELETE FROM kv WHERE appId = :appId AND `key` = :key")
    abstract suspend fun delete(
        appId: String,
        key: String,
    )

    @Query("SELECT `key` FROM kv WHERE appId = :appId ORDER BY `key`")
    abstract suspend fun keys(appId: String): List<String>

    @Query("DELETE FROM kv WHERE appId = :appId")
    abstract suspend fun clear(appId: String)

    @Transaction
    open suspend fun put(
        appId: String,
        key: String,
        jsonValue: String,
    ) {
        if (!isWithinLimits(key, jsonValue, bytesExcluding(appId, key))) throw QuotaExceededException()
        upsert(KvEntity(appId, key, jsonValue, entryBytes(key, jsonValue)))
    }
}

@Dao
internal abstract class RegistryDao {
    @Query("SELECT base FROM registries WHERE isDefault = 1 LIMIT 1")
    abstract fun observeDefaultBase(): Flow<String?>

    @Query("SELECT base FROM registries WHERE isDefault = 1 LIMIT 1")
    abstract suspend fun defaultBase(): String?

    @Query("UPDATE registries SET isDefault = 0")
    abstract suspend fun clearDefault()

    @Upsert
    abstract suspend fun upsert(registry: RegistryEntity)

    @Query("SELECT * FROM registries WHERE base = :base")
    abstract suspend fun find(base: String): RegistryEntity?

    @Transaction
    open suspend fun setDefault(
        base: String?,
        now: Long,
    ) {
        clearDefault()
        if (base == null) return
        val existing = find(base)
        upsert(RegistryEntity(base, existing?.name ?: base, isDefault = true, addedAt = existing?.addedAt ?: now))
    }
}

@Dao
internal abstract class ScheduleDao {
    @Query("SELECT * FROM schedules WHERE appId = :appId ORDER BY `at`, id")
    abstract suspend fun list(appId: String): List<ScheduleEntity>

    @Query("SELECT * FROM schedules ORDER BY appId, id")
    abstract suspend fun all(): List<ScheduleEntity>

    @Query("SELECT * FROM schedules WHERE appId = :appId AND id = :id")
    abstract suspend fun find(
        appId: String,
        id: String,
    ): ScheduleEntity?

    @Query("SELECT COUNT(*) FROM schedules WHERE appId = :appId")
    abstract suspend fun count(appId: String): Int

    @Upsert
    abstract suspend fun upsert(schedule: ScheduleEntity)

    @Query("UPDATE schedules SET `at` = :at WHERE appId = :appId AND id = :id")
    abstract suspend fun updateAt(
        appId: String,
        id: String,
        at: Long,
    )

    @Query("DELETE FROM schedules WHERE appId = :appId AND id = :id")
    abstract suspend fun delete(
        appId: String,
        id: String,
    )

    @Transaction
    open suspend fun put(schedule: ScheduleEntity) {
        if (!isWithinScheduleQuota(count(schedule.appId), find(schedule.appId, schedule.id) != null)) throw QuotaExceededException()
        upsert(schedule)
    }
}

@Dao
internal abstract class TaskDao {
    @Query("SELECT * FROM tasks ORDER BY appId, taskId")
    abstract suspend fun all(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE appId = :appId ORDER BY taskId")
    abstract suspend fun forApp(appId: String): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE appId = :appId AND taskId = :taskId")
    abstract suspend fun find(
        appId: String,
        taskId: String,
    ): TaskEntity?

    @Query("UPDATE tasks SET lastRun = :lastRun, failures = :failures, enabled = :enabled WHERE appId = :appId AND taskId = :taskId")
    abstract suspend fun recordRun(
        appId: String,
        taskId: String,
        lastRun: Long,
        failures: Int,
        enabled: Boolean,
    )
}
