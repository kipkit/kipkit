import { createHash } from 'node:crypto';
import { cp, mkdtemp, readFile, writeFile } from 'node:fs/promises';
import type { Server } from 'node:http';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { validateRegistryApp, validateRegistryCatalog } from '@kipkit/manifest';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import type { CoreContext } from '../src/core/context.ts';
import { createAuthorKey } from '../src/core/keys.ts';
import { publish } from '../src/core/publish.ts';
import { initRegistry } from '../src/core/registry.ts';
import { memorySecretStore } from '../src/core/secret-store.ts';
import { serveRegistry } from '../src/core/serve.ts';
import { addTarget } from '../src/core/targets.ts';

const FIXTURE_APP = new URL('../../../fixtures/packages/valid/minimal/src/', import.meta.url);

let context: CoreContext;
let workDir: string;
let registryDir: string;
let server: Server | undefined;

beforeEach(async () => {
  workDir = await mkdtemp(join(tmpdir(), 'kipkit-registry-test-'));
  context = { configDir: join(workDir, 'config'), secrets: memorySecretStore() };
  registryDir = join(workDir, 'registry');
  await initRegistry(registryDir, 'Test registry');
  await addTarget(context, { name: 'local', path: registryDir });
  await createAuthorKey(context);
});

afterEach(() => {
  server?.close();
  server = undefined;
});

async function copyApp(): Promise<string> {
  const appDir = join(workDir, 'app');
  await cp(FIXTURE_APP, appDir, { recursive: true });
  return appDir;
}

async function startServer(): Promise<string> {
  const served = await serveRegistry(registryDir, 0);
  server = served.server;
  return served.url;
}

describe('publish to a folder target', () => {
  it('SEC-PKG-15: refuses a folder or a package that mentions an undeclared host, publishing nothing', async () => {
    const leaky = new URL('../../../fixtures/packages/invalid/undeclared-host/', import.meta.url);
    const appDir = join(workDir, 'leaky');
    await cp(new URL('src/', leaky), appDir, { recursive: true });

    await expect(publish(context, { source: appDir, targetName: 'local' })).rejects.toMatchObject({
      code: 'E_UNDECLARED_HOST',
    });
    await expect(
      publish(context, {
        source: fileURLToPath(new URL('package.kip', leaky)),
        targetName: 'local',
      }),
    ).rejects.toMatchObject({ code: 'E_UNDECLARED_HOST' });
    await expect(readFile(join(registryDir, 'apps.json'), 'utf8')).rejects.toMatchObject({
      code: 'ENOENT',
    });
  });

  it('SEC-CLI-02: refuses a target that is not configured', async () => {
    await expect(
      publish(context, { source: await copyApp(), targetName: 'elsewhere' }),
    ).rejects.toMatchObject({
      code: 'E_TARGET_UNKNOWN',
    });
  });

  it('publish → serve → metadata validates and the package SHA-256 matches', async () => {
    const { code } = await publish(context, { source: await copyApp(), targetName: 'local' });
    const base = await startServer();
    const metadataResponse = await fetch(`${base}/apps/${code}.json`);
    expect(metadataResponse.headers.get('cache-control')).toBe('no-cache');
    const metadata = validateRegistryApp(await metadataResponse.json());
    if (!metadata.ok) throw new Error(metadata.error);
    const packageBytes = Buffer.from(
      await (await fetch(`${base}/${metadata.value.packageUrl}`)).arrayBuffer(),
    );
    expect(createHash('sha256').update(packageBytes).digest('hex')).toBe(metadata.value.sha256);
    expect((await fetch(`${base}/i/${code}`)).status).toBe(200);
  });

  it('keeps the code across versions and refuses to republish the same version', async () => {
    const appDir = await copyApp();
    const first = await publish(context, { source: appDir, targetName: 'local' });
    await expect(publish(context, { source: appDir, targetName: 'local' })).rejects.toMatchObject({
      code: 'E_DOWNGRADE',
    });
    const manifestPath = join(appDir, 'manifest.json');
    const manifest = JSON.parse(await readFile(manifestPath, 'utf8')) as Record<string, unknown>;
    await writeFile(manifestPath, JSON.stringify({ ...manifest, version: '1.0.1' }));
    const second = await publish(context, { source: appDir, targetName: 'local' });
    expect(second.code).toBe(first.code);
    expect(second.isNewApp).toBe(false);
  });

  it('lists published apps in apps.json; unlisted stays installable and keeps its choice', async () => {
    const appDir = await copyApp();
    const { code } = await publish(context, { source: appDir, targetName: 'local' });
    const base = await startServer();
    const listed = validateRegistryCatalog(await (await fetch(`${base}/apps.json`)).json());
    if (!listed.ok) throw new Error(listed.error);
    expect(listed.value.apps.map((app) => app.code)).toEqual([code]);

    const manifestPath = join(appDir, 'manifest.json');
    const manifest = JSON.parse(await readFile(manifestPath, 'utf8')) as Record<string, unknown>;
    await writeFile(manifestPath, JSON.stringify({ ...manifest, version: '1.0.1' }));
    await publish(context, { source: appDir, targetName: 'local', listed: false });
    await writeFile(manifestPath, JSON.stringify({ ...manifest, version: '1.0.2' }));
    const third = await publish(context, { source: appDir, targetName: 'local' });
    expect(third.listed).toBe(false);
    const catalog = JSON.parse(await readFile(join(registryDir, 'apps.json'), 'utf8')) as {
      apps: unknown[];
    };
    expect(catalog.apps).toEqual([]);
    expect((await fetch(`${base}/apps/${code}.json`)).status).toBe(200);
  });
});

describe('serve', () => {
  it.each([
    '/../config/config.json',
    '/%2e%2e/config/config.json',
    '/apps/..%2f..%2fconfig/config.json',
  ])('does not serve files outside the registry: %s', async (path) => {
    const base = await startServer();
    const response = await fetch(`${base}${path}`);
    expect(response.status).toBe(404);
  });
});
