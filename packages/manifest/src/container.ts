import { crc32, inflateRawSync } from 'node:zlib';
import { checkPath, checkReservedPath, duplicateKey } from './paths.ts';
import { fail, ok, type Result } from './result.ts';
import { readZipEntries, type ZipEntry } from './zip-reader.ts';

// docs/specs/package-format.md#zip-container-rules
export const MAX_PACKAGE_BYTES = 50 * 1024 * 1024;
export const MAX_UNCOMPRESSED_BYTES = 100 * 1024 * 1024;
const MAX_COMPRESSION_RATIO = 100;
const METHOD_STORE = 0;
const METHOD_DEFLATE = 8;
const FLAG_ENCRYPTED = 0x0001;
const FLAG_STRONG_ENCRYPTION = 0x0040;
const FILE_TYPE_MASK = 0o170000;
const REGULAR_FILE = 0o100000;
const DIRECTORY = 0o040000;

const utf8 = new TextDecoder('utf-8', { fatal: true, ignoreBOM: true });

interface NamedEntry {
  path: string;
  isDirectory: boolean;
  entry: ZipEntry;
}

function decodeName(entry: ZipEntry): Result<NamedEntry> {
  let name: string;
  try {
    name = utf8.decode(entry.nameBytes);
  } catch {
    return fail('E_PKG_BAD_PATH', 'Path is not valid UTF-8');
  }
  const isDirectory = name.endsWith('/');
  return ok({ path: isDirectory ? name.slice(0, -1) : name, isDirectory, entry });
}

function checkHeader(entry: ZipEntry): Result<ZipEntry> {
  if ((entry.flags & (FLAG_ENCRYPTED | FLAG_STRONG_ENCRYPTION)) !== 0) {
    return fail('E_PKG_ENCRYPTED', 'Encrypted entries are not allowed');
  }
  if (entry.method !== METHOD_STORE && entry.method !== METHOD_DEFLATE) {
    return fail('E_PKG_COMPRESSION', `Compression method ${String(entry.method)} is not allowed`);
  }
  return ok(entry);
}

function checkType({ path, isDirectory, entry }: NamedEntry): Result<string> {
  const fileType = (entry.externalAttributes >>> 16) & FILE_TYPE_MASK;
  const expectedType = isDirectory ? DIRECTORY : REGULAR_FILE;
  if (fileType !== 0 && fileType !== expectedType) {
    return fail('E_PKG_BAD_ENTRY', `Symlinks and special files are not allowed: ${path}`);
  }
  if (isDirectory && entry.uncompressedSize !== 0) {
    return fail('E_PKG_BAD_ENTRY', `Directory entry with content: ${path}`);
  }
  return ok(path);
}

function checkEntries(entries: ZipEntry[]): Result<NamedEntry[]> {
  const seen = new Set<string>();
  const named: NamedEntry[] = [];
  for (const entry of entries) {
    const header = checkHeader(entry);
    if (!header.ok) return header;
    const decoded = decodeName(entry);
    if (!decoded.ok) return decoded;
    const { path, isDirectory } = decoded.value;
    const checks = [
      checkPath(path),
      checkReservedPath(path, isDirectory),
      checkType(decoded.value),
    ];
    const failed = checks.find((check) => !check.ok);
    if (failed) return failed;
    const key = duplicateKey(decoded.value.isDirectory ? `${path}/` : path);
    if (seen.has(key)) return fail('E_PKG_DUPLICATE', `Duplicate path: ${path}`);
    seen.add(key);
    named.push(decoded.value);
  }
  return ok(named);
}

function inflate(entry: ZipEntry, budget: number): Result<Uint8Array> {
  if (entry.method === METHOD_STORE) {
    if (entry.data.length > budget)
      return fail('E_PKG_TOO_LARGE', 'Package expands beyond 100 MiB');
    return ok(entry.data);
  }
  try {
    return ok(inflateRawSync(entry.data, { maxOutputLength: Math.max(budget, 1) }));
  } catch (error) {
    if (error instanceof RangeError)
      return fail('E_PKG_TOO_LARGE', 'Package expands beyond 100 MiB');
    return fail('E_PKG_CORRUPT', 'Invalid deflate data');
  }
}

function extractEntry(named: NamedEntry, budget: number): Result<Uint8Array> {
  const { entry, path } = named;
  const content = inflate(entry, budget);
  if (!content.ok) return content;
  if (content.value.length > budget)
    return fail('E_PKG_TOO_LARGE', 'Package expands beyond 100 MiB');
  if (content.value.length > MAX_COMPRESSION_RATIO * Math.max(entry.data.length, 1)) {
    return fail('E_PKG_ZIP_BOMB', `Compression ratio above 100:1: ${path}`);
  }
  if (content.value.length !== entry.uncompressedSize || crc32(content.value) !== entry.crc32) {
    return fail('E_PKG_CORRUPT', `Size or CRC mismatch: ${path}`);
  }
  return ok(content.value);
}

/**
 * Applies the ZIP container rules and returns the package files by path.
 * Total size is enforced while inflating, never trusted from headers.
 */
export function extractPackage(bytes: Uint8Array): Result<Map<string, Uint8Array>> {
  if (bytes.length > MAX_PACKAGE_BYTES) return fail('E_PKG_TOO_LARGE', 'Package is over 50 MiB');
  const entries = readZipEntries(bytes);
  if (!entries.ok) return entries;
  const named = checkEntries(entries.value);
  if (!named.ok) return named;
  const files = new Map<string, Uint8Array>();
  let remaining = MAX_UNCOMPRESSED_BYTES;
  for (const entry of named.value.filter((candidate) => !candidate.isDirectory)) {
    const content = extractEntry(entry, remaining);
    if (!content.ok) return content;
    remaining -= content.value.length;
    files.set(entry.path, content.value);
  }
  return ok(files);
}
