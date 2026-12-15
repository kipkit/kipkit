import {
  computeDigest,
  createSignature,
  listFileErrors,
  listFileWarnings,
  packFiles,
  sha256Hex,
  SIGNATURE_PATH,
  validatePackage,
  type Manifest,
  type PackageWarning,
} from '@kipkit/manifest';
import type { CoreContext } from './context.ts';
import { CoreError } from './errors.ts';
import { loadSigningKey } from './keys.ts';
import { readProjectFiles } from './project-files.ts';

export interface PackedPackage {
  bytes: Buffer;
  manifest: Manifest;
  size: number;
  sha256: string;
  fingerprint: string;
  /** Findings that do not block (docs/specs/package-format.md#publish-time-host-check). */
  warnings: PackageWarning[];
}

export interface PackOptions {
  key?: string;
}

/** Validates a folder, signs it with the author key and builds the deterministic `.kip`. */
export async function packDirectory(
  context: CoreContext,
  directory: string,
  options: PackOptions = {},
): Promise<PackedPackage> {
  const files = await readProjectFiles(directory);
  const errors = listFileErrors(files);
  if (errors.length > 0) {
    const [first] = errors;
    throw new CoreError(
      first?.code ?? 'E_MANIFEST_INVALID',
      first?.message ?? 'Invalid app folder',
      {
        details: errors,
      },
    );
  }
  const manifest = JSON.parse(
    Buffer.from(files.get('manifest.json') ?? '').toString('utf8'),
  ) as Manifest;
  const { info, seed } = await loadSigningKey(context, options.key);
  const signature = createSignature(manifest, computeDigest(files), seed);
  const bytes = packFiles(
    new Map([...files, [SIGNATURE_PATH, Buffer.from(JSON.stringify(signature))]]),
  );
  const check = validatePackage(bytes);
  if (!check.ok)
    throw new CoreError('E_INTERNAL', `Packed file failed validation: ${check.error.code}`);
  return {
    bytes,
    manifest,
    size: bytes.length,
    sha256: sha256Hex(bytes),
    fingerprint: info.fingerprint,
    warnings: listFileWarnings(files),
  };
}

export function defaultPackageName(manifest: Manifest): string {
  return `${manifest.id}-${manifest.version}.kip`;
}
