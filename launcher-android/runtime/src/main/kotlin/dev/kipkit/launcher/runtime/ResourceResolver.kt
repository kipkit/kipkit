package dev.kipkit.launcher.runtime

import java.io.File
import java.io.IOException
import java.nio.file.InvalidPathException
import java.nio.file.Path
import java.util.Locale

internal sealed interface Resolution {
    data class Found(
        val file: File,
    ) : Resolution

    data object NotFound : Resolution
}

private const val RESERVED_SEGMENT = "_kipkit"
private val ENCODED_BYTE = Regex("%[0-9a-fA-F]{2}")
private val FORBIDDEN_CHARACTERS = Regex("[\\u0000-\\u001f\\u007f\\\\]")

/**
 * Maps a request path to a file inside an app directory (docs/specs/launcher-android.md#resource-server).
 * Never returns a file outside the app directory, through `..`, odd encodings or symlinks (SEC-RT-12), nor anything
 * under `_kipkit/` (SEC-RT-11).
 */
internal class ResourceResolver(
    directory: File,
    private val entry: String,
) {
    private val root: Path = directory.toPath()

    /** [path] is the URL path as `WebViewAssetLoader` hands it over: already percent-decoded. */
    fun resolve(path: String): Resolution {
        val segments = splitSegments(path) ?: return Resolution.NotFound
        val file = existingFile(segments)
        if (file != null) return Resolution.Found(file)
        val hasExtension = segments.lastOrNull()?.substringAfterLast('.', "")?.isNotEmpty() == true
        if (hasExtension) return Resolution.NotFound
        val entryFile = splitSegments(entry)?.let(::existingFile) ?: return Resolution.NotFound
        return Resolution.Found(entryFile)
    }

    private fun splitSegments(path: String): List<String>? {
        val parts = path.removePrefix("/").split('/')
        val segments = if (parts.last().isEmpty()) parts.dropLast(1) else parts
        return segments.takeIf { it.all(::isSafeSegment) }
    }

    private fun isSafeSegment(segment: String): Boolean =
        segment.isNotEmpty() &&
            segment != "." &&
            segment != ".." &&
            !FORBIDDEN_CHARACTERS.containsMatchIn(segment) &&
            !ENCODED_BYTE.containsMatchIn(segment) &&
            segment.lowercase(Locale.ROOT) != RESERVED_SEGMENT

    private fun existingFile(segments: List<String>): File? {
        if (segments.isEmpty()) return null
        val resolved =
            try {
                val realRoot = root.toRealPath()
                realRoot to segments.fold(root) { parent, segment -> parent.resolve(segment) }.toRealPath()
            } catch (_: IOException) {
                return null
            } catch (_: InvalidPathException) {
                return null
            }
        val (realRoot, real) = resolved
        if (real == realRoot || !real.startsWith(realRoot)) return null
        val isReserved =
            realRoot
                .relativize(real)
                .first()
                .toString()
                .lowercase(Locale.ROOT) == RESERVED_SEGMENT
        return real.toFile().takeIf { !isReserved && it.isFile }
    }
}
