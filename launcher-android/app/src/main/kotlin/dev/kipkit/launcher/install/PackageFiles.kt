package dev.kipkit.launcher.install

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal const val STAGING_PREFIX = "install-"

/** Writes validated package files under [directory]. Paths are re-checked so nothing can land outside it. */
internal fun writePackageFiles(
    directory: File,
    files: Map<String, ByteArray>,
) {
    val root = directory.canonicalFile.toPath()
    for ((path, content) in files) {
        val destination = File(directory, path).canonicalFile
        if (!destination.toPath().startsWith(root)) throw IOException("Path escapes the install directory")
        destination.parentFile.mkdirs()
        destination.writeBytes(content)
    }
}

/** Atomic rename of a finished [staging] directory to [target]; a leftover [target] without database rows is replaced. */
internal fun moveIntoPlace(
    staging: File,
    target: File,
) {
    val parent = target.parentFile
    if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Cannot create the app directory")
    if (target.exists() && !target.deleteRecursively()) throw IOException("Cannot replace a leftover directory")
    Files.move(staging.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
}

/** Deletes [directory] and then its parent if that is now empty. */
internal fun deleteWithEmptyParent(directory: File) {
    directory.deleteRecursively()
    val parent = directory.parentFile
    if (parent.isDirectory && parent.list().isNullOrEmpty()) parent.delete()
}
