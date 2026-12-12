import { fail, ok, type Result } from './result.ts';

// APPNOTE.TXT record signatures and fixed sizes
const END_OF_CENTRAL_DIRECTORY = 0x06054b50;
const CENTRAL_DIRECTORY_HEADER = 0x02014b50;
const LOCAL_FILE_HEADER = 0x04034b50;
const END_RECORD_BYTES = 22;
const CENTRAL_HEADER_BYTES = 46;
const LOCAL_HEADER_BYTES = 30;
const MAX_COMMENT_BYTES = 0xffff;
const ZIP64_MARKER_16 = 0xffff;
const ZIP64_MARKER_32 = 0xffffffff;

// docs/specs/package-format.md#zip-container-rules
export const MAX_ENTRIES = 5000;

/** One central directory entry with its still-compressed data. */
export interface ZipEntry {
  nameBytes: Uint8Array;
  flags: number;
  method: number;
  crc32: number;
  compressedSize: number;
  uncompressedSize: number;
  externalAttributes: number;
  localHeaderOffset: number;
  data: Uint8Array;
}

interface CentralDirectory {
  offset: number;
  size: number;
  entryCount: number;
}

const corrupt = (message: string) => fail('E_PKG_CORRUPT', message);

function view(bytes: Uint8Array): DataView {
  return new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
}

function findCentralDirectory(bytes: Uint8Array): Result<CentralDirectory> {
  const data = view(bytes);
  const lowest = Math.max(0, bytes.length - END_RECORD_BYTES - MAX_COMMENT_BYTES);
  for (let offset = bytes.length - END_RECORD_BYTES; offset >= lowest; offset--) {
    if (data.getUint32(offset, true) !== END_OF_CENTRAL_DIRECTORY) continue;
    if (offset + END_RECORD_BYTES + data.getUint16(offset + 20, true) !== bytes.length) continue;
    const isSingleDisk =
      data.getUint16(offset + 4, true) === 0 && data.getUint16(offset + 6, true) === 0;
    const diskEntries = data.getUint16(offset + 8, true);
    const entryCount = data.getUint16(offset + 10, true);
    const size = data.getUint32(offset + 12, true);
    const directoryOffset = data.getUint32(offset + 16, true);
    if (!isSingleDisk || diskEntries !== entryCount) return corrupt('Multi-disk ZIP');
    if (entryCount === ZIP64_MARKER_16 || directoryOffset === ZIP64_MARKER_32) {
      return corrupt('ZIP64 is not supported');
    }
    if (directoryOffset + size !== offset) return corrupt('Central directory is not contiguous');
    return ok({ offset: directoryOffset, size, entryCount });
  }
  return corrupt('End of central directory not found');
}

function readCentralEntry(bytes: Uint8Array, offset: number): Result<ZipEntry & { next: number }> {
  const data = view(bytes);
  if (offset + CENTRAL_HEADER_BYTES > bytes.length) return corrupt('Truncated central directory');
  if (data.getUint32(offset, true) !== CENTRAL_DIRECTORY_HEADER) {
    return corrupt('Bad central directory header');
  }
  const nameLength = data.getUint16(offset + 28, true);
  const extraLength = data.getUint16(offset + 30, true);
  const commentLength = data.getUint16(offset + 32, true);
  const next = offset + CENTRAL_HEADER_BYTES + nameLength + extraLength + commentLength;
  if (next > bytes.length) return corrupt('Truncated central directory entry');
  const nameStart = offset + CENTRAL_HEADER_BYTES;
  return ok({
    nameBytes: bytes.subarray(nameStart, nameStart + nameLength),
    flags: data.getUint16(offset + 8, true),
    method: data.getUint16(offset + 10, true),
    crc32: data.getUint32(offset + 16, true),
    compressedSize: data.getUint32(offset + 20, true),
    uncompressedSize: data.getUint32(offset + 24, true),
    externalAttributes: data.getUint32(offset + 38, true),
    localHeaderOffset: data.getUint32(offset + 42, true),
    data: new Uint8Array(0),
    next,
  });
}

function sameBytes(left: Uint8Array, right: Uint8Array): boolean {
  return left.length === right.length && left.every((byte, index) => byte === right[index]);
}

interface DataRange {
  start: number;
  end: number;
}

function locateData(bytes: Uint8Array, entry: ZipEntry, limit: number): Result<DataRange> {
  const data = view(bytes);
  const offset = entry.localHeaderOffset;
  if (offset + LOCAL_HEADER_BYTES > limit) return corrupt('Local header out of range');
  if (data.getUint32(offset, true) !== LOCAL_FILE_HEADER) return corrupt('Bad local header');
  const nameLength = data.getUint16(offset + 26, true);
  const extraLength = data.getUint16(offset + 28, true);
  const nameStart = offset + LOCAL_HEADER_BYTES;
  const localName = bytes.subarray(nameStart, nameStart + nameLength);
  if (data.getUint16(offset + 8, true) !== entry.method || !sameBytes(localName, entry.nameBytes)) {
    return corrupt('Local header does not match the central directory');
  }
  const start = nameStart + nameLength + extraLength;
  const end = start + entry.compressedSize;
  if (end > limit) return corrupt('Entry data out of range');
  return ok({ start: offset, end });
}

function hasOverlap(ranges: DataRange[]): boolean {
  const ordered = [...ranges].sort((a, b) => a.start - b.start);
  return ordered.some((range, index) => index > 0 && range.start < (ordered[index - 1]?.end ?? 0));
}

/** Parses the ZIP structure strictly. Container rules are applied by the caller. */
export function readZipEntries(bytes: Uint8Array): Result<ZipEntry[]> {
  const directory = findCentralDirectory(bytes);
  if (!directory.ok) return directory;
  const { offset, entryCount } = directory.value;
  if (entryCount > MAX_ENTRIES) {
    return fail('E_PKG_TOO_MANY_FILES', `Package has ${String(entryCount)} entries`);
  }
  const entries: ZipEntry[] = [];
  const ranges: DataRange[] = [];
  let cursor = offset;
  for (let index = 0; index < entryCount; index++) {
    const entry = readCentralEntry(bytes, cursor);
    if (!entry.ok) return entry;
    const { next, ...fields } = entry.value;
    const range = locateData(bytes, fields, offset);
    if (!range.ok) return range;
    ranges.push(range.value);
    entries.push({
      ...fields,
      data: bytes.subarray(range.value.end - fields.compressedSize, range.value.end),
    });
    cursor = next;
  }
  if (cursor !== offset + directory.value.size) return corrupt('Central directory size mismatch');
  if (hasOverlap(ranges)) return corrupt('Entries overlap');
  return ok(entries);
}
