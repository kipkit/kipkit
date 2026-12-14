import { randomInt } from 'node:crypto';
import { readdir, readFile, stat } from 'node:fs/promises';
import { join } from 'node:path';
import {
  validateRegistryApp,
  validateRegistryCatalog,
  type RegistryApp,
  type RegistryCatalog,
} from '@kipkit/manifest';
import { writeFileAtomic } from './atomic-file.ts';
import { CoreError } from './errors.ts';

// docs/specs/registry-protocol.md
export const REGISTRY_FILE = 'kipkit-registry.json';
export const CATALOG_FILE = 'apps.json';
const PROTOCOL = 1;
const CODE_ALPHABET = '0123456789ABCDEFGHJKMNPQRSTVWXYZ';
const CODE_LENGTH = 6;

export interface RegistryDescription {
  protocol: 1;
  name: string;
  mode: 'static';
  contact?: string;
}

/** Creates an empty static registry in `folder`. */
export async function initRegistry(folder: string, name: string): Promise<RegistryDescription> {
  if (await isRegistry(folder)) {
    throw new CoreError('E_INVALID_ARGUMENT', `${folder} already holds a registry`);
  }
  const description: RegistryDescription = { protocol: PROTOCOL, name, mode: 'static' };
  await writeFileAtomic(join(folder, REGISTRY_FILE), `${JSON.stringify(description, null, 2)}\n`);
  return description;
}

export async function isRegistry(folder: string): Promise<boolean> {
  return (await stat(join(folder, REGISTRY_FILE)).catch(() => undefined))?.isFile() ?? false;
}

/** Every app metadata file in the registry, validated against the schema. */
export async function readRegistryApps(folder: string): Promise<RegistryApp[]> {
  const names = await readdir(join(folder, 'apps')).catch(() => []);
  const apps: RegistryApp[] = [];
  for (const name of names.filter((candidate) => candidate.endsWith('.json'))) {
    const parsed: unknown = JSON.parse(await readFile(join(folder, 'apps', name), 'utf8'));
    const app = validateRegistryApp(parsed);
    if (!app.ok)
      throw new CoreError('E_INTERNAL', `Registry file apps/${name} is invalid: ${app.error}`);
    apps.push(app.value);
  }
  return apps;
}

/** Rewrites `apps.json` from the listed apps (docs/specs/registry-protocol.md#appsjson-catalog). */
export async function writeCatalog(folder: string): Promise<RegistryCatalog> {
  const listed = (await readRegistryApps(folder))
    .filter((app) => app.listed !== false)
    .sort((a, b) => a.manifest.name.localeCompare(b.manifest.name));
  const catalog = validateRegistryCatalog({
    protocol: PROTOCOL,
    apps: listed.map((app) => ({
      code: app.code,
      id: app.manifest.id,
      name: app.manifest.name,
      version: app.manifest.version,
      ...(app.manifest.description ? { description: app.manifest.description } : {}),
      ...(app.iconUrl ? { iconUrl: app.iconUrl } : {}),
    })),
  });
  if (!catalog.ok) throw new CoreError('E_INTERNAL', `Catalog failed its schema: ${catalog.error}`);
  await writeFileAtomic(join(folder, CATALOG_FILE), `${JSON.stringify(catalog.value, null, 2)}\n`);
  return catalog.value;
}

/** A new random Crockford Base32 code not used in the registry. */
export function newCode(usedCodes: ReadonlySet<string>): string {
  for (;;) {
    const code = Array.from({ length: CODE_LENGTH }, () =>
      CODE_ALPHABET.charAt(randomInt(CODE_ALPHABET.length)),
    ).join('');
    if (!usedCodes.has(code)) return code;
  }
}

/** `K7Q2XM` → `K7Q-2XM`. */
export function displayCode(code: string): string {
  return `${code.slice(0, 3)}-${code.slice(3)}`;
}
