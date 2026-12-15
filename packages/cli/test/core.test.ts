import { cp, mkdtemp, readdir, readFile, stat, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { validatePackage } from '@kipkit/manifest';
import { beforeEach, describe, expect, it } from 'vitest';
import {
  createAuthorKey,
  exportAuthorKey,
  importAuthorKey,
  listAuthorKeys,
} from '../src/core/keys.ts';
import { packDirectory } from '../src/core/pack.ts';
import { memorySecretStore } from '../src/core/secret-store.ts';
import { validateTarget } from '../src/core/validate.ts';
import type { CoreContext } from '../src/core/context.ts';

const FIXTURE_APP = new URL('../../../fixtures/packages/valid/full-manifest/src/', import.meta.url);

let context: CoreContext;
let workDir: string;

beforeEach(async () => {
  workDir = await mkdtemp(join(tmpdir(), 'kipkit-cli-test-'));
  context = { configDir: join(workDir, 'config'), secrets: memorySecretStore() };
});

async function copyFixtureApp(): Promise<string> {
  const appDir = join(workDir, 'app');
  await cp(FIXTURE_APP, appDir, { recursive: true });
  return appDir;
}

async function filesContaining(directory: string, needles: string[]): Promise<string[]> {
  const entries = await readdir(directory, { recursive: true, withFileTypes: true }).catch(
    () => [],
  );
  const hits: string[] = [];
  for (const entry of entries.filter((candidate) => candidate.isFile())) {
    const content = await readFile(join(entry.parentPath, entry.name)).catch(() => Buffer.alloc(0));
    if (needles.some((needle) => content.includes(needle))) hits.push(entry.name);
  }
  return hits;
}

async function tempEntriesChangedSince(startedAt: number): Promise<string[]> {
  const names = await readdir(tmpdir());
  const changed: string[] = [];
  for (const name of names) {
    const stats = await stat(join(tmpdir(), name)).catch(() => undefined);
    if (stats && stats.mtimeMs >= startedAt) changed.push(join(tmpdir(), name));
  }
  return changed;
}

describe('author keys', () => {
  it('SEC-CLI-01: leaves no key material in the config or temp directories', async () => {
    const startedAt = Date.now() - 1000;
    const info = await createAuthorKey(context);
    const seed = Buffer.from(
      context.secrets.get(`author-key:${info.publicKey}`) ?? '',
      'base64url',
    );
    const needles = [seed.toString('base64url'), seed.toString('hex'), seed.toString('base64')];
    const scanned = [context.configDir, ...(await tempEntriesChangedSince(startedAt))];
    const hits = await Promise.all(scanned.map((directory) => filesContaining(directory, needles)));
    expect(hits.flat()).toEqual([]);
  });

  it('restores an exported key only with the right passphrase', async () => {
    const info = await createAuthorKey(context);
    const backup = await exportAuthorKey(context, 'correct horse battery');
    const other: CoreContext = { configDir: join(workDir, 'other'), secrets: memorySecretStore() };
    await expect(importAuthorKey(other, backup, 'wrong passphrase')).rejects.toMatchObject({
      code: 'E_INVALID_ARGUMENT',
    });
    await importAuthorKey(other, backup, 'correct horse battery');
    expect((await listAuthorKeys(other)).map((key) => key.publicKey)).toEqual([info.publicKey]);
  });
});

describe('pack', () => {
  it('SEC-CLI-03: packing the same folder twice gives byte-identical files', async () => {
    await createAuthorKey(context);
    const appDir = await copyFixtureApp();
    const first = await packDirectory(context, appDir);
    const second = await packDirectory(context, appDir);
    expect(second.bytes.equals(first.bytes)).toBe(true);
    expect(validatePackage(first.bytes).ok).toBe(true);
  });

  it('refuses to pack without an author key', async () => {
    await expect(packDirectory(context, await copyFixtureApp())).rejects.toMatchObject({
      code: 'E_NO_AUTHOR_KEY',
    });
  });
});

const UNDECLARED_HOST_APP = new URL(
  '../../../fixtures/packages/invalid/undeclared-host/src/',
  import.meta.url,
);

describe('undeclared hosts', () => {
  it('SEC-PKG-15: validate lists the host with file and line, and pack refuses', async () => {
    await createAuthorKey(context);
    const appDir = join(workDir, 'leaky');
    await cp(UNDECLARED_HOST_APP, appDir, { recursive: true });

    const report = await validateTarget(appDir);
    const packed = packDirectory(context, appDir);

    expect(report.errors.map((error) => error.code)).toEqual(['E_UNDECLARED_HOST']);
    expect(report.errors[0]?.message).toContain('index.html:5: collect.tracker-example.io');
    await expect(packed).rejects.toMatchObject({ code: 'E_UNDECLARED_HOST' });
  });

  it('SEC-PKG-15: a host that is only mentioned is a warning; validate and pack still succeed', async () => {
    await createAuthorKey(context);
    const appDir = join(workDir, 'mentions');
    await cp(
      new URL('../../../fixtures/packages/valid/mentioned-host-string/src/', import.meta.url),
      appDir,
      {
        recursive: true,
      },
    );

    const report = await validateTarget(appDir);
    const packed = await packDirectory(context, appDir);

    expect(report.isValid).toBe(true);
    expect(report.warnings.map((warning) => warning.code)).toEqual([
      'W_UNDECLARED_HOST',
      'W_UNDECLARED_HOST',
    ]);
    expect(report.warnings[0]?.message).toContain('index.html:4: help.tracker-example.io');
    expect(packed.warnings).toEqual(report.warnings);
  });
});

describe('validate', () => {
  it('lists every error of a folder, not just the first', async () => {
    const appDir = await copyFixtureApp();
    const manifest = JSON.parse(await readFile(join(appDir, 'manifest.json'), 'utf8')) as Record<
      string,
      unknown
    >;
    await writeFile(
      join(appDir, 'manifest.json'),
      JSON.stringify({ ...manifest, name: '', permissions: ['camera'], icon: 'missing.png' }),
    );
    const report = await validateTarget(appDir);
    expect(report.errors.length).toBeGreaterThanOrEqual(2);
    expect(report.errors.every((error) => error.code === 'E_MANIFEST_INVALID')).toBe(true);
  });
});
