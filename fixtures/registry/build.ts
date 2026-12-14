import { mkdir, readdir, readFile, rm, writeFile } from 'node:fs/promises';
import { dirname } from 'node:path';
import { fileURLToPath } from 'node:url';
import { packFiles, sha256Hex, validatePackage, type PackageSignature } from '@kipkit/manifest';
import { renderInstallPage } from '../../packages/cli/src/core/install-page.ts';
import { signFiles, type Files } from '../packages/signing.ts';

const REGISTRY_DIR = new URL('./', import.meta.url);
const SOURCE_DIR = new URL('../packages/valid/minimal/src/', import.meta.url);
const KEY_FILE = new URL('../keys/TEST-ONLY-author-a.json', import.meta.url);
const APP_CODE = 'K7Q2XM';
const PUBLISHED_AT = '2026-01-01T00:00:00.000Z';
const MAX_METADATA_BYTES = 64 * 1024;

interface Metadata {
  protocol: number;
  code: string;
  manifest: Record<string, unknown>;
  size: number;
  sha256: string;
  packageUrl: string;
  iconUrl: string;
  signature: PackageSignature;
  publishedAt: string;
  [extra: string]: unknown;
}

interface Case {
  directory: string;
  expected: Record<string, unknown>;
  registry?: Record<string, unknown>;
  metadata?: (published: Metadata) => Metadata;
  isComplete?: boolean;
}

async function readTree(root: URL, prefix = ''): Promise<Files> {
  const files: Files = new Map();
  for (const entry of await readdir(new URL(prefix, root), { withFileTypes: true })) {
    const path = `${prefix}${entry.name}`;
    if (entry.isDirectory()) {
      for (const [nested, content] of await readTree(root, `${path}/`)) files.set(nested, content);
    } else {
      files.set(path, await readFile(new URL(path, root)));
    }
  }
  return files;
}

async function writeTreeFile(directory: URL, path: string, content: string | Uint8Array) {
  const target = new URL(path, directory);
  await mkdir(dirname(fileURLToPath(target)), { recursive: true });
  await writeFile(target, content);
}

function json(value: unknown): string {
  return `${JSON.stringify(value, null, 2)}\n`;
}

async function buildPublished() {
  const key = JSON.parse(await readFile(KEY_FILE, 'utf8')) as { seed: string };
  const bytes = packFiles(
    signFiles(await readTree(SOURCE_DIR), Buffer.from(key.seed, 'base64url')),
  );
  const validated = validatePackage(bytes);
  if (!validated.ok) throw new Error(`Fixture package is invalid: ${validated.error.message}`);
  const { manifest, files, signature } = validated.value;
  const packageUrl = `packages/${manifest.id}/${manifest.version}.kip`;
  const metadata: Metadata = {
    protocol: 1,
    code: APP_CODE,
    manifest: manifest,
    size: bytes.length,
    sha256: sha256Hex(bytes),
    packageUrl,
    iconUrl: `apps/${APP_CODE}/icon.png`,
    signature,
    publishedAt: PUBLISHED_AT,
  };
  const icon = files.get(manifest.icon) ?? new Uint8Array();
  return { metadata, bytes, icon, manifest, packageUrl };
}

const published = await buildPublished();
const validRegistry = { protocol: 1, name: 'Fixture registry', mode: 'static' };
const appExpected = { appCode: APP_CODE, ok: false };

const cases: Case[] = [
  {
    directory: 'valid/',
    isComplete: true,
    expected: {
      appCode: APP_CODE,
      ok: true,
      id: published.manifest.id,
      version: published.manifest.version,
    },
  },
  {
    directory: 'invalid/oversized-metadata/',
    expected: { ...appExpected, error: 'E_REGISTRY_TOO_LARGE', spec: 'SEC-REG-03' },
    metadata: (metadata) => ({ ...metadata, padding: 'x'.repeat(MAX_METADATA_BYTES) }),
  },
  {
    directory: 'invalid/http-package-url/',
    expected: { ...appExpected, error: 'E_REGISTRY_INVALID' },
    metadata: (metadata) => ({
      ...metadata,
      packageUrl: `http://registry.test/${metadata.packageUrl}`,
    }),
  },
  {
    directory: 'invalid/unsupported-protocol/',
    expected: { ...appExpected, error: 'E_REGISTRY_PROTOCOL' },
    registry: { ...validRegistry, protocol: 2 },
  },
  {
    directory: 'invalid/oversized-package/',
    expected: { ...appExpected, error: 'E_REGISTRY_TOO_LARGE', spec: 'SEC-REG-04' },
    metadata: (metadata) => ({ ...metadata, size: published.bytes.length - 1 }),
  },
  {
    directory: 'invalid/bad-sha256/',
    expected: { ...appExpected, error: 'E_INTEGRITY', spec: 'SEC-REG-05' },
    metadata: (metadata) => ({ ...metadata, sha256: sha256Hex(Buffer.from('another package')) }),
  },
  {
    directory: 'invalid/manifest-mismatch/',
    expected: { ...appExpected, error: 'E_METADATA_MISMATCH', spec: 'SEC-REG-06' },
    metadata: (metadata) => ({
      ...metadata,
      manifest: { ...metadata.manifest, name: 'Another name' },
    }),
  },
];

for (const entry of cases) {
  const directory = new URL(entry.directory, REGISTRY_DIR);
  const metadata = entry.metadata ? entry.metadata(published.metadata) : published.metadata;
  await rm(new URL('apps/', directory), { recursive: true, force: true });
  await writeTreeFile(directory, 'kipkit-registry.json', json(entry.registry ?? validRegistry));
  await writeTreeFile(directory, `apps/${APP_CODE}.json`, json(metadata));
  await writeTreeFile(directory, published.packageUrl, published.bytes);
  await writeTreeFile(directory, 'expected.json', `${JSON.stringify(entry.expected)}\n`);
  if (entry.isComplete) {
    await writeTreeFile(directory, `apps/${APP_CODE}/icon.png`, published.icon);
    const catalogEntry = {
      code: APP_CODE,
      id: published.manifest.id,
      name: published.manifest.name,
      version: published.manifest.version,
      ...(published.manifest.description ? { description: published.manifest.description } : {}),
      iconUrl: `apps/${APP_CODE}/icon.png`,
    };
    await writeTreeFile(directory, 'apps.json', json({ protocol: 1, apps: [catalogEntry] }));
    const page = renderInstallPage({ manifest: published.manifest, code: APP_CODE });
    await writeTreeFile(directory, `i/${APP_CODE}/index.html`, page);
  }
}
