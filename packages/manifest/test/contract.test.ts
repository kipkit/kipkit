import { readdirSync, readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { validatePackage } from '../src/index.ts';

const PACKAGES_DIR = new URL('../../../fixtures/packages/', import.meta.url);

type Expected =
  { ok: true; id: string; version: string } | { ok: false; error: string; spec?: string };

interface FixtureCase {
  name: string;
  expected: Expected;
  bytes: Uint8Array;
}

function loadCases(group: 'valid' | 'invalid'): FixtureCase[] {
  const groupDir = new URL(`${group}/`, PACKAGES_DIR);
  return readdirSync(groupDir, { withFileTypes: true })
    .filter((entry) => entry.isDirectory())
    .map(({ name }) => ({
      name,
      expected: JSON.parse(
        readFileSync(new URL(`${name}/expected.json`, groupDir), 'utf8'),
      ) as Expected,
      bytes: readFileSync(new URL(`${name}/package.kip`, groupDir)),
    }));
}

function testName({ name, expected }: FixtureCase): string {
  return !expected.ok && expected.spec ? `${expected.spec}: ${name}` : name;
}

describe('contract fixtures: valid packages', () => {
  it.each(loadCases('valid').map((fixture) => [testName(fixture), fixture] as const))(
    '%s',
    (_, { expected, bytes }) => {
      const result = validatePackage(bytes);
      const outcome = result.ok
        ? { ok: true, id: result.value.manifest.id, version: result.value.manifest.version }
        : { ok: false, error: result.error.code };
      expect(outcome).toEqual(expected);
    },
  );
});

describe('contract fixtures: invalid packages', () => {
  it.each(loadCases('invalid').map((fixture) => [testName(fixture), fixture] as const))(
    '%s',
    (_, { expected, bytes }) => {
      const result = validatePackage(bytes);
      expect(result.ok ? 'accepted' : result.error.code).toBe(
        expected.ok ? 'accepted' : expected.error,
      );
    },
  );
});
