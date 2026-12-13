package dev.kipkit.launcher.storage

import androidx.room.Database
import androidx.room.RoomDatabase

private const val DATABASE_VERSION = 1

@Database(
    entities = [
        AppEntity::class,
        GrantEntity::class,
        NetworkRuleEntity::class,
        KvEntity::class,
        ScheduleEntity::class,
        RegistryEntity::class,
    ],
    version = DATABASE_VERSION,
)
internal abstract class LauncherDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    abstract fun kvDao(): KvDao

    abstract fun registryDao(): RegistryDao

    abstract fun scheduleDao(): ScheduleDao
}
