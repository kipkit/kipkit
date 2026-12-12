package dev.kipkit.launcher.corepackage

import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val END_OF_CENTRAL_DIRECTORY = 0x06054b50L
private const val CENTRAL_DIRECTORY_HEADER = 0x02014b50L
private const val LOCAL_FILE_HEADER = 0x04034b50L
private const val END_RECORD_BYTES = 22
private const val CENTRAL_HEADER_BYTES = 46
private const val LOCAL_HEADER_BYTES = 30
private const val MAX_COMMENT_BYTES = 0xffff
private const val ZIP64_MARKER_16 = 0xffff
private const val ZIP64_MARKER_32 = 0xffffffffL

// docs/specs/package-format.md#zip-container-rules
internal const val MAX_ENTRIES = 5000

/** One central directory entry; [dataStart] until [dataEnd] is its still-compressed data inside the package. */
internal data class ZipEntry(
    val nameBytes: ByteArray,
    val flags: Int,
    val method: Int,
    val crc32: Long,
    val compressedSize: Long,
    val uncompressedSize: Long,
    val externalAttributes: Long,
    val localHeaderOffset: Long,
    val dataStart: Int = 0,
    val dataEnd: Int = 0,
)

private class CentralDirectory(
    val offset: Int,
    val size: Int,
    val entryCount: Int,
)

private class CentralEntry(
    val entry: ZipEntry,
    val next: Int,
)

private class DataRange(
    val start: Long,
    val end: Long,
)

private fun corrupt(message: String): Checked.Fail = fail(PackageErrorCode.E_PKG_CORRUPT, message)

private fun littleEndian(bytes: ByteArray): ByteBuffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

private fun ByteBuffer.u16(offset: Int): Int = getShort(offset).toInt() and 0xffff

private fun ByteBuffer.u32(offset: Int): Long = getInt(offset).toLong() and 0xffffffffL

private fun findCentralDirectory(bytes: ByteArray): Checked<CentralDirectory> {
    val data = littleEndian(bytes)
    val lowest = maxOf(0, bytes.size - END_RECORD_BYTES - MAX_COMMENT_BYTES)
    for (offset in bytes.size - END_RECORD_BYTES downTo lowest) {
        if (data.u32(offset) != END_OF_CENTRAL_DIRECTORY) continue
        if (offset + END_RECORD_BYTES + data.u16(offset + 20) != bytes.size) continue
        val isSingleDisk = data.u16(offset + 4) == 0 && data.u16(offset + 6) == 0
        val entryCount = data.u16(offset + 10)
        val size = data.u32(offset + 12)
        val directoryOffset = data.u32(offset + 16)
        if (!isSingleDisk || data.u16(offset + 8) != entryCount) return corrupt("Multi-disk ZIP")
        if (entryCount == ZIP64_MARKER_16 || directoryOffset == ZIP64_MARKER_32) return corrupt("ZIP64 is not supported")
        if (directoryOffset + size != offset.toLong()) return corrupt("Central directory is not contiguous")
        return Checked.Pass(CentralDirectory(directoryOffset.toInt(), size.toInt(), entryCount))
    }
    return corrupt("End of central directory not found")
}

private fun readCentralEntry(
    bytes: ByteArray,
    offset: Int,
): Checked<CentralEntry> {
    val data = littleEndian(bytes)
    if (offset + CENTRAL_HEADER_BYTES > bytes.size) return corrupt("Truncated central directory")
    if (data.u32(offset) != CENTRAL_DIRECTORY_HEADER) return corrupt("Bad central directory header")
    val nameLength = data.u16(offset + 28)
    val nameStart = offset + CENTRAL_HEADER_BYTES
    val next = nameStart + nameLength + data.u16(offset + 30) + data.u16(offset + 32)
    if (next > bytes.size) return corrupt("Truncated central directory entry")
    val entry =
        ZipEntry(
            nameBytes = bytes.copyOfRange(nameStart, nameStart + nameLength),
            flags = data.u16(offset + 8),
            method = data.u16(offset + 10),
            crc32 = data.u32(offset + 16),
            compressedSize = data.u32(offset + 20),
            uncompressedSize = data.u32(offset + 24),
            externalAttributes = data.u32(offset + 38),
            localHeaderOffset = data.u32(offset + 42),
        )
    return Checked.Pass(CentralEntry(entry, next))
}

private fun locateData(
    bytes: ByteArray,
    entry: ZipEntry,
    limit: Int,
): Checked<DataRange> {
    val data = littleEndian(bytes)
    val offset = entry.localHeaderOffset
    if (offset + LOCAL_HEADER_BYTES > limit) return corrupt("Local header out of range")
    val header = offset.toInt()
    if (data.u32(header) != LOCAL_FILE_HEADER) return corrupt("Bad local header")
    val nameLength = data.u16(header + 26)
    val nameStart = header + LOCAL_HEADER_BYTES
    if (nameStart + nameLength > bytes.size) return corrupt("Local header out of range")
    val localName = bytes.copyOfRange(nameStart, nameStart + nameLength)
    if (data.u16(header + 8) != entry.method || !localName.contentEquals(entry.nameBytes)) {
        return corrupt("Local header does not match the central directory")
    }
    val start = nameStart.toLong() + nameLength + data.u16(header + 28)
    val end = start + entry.compressedSize
    if (end > limit) return corrupt("Entry data out of range")
    return Checked.Pass(DataRange(offset, end))
}

private fun hasOverlap(ranges: List<DataRange>): Boolean {
    val ordered = ranges.sortedBy { it.start }
    return ordered.zipWithNext().any { (previous, current) -> current.start < previous.end }
}

/** Parses the ZIP structure strictly. Container rules are applied by the caller. */
internal fun readZipEntries(bytes: ByteArray): Checked<List<ZipEntry>> {
    val directory = findCentralDirectory(bytes).getOrReturn { return it }
    if (directory.entryCount > MAX_ENTRIES) {
        return fail(PackageErrorCode.E_PKG_TOO_MANY_FILES, "Package has ${directory.entryCount} entries")
    }
    val entries = mutableListOf<ZipEntry>()
    val ranges = mutableListOf<DataRange>()
    var cursor = directory.offset
    repeat(directory.entryCount) {
        val central = readCentralEntry(bytes, cursor).getOrReturn { return it }
        val range = locateData(bytes, central.entry, directory.offset).getOrReturn { return it }
        ranges += range
        entries += central.entry.copy(dataStart = (range.end - central.entry.compressedSize).toInt(), dataEnd = range.end.toInt())
        cursor = central.next
    }
    if (cursor != directory.offset + directory.size) return corrupt("Central directory size mismatch")
    if (hasOverlap(ranges)) return corrupt("Entries overlap")
    return Checked.Pass(entries)
}
