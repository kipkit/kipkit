import { readFile, stat } from 'node:fs/promises';
import {
  listFileErrors,
  listFileWarnings,
  validatePackage,
  type Manifest,
  type PackageError,
  type PackageWarning,
} from '@kipkit/manifest';
import { CoreError } from './errors.ts';
import { readProjectFiles } from './project-files.ts';

export interface ValidationReport {
  kind: 'directory' | 'package';
  isValid: boolean;
  errors: PackageError[];
  /** Findings that do not block (docs/specs/package-format.md#publish-time-host-check). */
  warnings: PackageWarning[];
  manifest?: Manifest;
}

function manifestOf(files: ReadonlyMap<string, Uint8Array>): Manifest {
  return JSON.parse(Buffer.from(files.get('manifest.json') ?? '').toString('utf8')) as Manifest;
}

async function validateDirectory(directory: string): Promise<ValidationReport> {
  const files = await readProjectFiles(directory);
  const errors = listFileErrors(files);
  const warnings = listFileWarnings(files);
  if (errors.length > 0) return { kind: 'directory', isValid: false, errors, warnings };
  return { kind: 'directory', isValid: true, errors, warnings, manifest: manifestOf(files) };
}

async function validatePackageFile(path: string): Promise<ValidationReport> {
  const result = validatePackage(await readFile(path));
  if (!result.ok) return { kind: 'package', isValid: false, errors: [result.error], warnings: [] };
  const { manifest, warnings } = result.value;
  return { kind: 'package', isValid: true, errors: [], warnings, manifest };
}

/**
 * Validates an app folder (every error) or a `.kip` file (the first error, in the
 * order of docs/specs/package-format.md#validation-order).
 */
export async function validateTarget(path: string): Promise<ValidationReport> {
  const stats = await stat(path).catch(() => undefined);
  if (stats === undefined) throw new CoreError('E_INVALID_ARGUMENT', `Not found: ${path}`);
  return stats.isDirectory() ? validateDirectory(path) : validatePackageFile(path);
}
