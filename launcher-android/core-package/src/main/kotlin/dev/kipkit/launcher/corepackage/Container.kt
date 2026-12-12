package dev.kipkit.launcher.corepackage

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.DataFormatException
import java.util.zip.Inflater

// docs/specs/package-format.md#zip-container-rules
internal const val MAX_PACKAGE_BYTES = 50L * 1024 * 1024
internal const val MAX_UNCOMPRESSED_BYTES = 100L * 1024 * 1024
private const val MAX_COMPRESSION_RATIO = 100
private const val METHOD_STORE = 0
private const val METHOD_DEFLATE = 8
private const val FLAG_ENCRYPTED = 0x0001
private const val FLAG_STRONG_ENCRYPTION = 0x0040
private const val FILE_TYPE_MASK = 0xf000L
private const val REGULAR_FILE = 0x8000L
private const val DIRECTORY = 0x4000L
private const val INFLATE_CHUNK_BYTES = 64 * 1024

private class NamedEntry(
    val path: String,
    val isDirectory: Boolean,
    val entry: ZipEntry,
)

private fun decodeName(entry: ZipEntry): Checked<NamedEntry> {
    val name = decodeStrictUtf8(entry.nameBytes) ?: return fail(PackageErrorCode.E_PKG_BAD_PATH, "Path is not valid UTF-8")
    val isDirectory = name.endsWith('/')
    return Checked.Pass(NamedEntry(if (isDirectory) name.dropLast(1) else name, isDirectory, entry))
}

private fun checkHeader(entry: ZipEntry): Checked<ZipEntry> {
    if (entry.flags and (FLAG_ENCRYPTED or FLAG_STRONG_ENCRYPTION) != 0) {
        return fail(PackageErrorCode.E_PKG_ENCRYPTED, "Encrypted entries are not allowed")
    }
    if (entry.method != METHOD_STORE && entry.method != METHOD_DEFLATE) {
        return fail(PackageErrorCode.E_PKG_COMPRESSION, "Compression method ${entry.method} is not allowed")
    }
    return Checked.Pass(entry)
}

private fun checkType(named: NamedEntry): Checked<String> {
    val fileType = (named.entry.externalAttributes ushr 16) and FILE_TYPE_MASK
    val expectedType = if (named.isDirectory) DIRECTORY else REGULAR_FILE
    if (fileType != 0L && fileType != expectedType) {
        return fail(PackageErrorCode.E_PKG_BAD_ENTRY, "Symlinks and special files are not allowed: ${named.path}")
    }
    if (named.isDirectory && named.entry.uncompressedSize != 0L) {
        return fail(PackageErrorCode.E_PKG_BAD_ENTRY, "Directory entry with content: ${named.path}")
    }
    return Checked.Pass(named.path)
}

private fun checkNamedEntry(entry: ZipEntry): Checked<NamedEntry> {
    checkHeader(entry).getOrReturn { return it }
    val named = decodeName(entry).getOrReturn { return it }
    checkPath(named.path).getOrReturn { return it }
    checkReservedPath(named.path, named.isDirectory).getOrReturn { return it }
    checkType(named).getOrReturn { return it }
    return Checked.Pass(named)
}

private fun checkEntries(entries: List<ZipEntry>): Checked<List<NamedEntry>> {
    val seen = mutableSetOf<String>()
    val named = mutableListOf<NamedEntry>()
    for (entry in entries) {
        val checked = checkNamedEntry(entry).getOrReturn { return it }
        val key = duplicateKey(if (checked.isDirectory) "${checked.path}/" else checked.path)
        if (!seen.add(key)) return fail(PackageErrorCode.E_PKG_DUPLICATE, "Duplicate path: ${checked.path}")
        named += checked
    }
    return Checked.Pass(named)
}

private fun tooLarge(): Checked.Fail = fail(PackageErrorCode.E_PKG_TOO_LARGE, "Package expands beyond 100 MiB")

private fun inflate(
    bytes: ByteArray,
    entry: ZipEntry,
    budget: Long,
): Checked<ByteArray> {
    val compressedLength = entry.dataEnd - entry.dataStart
    if (entry.method == METHOD_STORE) {
        if (compressedLength > budget) return tooLarge()
        return Checked.Pass(bytes.copyOfRange(entry.dataStart, entry.dataEnd))
    }
    val inflater = Inflater(true)
    try {
        inflater.setInput(bytes, entry.dataStart, compressedLength)
        return inflateWithin(inflater, budget)
    } finally {
        inflater.end()
    }
}

private fun inflateWithin(
    inflater: Inflater,
    budget: Long,
): Checked<ByteArray> {
    val output = ByteArrayOutputStream()
    val chunk = ByteArray(INFLATE_CHUNK_BYTES)
    while (!inflater.finished()) {
        val count =
            try {
                inflater.inflate(chunk)
            } catch (_: DataFormatException) {
                return fail(PackageErrorCode.E_PKG_CORRUPT, "Invalid deflate data")
            }
        if (count == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
            return fail(PackageErrorCode.E_PKG_CORRUPT, "Invalid deflate data")
        }
        if (output.size() + count > budget) return tooLarge()
        output.write(chunk, 0, count)
    }
    return Checked.Pass(output.toByteArray())
}

private fun extractEntry(
    bytes: ByteArray,
    named: NamedEntry,
    budget: Long,
): Checked<ByteArray> {
    val entry = named.entry
    val content = inflate(bytes, entry, budget).getOrReturn { return it }
    val compressedLength = maxOf(entry.dataEnd - entry.dataStart, 1)
    if (content.size > MAX_COMPRESSION_RATIO.toLong() * compressedLength) {
        return fail(PackageErrorCode.E_PKG_ZIP_BOMB, "Compression ratio above 100:1: ${named.path}")
    }
    if (content.size.toLong() != entry.uncompressedSize || crc32Of(content) != entry.crc32) {
        return fail(PackageErrorCode.E_PKG_CORRUPT, "Size or CRC mismatch: ${named.path}")
    }
    return Checked.Pass(content)
}

private fun crc32Of(content: ByteArray): Long = CRC32().also { it.update(content) }.value

/**
 * Applies the ZIP container rules and returns the package files by path.
 * Total size is enforced while inflating, never trusted from headers.
 */
internal fun extractPackage(bytes: ByteArray): Checked<Map<String, ByteArray>> {
    if (bytes.size > MAX_PACKAGE_BYTES) return fail(PackageErrorCode.E_PKG_TOO_LARGE, "Package is over 50 MiB")
    val entries = readZipEntries(bytes).getOrReturn { return it }
    val named = checkEntries(entries).getOrReturn { return it }
    val files = LinkedHashMap<String, ByteArray>()
    var remaining = MAX_UNCOMPRESSED_BYTES
    for (file in named.filter { !it.isDirectory }) {
        val content = extractEntry(bytes, file, remaining).getOrReturn { return it }
        remaining -= content.size
        files[file.path] = content
    }
    return Checked.Pass(files)
}
