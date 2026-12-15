import { extractPackage } from './container.ts';
import type { Manifest } from './generated/manifest.ts';
import { checkUndeclaredHosts } from './hosts.ts';
import { checkIcon } from './icon.ts';
import { referencedPaths, validateManifest } from './manifest.ts';
import { fail, ok, type PackageWarning, type Result } from './result.ts';
import {
  computeDigest,
  fingerprint,
  parseSignature,
  SIGNATURE_PATH,
  verifySignature,
  type PackageSignature,
} from './signature.ts';

const MANIFEST_PATH = 'manifest.json';

/** A package that passed every container, manifest and signature rule. */
export interface ValidatedPackage {
  manifest: Manifest;
  files: Map<string, Uint8Array>;
  signature: PackageSignature;
  fingerprint: string;
  /** Findings that do not block (docs/specs/package-format.md#publish-time-host-check). Empty when the host check is skipped. */
  warnings: PackageWarning[];
}

function parseJson(content: Uint8Array): unknown {
  try {
    return JSON.parse(new TextDecoder('utf-8', { fatal: true, ignoreBOM: true }).decode(content));
  } catch {
    return undefined;
  }
}

function readManifest(files: Map<string, Uint8Array>): Result<Manifest> {
  const content = files.get(MANIFEST_PATH);
  if (content === undefined) return fail('E_PKG_MISSING_FILE', 'manifest.json is missing');
  const parsed = parseJson(content);
  if (parsed === undefined) return fail('E_MANIFEST_INVALID', 'manifest.json is not valid JSON');
  const manifest = validateManifest(parsed);
  if (!manifest.ok) return manifest;
  const missing = referencedPaths(manifest.value).find((path) => !files.has(path));
  if (missing !== undefined) return fail('E_PKG_MISSING_FILE', `Missing file: ${missing}`);
  const icon = checkIcon(files.get(manifest.value.icon) ?? new Uint8Array());
  return icon.ok ? manifest : icon;
}

/**
 * Validates a `.kip` file: container rules, manifest, then signature.
 * Pin (TOFU) and downgrade checks need install state and belong to the caller.
 * `checkHosts: false` skips the publish-time host rule (docs/specs/package-format.md#publish-time-host-check).
 */
export function validatePackage(
  bytes: Uint8Array,
  options: { checkHosts?: boolean } = {},
): Result<ValidatedPackage> {
  const files = extractPackage(bytes);
  if (!files.ok) return files;
  const manifest = readManifest(files.value);
  if (!manifest.ok) return manifest;
  const signature = parseSignature(files.value.get(SIGNATURE_PATH));
  if (!signature.ok) return signature;
  const verified = verifySignature(signature.value, manifest.value, computeDigest(files.value));
  if (!verified.ok) return verified;
  const hosts =
    options.checkHosts === false
      ? { errors: [], warnings: [] }
      : checkUndeclaredHosts(files.value, manifest.value);
  const [undeclared] = hosts.errors;
  if (undeclared !== undefined) return { ok: false, error: undeclared };
  return ok({
    manifest: manifest.value,
    files: files.value,
    signature: verified.value,
    fingerprint: fingerprint(verified.value.publicKey),
    warnings: hosts.warnings,
  });
}
