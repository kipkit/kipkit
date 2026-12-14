package dev.kipkit.launcher.storage

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "apps", indices = [Index(value = ["label"], unique = true)])
internal data class AppEntity(
    @PrimaryKey val id: String,
    val label: String,
    val name: String,
    val version: String,
    val registryBase: String?,
    val code: String?,
    val pinnedKey: String,
    val entry: String,
    val icon: String,
    val installedAt: Long,
    val updatedAt: Long,
    val source: String,
    val autoUpdate: Boolean,
)

@Entity(
    tableName = "grants",
    primaryKeys = ["appId", "permission"],
    foreignKeys = [ForeignKey(AppEntity::class, ["id"], ["appId"], onDelete = ForeignKey.CASCADE)],
)
internal data class GrantEntity(
    val appId: String,
    val permission: String,
    val granted: Boolean,
)

@Entity(
    tableName = "network_rules",
    primaryKeys = ["appId", "pattern"],
    foreignKeys = [ForeignKey(AppEntity::class, ["id"], ["appId"], onDelete = ForeignKey.CASCADE)],
)
internal data class NetworkRuleEntity(
    val appId: String,
    val pattern: String,
    val lan: Boolean,
)

@Entity(
    tableName = "kv",
    primaryKeys = ["appId", "key"],
    foreignKeys = [ForeignKey(AppEntity::class, ["id"], ["appId"], onDelete = ForeignKey.CASCADE)],
)
internal data class KvEntity(
    val appId: String,
    val key: String,
    val value: String,
    val bytes: Int,
)

@Entity(
    tableName = "schedules",
    primaryKeys = ["appId", "id"],
    foreignKeys = [ForeignKey(AppEntity::class, ["id"], ["appId"], onDelete = ForeignKey.CASCADE)],
)
internal data class ScheduleEntity(
    val appId: String,
    val id: String,
    val at: Long,
    val repeat: String?,
    val title: String,
    val body: String,
)

/** A manifest `tasks` entry with its run state (docs/specs/launcher-android.md#background-tasks). */
@Entity(
    tableName = "tasks",
    primaryKeys = ["appId", "taskId"],
    foreignKeys = [ForeignKey(AppEntity::class, ["id"], ["appId"], onDelete = ForeignKey.CASCADE)],
)
internal data class TaskEntity(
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

@Entity(tableName = "registries")
internal data class RegistryEntity(
    @PrimaryKey val base: String,
    val name: String,
    val isDefault: Boolean,
    val addedAt: Long,
)

/** An app removed from this device that can be installed again from its registry (docs/specs/launcher-android.md#library). */
@Entity(tableName = "library")
internal data class LibraryEntity(
    @PrimaryKey val appId: String,
    val name: String,
    val registryBase: String,
    val code: String,
    val removedAt: Long,
)
