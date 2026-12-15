import { cp, mkdir, mkdtemp, readFile, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { sha256Hex, validatePackage } from '@kipkit/manifest';
import { beforeEach, describe, expect, it } from 'vitest';
import type { CoreContext } from '../src/core/context.ts';
import { createAuthorKey } from '../src/core/keys.ts';
import { publish } from '../src/core/publish.ts';
import { initRegistry } from '../src/core/registry.ts';
import { checkRegistry } from '../src/core/registry-check.ts';
import { memorySecretStore } from '../src/core/secret-store.ts';
import { addTarget } from '../src/core/targets.ts';

const FIXTURES = new URL('../../../fixtures/packages/', import.meta.url);

let context: CoreContext;
let registryDir: string;

beforeEach(async () => {
  const workDir = await mkdtemp(join(tmpdir(), 'kipkit-check-test-'));
  context = { configDir: join(workDir, 'config'), secrets: memorySecretStore() };
  registryDir = join(workDir, 'registry');
  await initRegistry(registryDir, 'Test registry');
  await addTarget(context, { name: 'local', path: registryDir });
  await createAuthorKey(context);
});

async function publishMinimal(): Promise<string> {
  const app = join(registryDir, '..', 'app');
  await cp(new URL('valid/minimal/src/', FIXTURES), app, { recursive: true });
  const { code } = await publish(context, { source: app, targetName: 'local' });
  return code;
}

async function addFixtureToRegistry(name: string): Promise<void> {
  const bytes = await readFile(fileURLToPath(new URL(`${name}/package.kip`, FIXTURES)));
  const validated = validatePackage(bytes, { checkHosts: false });
  if (!validated.ok) throw new Error(validated.error.message);
  const { manifest, signature } = validated.value;
  const packageUrl = `packages/${manifest.id}/${manifest.version}.kip`;
  await mkdir(join(registryDir, 'packages', manifest.id), { recursive: true });
  await writeFile(join(registryDir, packageUrl), bytes);
  const metadata = {
    protocol: 1,
    code: 'ABCDEF',
    manifest,
    size: bytes.length,
    sha256: sha256Hex(bytes),
    packageUrl,
    signature,
    publishedAt: new Date().toISOString(),
  };
  await mkdir(join(registryDir, 'apps'), { recursive: true });
  await writeFile(join(registryDir, 'apps', 'ABCDEF.json'), JSON.stringify(metadata));
}

describe('registry check', () => {
  it('accepts what publish wrote', async () => {
    await publishMinimal();

    const report = await checkRegistry(registryDir);

    expect(report).toMatchObject({ apps: 1, packages: 1, problems: [], warnings: [] });
  });

  it('SEC-CLI-04: reports a package that is not what its metadata describes', async () => {
    await publishMinimal();
    await writeFile(
      join(registryDir, 'packages', 'dev.kipkit.fixtures.minimal', '1.0.0.kip'),
      await readFile(fileURLToPath(new URL('valid/full-manifest/package.kip', FIXTURES))),
    );

    const report = await checkRegistry(registryDir);

    expect(report.problems.map((problem) => problem.code)).toEqual(['E_INTEGRITY']);
  });

  it('SEC-CLI-04: fails on a package that mentions an undeclared host, or only warns when asked', async () => {
    await addFixtureToRegistry('invalid/undeclared-host');

    const failing = await checkRegistry(registryDir);
    const warning = await checkRegistry(registryDir, { hosts: 'warn' });

    expect(failing.problems.map((problem) => problem.code)).toEqual(['E_UNDECLARED_HOST']);
    expect(warning.problems).toEqual([]);
    expect(warning.warnings[0]?.message).toContain('collect.tracker-example.io');
  });

  it('SEC-CLI-04: a host that is only mentioned is a warning even in strict mode', async () => {
    await addFixtureToRegistry('valid/mentioned-host-string');

    const report = await checkRegistry(registryDir);

    expect(report.problems).toEqual([]);
    expect(report.warnings.map((warning) => warning.code)).toEqual([
      'W_UNDECLARED_HOST',
      'W_UNDECLARED_HOST',
    ]);
  });

  it('refuses a folder that is not a registry', async () => {
    await expect(checkRegistry(join(registryDir, '..'))).rejects.toMatchObject({
      code: 'E_INVALID_ARGUMENT',
    });
  });
});
