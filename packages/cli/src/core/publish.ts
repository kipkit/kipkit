import { readFile, stat } from 'node:fs/promises';
import { join } from 'node:path';
import {
  compareVersions,
  sha256Hex,
  validatePackage,
  validateRegistryApp,
  type PackageWarning,
  type RegistryApp,
  type ValidatedPackage,
} from '@kipkit/manifest';
import QRCode from 'qrcode';
import { writeFileAtomic } from './atomic-file.ts';
import type { CoreContext } from './context.ts';
import { CoreError } from './errors.ts';
import { renderInstallPage } from './install-page.ts';
import { packDirectory } from './pack.ts';
import { newCode, readRegistryApps, writeCatalog } from './registry.ts';
import { resolveTarget, type NamedTarget } from './targets.ts';

export interface PublishResult {
  code: string;
  id: string;
  version: string;
  target: string;
  link?: string;
  isNewApp: boolean;
  listed: boolean;
  /** Findings that do not block (docs/specs/package-format.md#publish-time-host-check). */
  warnings: PackageWarning[];
}

async function loadPackage(context: CoreContext, source: string, key?: string): Promise<Buffer> {
  const stats = await stat(source).catch(() => undefined);
  if (stats === undefined) throw new CoreError('E_INVALID_ARGUMENT', `Not found: ${source}`);
  if (stats.isDirectory())
    return (await packDirectory(context, source, key === undefined ? {} : { key })).bytes;
  return readFile(source);
}

function checkAgainstPublished(published: RegistryApp, validated: ValidatedPackage): void {
  if (published.signature.publicKey !== validated.signature.publicKey) {
    throw new CoreError(
      'E_KEY_MISMATCH',
      `${validated.manifest.id} was published with another author key`,
    );
  }
  if (compareVersions(validated.manifest.version, published.manifest.version) <= 0) {
    throw new CoreError(
      'E_DOWNGRADE',
      `Version must be greater than ${published.manifest.version}`,
      {
        hint: 'Bump "version" in manifest.json',
      },
    );
  }
}

async function installPageQr(target: NamedTarget, code: string): Promise<string | undefined> {
  if (target.baseUrl === undefined) return undefined;
  return QRCode.toString(`${target.baseUrl}/i/${code}`, { type: 'svg', margin: 1 });
}

/**
 * Publishes a folder or `.kip` to a configured folder target: package, icon,
 * metadata (written last) and install page. The code is kept across versions.
 */
export async function publish(
  context: CoreContext,
  /** [listed] false keeps the app out of the catalog; undefined keeps what the registry had (listed for a new app). */
  options: { source: string; targetName: string; key?: string; listed?: boolean },
): Promise<PublishResult> {
  const target = await resolveTarget(context, options.targetName);
  const bytes = await loadPackage(context, options.source, options.key);
  const validated = validatePackage(bytes);
  if (!validated.ok) throw new CoreError(validated.error.code, validated.error.message);
  const { manifest, files, signature } = validated.value;
  const apps = await readRegistryApps(target.path);
  const published = apps.find((app) => app.manifest.id === manifest.id);
  if (published) checkAgainstPublished(published, validated.value);
  const code = published?.code ?? newCode(new Set(apps.map((app) => app.code)));
  const packageUrl = `packages/${manifest.id}/${manifest.version}.kip`;
  const listed = options.listed ?? published?.listed ?? true;
  const metadata = validateRegistryApp({
    protocol: 1,
    code,
    manifest,
    size: bytes.length,
    sha256: sha256Hex(bytes),
    packageUrl,
    iconUrl: `apps/${code}/icon.png`,
    ...(listed ? {} : { listed: false }),
    signature,
    publishedAt: new Date().toISOString(),
  });
  if (!metadata.ok)
    throw new CoreError('E_INTERNAL', `Metadata failed its schema: ${metadata.error}`);
  await writeFileAtomic(join(target.path, packageUrl), bytes);
  await writeFileAtomic(
    join(target.path, 'apps', code, 'icon.png'),
    files.get(manifest.icon) ?? new Uint8Array(),
  );
  const qrSvg = await installPageQr(target, code);
  const page = renderInstallPage({ manifest, code, ...(qrSvg ? { qrSvg } : {}) });
  await writeFileAtomic(join(target.path, 'i', code, 'index.html'), page);
  await writeFileAtomic(
    join(target.path, 'apps', `${code}.json`),
    `${JSON.stringify(metadata.value, null, 2)}\n`,
  );
  await writeCatalog(target.path);
  return {
    code,
    id: manifest.id,
    version: manifest.version,
    target: target.name,
    isNewApp: published === undefined,
    listed,
    warnings: validated.value.warnings,
    ...(target.baseUrl ? { link: `${target.baseUrl}/i/${code}` } : {}),
  };
}
