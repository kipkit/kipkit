package dev.kipkit.launcher.storage

import android.content.Context
import androidx.room.Room
import dev.kipkit.launcher.runtime.AppKeyValueStore
import java.io.File

private const val DATABASE_NAME = "kipkit.db"
private const val APPS_DIRECTORY = "apps"
private const val LIBRARY_DIRECTORY = "library"

/** Entry point of `:storage`: opens the database once and hands out the stores. */
public class LauncherStorage(
    context: Context,
) {
    private val database = Room.databaseBuilder(context.applicationContext, LauncherDatabase::class.java, DATABASE_NAME).build()

    public val apps: AppRepository =
        AppRepository(
            database.appDao(),
            File(context.filesDir, APPS_DIRECTORY),
            File(context.filesDir, LIBRARY_DIRECTORY),
            System::currentTimeMillis,
        )
    public val keyValueStore: AppKeyValueStore = RoomKeyValueStore(database.kvDao())
    public val schedules: ScheduleRepository = ScheduleRepository(database.scheduleDao())
    public val tasks: TaskRepository = TaskRepository(database.taskDao())
    public val settings: SettingsStore = SettingsStore(context.applicationContext, database.registryDao(), System::currentTimeMillis)
}
