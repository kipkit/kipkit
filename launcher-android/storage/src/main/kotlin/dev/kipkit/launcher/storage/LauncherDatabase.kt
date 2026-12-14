package dev.kipkit.launcher.storage

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

private const val DATABASE_VERSION = 2

@Database(
    entities = [
        AppEntity::class,
        GrantEntity::class,
        NetworkRuleEntity::class,
        KvEntity::class,
        ScheduleEntity::class,
        RegistryEntity::class,
        LibraryEntity::class,
    ],
    version = DATABASE_VERSION,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
internal abstract class LauncherDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    abstract fun kvDao(): KvDao

    abstract fun registryDao(): RegistryDao

    abstract fun scheduleDao(): ScheduleDao
}
