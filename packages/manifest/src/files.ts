import { MAX_UNCOMPRESSED_BYTES } from './container.ts';
import type { Manifest } from './generated/manifest.ts';
import { checkUndeclaredHosts, type HostFindings } from './hosts.ts';
import { checkIcon } from './icon.ts';
import { listManifestErrors, referencedPaths } from './manifest.ts';
import { checkPath, duplicateKey } from './paths.ts';
import type { PackageError, PackageWarning } from './result.ts';
import { MAX_ENTRIES } from './zip-reader.ts';

const MANIFEST_PATH = 'manifest.json';
const RESERVED_PREFIX = '_kipkit/';

function pathErrors(paths: string[]): PackageError[] {
  const errors: PackageError[] = [];
  const seen = new Set<string>();
  for (const path of paths) {
    const checked = checkPath(path);
    if (!checked.ok) errors.push(checked.error);
    if (path.toLowerCase().startsWith(RESERVED_PREFIX)) {
      errors.push({
        code: 'E_PKG_BAD_PATH',
        message: `_kipkit/ is reserved for kipkit pack: ${path}`,
      });
    }
    const key = duplicateKey(path);
    if (seen.has(key)) errors.push({ code: 'E_PKG_DUPLICATE', message: `Duplicate path: ${path}` });
    seen.add(key);
  }
  return errors;
}

function sizeErrors(files: ReadonlyMap<string, Uint8Array>): PackageError[] {
  const errors: PackageError[] = [];
  if (files.size >= MAX_ENTRIES) {
    errors.push({
      code: 'E_PKG_TOO_MANY_FILES',
      message: `${String(files.size)} files; the limit is 4999`,
    });
  }
  const total = [...files.values()].reduce((sum, content) => sum + content.length, 0);
  if (total > MAX_UNCOMPRESSED_BYTES) {
    errors.push({ code: 'E_PKG_TOO_LARGE', message: 'Files add up to more than 100 MiB' });
  }
  return errors;
}

function parseManifest(content: Uint8Array): unknown {
  try {
    return JSON.parse(new TextDecoder('utf-8', { fatal: true, ignoreBOM: true }).decode(content));
  } catch {
    return undefined;
  }
}

function manifestErrors(files: ReadonlyMap<string, Uint8Array>): PackageError[] {
  const content = files.get(MANIFEST_PATH);
  if (content === undefined)
    return [{ code: 'E_PKG_MISSING_FILE', message: 'manifest.json is missing' }];
  const parsed = parseManifest(content);
  if (parsed === undefined)
    return [{ code: 'E_MANIFEST_INVALID', message: 'manifest.json is not valid JSON' }];
  const invalid = listManifestErrors(parsed).map((message) => ({
    code: 'E_MANIFEST_INVALID' as const,
    message,
  }));
  if (invalid.length > 0) return invalid;
  const manifest = parsed as Manifest;
  const missing = referencedPaths(manifest)
    .filter((path) => !files.has(path))
    .map((path) => ({ code: 'E_PKG_MISSING_FILE' as const, message: `Missing file: ${path}` }));
  const iconContent = files.get(manifest.icon);
  const icon = iconContent === undefined ? undefined : checkIcon(iconContent);
  return icon && !icon.ok ? [...missing, icon.error] : missing;
}

function hostFindings(files: ReadonlyMap<string, Uint8Array>): HostFindings {
  const content = files.get(MANIFEST_PATH);
  const parsed = content === undefined ? undefined : parseManifest(content);
  if (parsed === undefined || listManifestErrors(parsed).length > 0)
    return { errors: [], warnings: [] };
  return checkUndeclaredHosts(files, parsed as Manifest);
}

/**
 * Every rule a folder must meet before `kipkit pack` (one slot is kept for the signature).
 * Empty when the folder can be packed.
 */
export function listFileErrors(files: ReadonlyMap<string, Uint8Array>): PackageError[] {
  return [
    ...sizeErrors(files),
    ...pathErrors([...files.keys()]),
    ...manifestErrors(files),
    ...hostFindings(files).errors,
  ];
}

/** Findings that do not block `kipkit pack` (docs/specs/package-format.md#publish-time-host-check). */
export function listFileWarnings(files: ReadonlyMap<string, Uint8Array>): PackageWarning[] {
  return hostFindings(files).warnings;
}
