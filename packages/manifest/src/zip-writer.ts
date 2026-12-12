import { constants, crc32, deflateRawSync } from 'node:zlib';

// docs/specs/package-format.md#deterministic-packing
const STORED_EXTENSIONS = new Set(['png', 'jpg', 'jpeg', 'webp', 'woff2', 'zip']);
const DOS_DATE_1980_01_01 = (1 << 5) | 1;
const DOS_TIME_MIDNIGHT = 0;
const FLAG_UTF8 = 0x0800;
const VERSION = 20;
const METHOD_STORE = 0;
const METHOD_DEFLATE = 8;

/** One ZIP entry exactly as it will be written; `data` is already compressed. */
export interface RawZipEntry {
  nameBytes: Uint8Array;
  method: number;
  flags: number;
  crc32: number;
  uncompressedSize: number;
  externalAttributes: number;
  data: Uint8Array;
}

function localHeader(entry: RawZipEntry): Buffer {
  const header = Buffer.alloc(30);
  header.writeUInt32LE(0x04034b50, 0);
  header.writeUInt16LE(VERSION, 4);
  header.writeUInt16LE(entry.flags, 6);
  header.writeUInt16LE(entry.method, 8);
  header.writeUInt16LE(DOS_TIME_MIDNIGHT, 10);
  header.writeUInt16LE(DOS_DATE_1980_01_01, 12);
  header.writeUInt32LE(entry.crc32, 14);
  header.writeUInt32LE(entry.data.length, 18);
  header.writeUInt32LE(entry.uncompressedSize, 22);
  header.writeUInt16LE(entry.nameBytes.length, 26);
  return Buffer.concat([header, entry.nameBytes]);
}

function centralHeader(entry: RawZipEntry, localOffset: number): Buffer {
  const header = Buffer.alloc(46);
  header.writeUInt32LE(0x02014b50, 0);
  header.writeUInt16LE(VERSION, 4);
  header.writeUInt16LE(VERSION, 6);
  header.writeUInt16LE(entry.flags, 8);
  header.writeUInt16LE(entry.method, 10);
  header.writeUInt16LE(DOS_TIME_MIDNIGHT, 12);
  header.writeUInt16LE(DOS_DATE_1980_01_01, 14);
  header.writeUInt32LE(entry.crc32, 16);
  header.writeUInt32LE(entry.data.length, 20);
  header.writeUInt32LE(entry.uncompressedSize, 24);
  header.writeUInt16LE(entry.nameBytes.length, 28);
  header.writeUInt32LE(entry.externalAttributes, 38);
  header.writeUInt32LE(localOffset, 42);
  return Buffer.concat([header, entry.nameBytes]);
}

function endRecord(entryCount: number, directorySize: number, directoryOffset: number): Buffer {
  const record = Buffer.alloc(22);
  record.writeUInt32LE(0x06054b50, 0);
  record.writeUInt16LE(entryCount, 8);
  record.writeUInt16LE(entryCount, 10);
  record.writeUInt32LE(directorySize, 12);
  record.writeUInt32LE(directoryOffset, 16);
  return record;
}

/** Serialises entries in the given order with no extra fields or comments. */
export function encodeZip(entries: readonly RawZipEntry[]): Buffer {
  const parts: Buffer[] = [];
  const central: Buffer[] = [];
  let offset = 0;
  for (const entry of entries) {
    const header = localHeader(entry);
    central.push(centralHeader(entry, offset));
    parts.push(header, Buffer.from(entry.data));
    offset += header.length + entry.data.length;
  }
  const directory = Buffer.concat(central);
  return Buffer.concat([...parts, directory, endRecord(entries.length, directory.length, offset)]);
}

function isStored(path: string): boolean {
  const extension = path.slice(path.lastIndexOf('.') + 1).toLowerCase();
  return STORED_EXTENSIONS.has(extension);
}

/** Builds the entry `kipkit pack` writes for one file. */
export function fileEntry(path: string, content: Uint8Array): RawZipEntry {
  const method = isStored(path) ? METHOD_STORE : METHOD_DEFLATE;
  const data =
    method === METHOD_STORE
      ? content
      : deflateRawSync(content, { level: constants.Z_BEST_COMPRESSION });
  return {
    nameBytes: Buffer.from(path, 'utf8'),
    method,
    flags: FLAG_UTF8,
    crc32: crc32(content),
    uncompressedSize: content.length,
    externalAttributes: 0,
    data,
  };
}

/** Deterministic ZIP of the given files: sorted by UTF-8 path, fixed timestamps. */
export function packFiles(files: ReadonlyMap<string, Uint8Array>): Buffer {
  const paths = [...files.keys()].sort((a, b) => Buffer.compare(Buffer.from(a), Buffer.from(b)));
  return encodeZip(paths.map((path) => fileEntry(path, files.get(path) ?? new Uint8Array())));
}
