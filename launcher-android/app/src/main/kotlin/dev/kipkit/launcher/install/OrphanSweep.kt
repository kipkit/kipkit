package dev.kipkit.launcher.install

import dev.kipkit.launcher.storage.StoredApp
import java.io.File

/**
 * Deletes what a crash can leave behind: staging directories, and app directories with no database row
 * (SEC-PKG-13). Run once at startup, before any install can start.
 */
fun sweepOrphans(
    directories: InstallDirectories,
    installed: List<StoredApp>,
) {
    directories.stagingDirectory
        .listFiles { file -> file.name.startsWith(STAGING_PREFIX) }
        .orEmpty()
        .forEach(File::deleteRecursively)
    val versionsByLabel = installed.groupBy({ it.label }, { it.version })
    for (labelDirectory in directories.appsDirectory.listFiles().orEmpty()) {
        val versions = versionsByLabel[labelDirectory.name]
        if (versions == null) {
            labelDirectory.deleteRecursively()
        } else {
            labelDirectory.listFiles { file -> file.name !in versions }.orEmpty().forEach(File::deleteRecursively)
        }
    }
}
