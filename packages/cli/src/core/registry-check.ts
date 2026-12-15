import { readdir, readFile } from 'node:fs/promises';
import { join, relative, resolve } from 'node:path';
import {
  checkUndeclaredHosts,
  sha256Hex,
  validatePackage,
  validateRegistryApp,
  type PackageError,
  type RegistryApp,
} from '@kipkit/manifest';
import { CoreError } from './errors.ts';
import { isRegistry } from './registry.ts';

// docs/specs/registry-protocol.md#checking-a-registry
const LOCAL_PACKAGE_PREFIX = 'packages/';
const PACKAGE_EXTENSION = '.kip';

type Finding = Pick<PackageError, 'message'> & { code: string };

export interface RegistryCheck {
  apps: number;
  packages: number;
  problems: PackageError[];
  /**
   * Hosts that are only mentioned (`W_UNDECLARED_HOST`), plus, when `hosts` is `warn`, the loaded ones (`E_UNDECLARED_HOST`):
   * reported, but they do not fail the check.
   */
  warnings: Finding[];
}

export interface RegistryCheckOptions {
  hosts?: 'error' | 'warn';
}

function canonicalJson(value: unknown): string {
  if (Array.isArray(value)) return `[${value.map(canonicalJson).join(',')}]`;
  if (value !== null && typeof value === 'object') {
    const entries = Object.entries(value).sort(([a], [b]) => (a < b ? -1 : 1));
    return `{${entries.map(([key, item]) => `${JSON.stringify(key)}:${canonicalJson(item)}`).join(',')}}`;
  }
  return JSON.stringify(value);
}

type AppFile = { app: RegistryApp } | { problem: PackageError };

async function readApp(folder: string, file: string): Promise<AppFile> {
  const path = `apps/${file}`;
  try {
    const parsed: unknown = JSON.parse(await readFile(join(folder, path), 'utf8'));
    const app = validateRegistryApp(parsed);
    if (!app.ok)
      return { problem: { code: 'E_MANIFEST_INVALID', message: `${path}: ${app.error}` } };
    if (`${app.value.code}.json` !== file) {
      return {
        problem: { code: 'E_METADATA_MISMATCH', message: `${path}: the file name is not the code` },
      };
    }
    return { app: app.value };
  } catch {
    return { problem: { code: 'E_MANIFEST_INVALID', message: `${path}: not valid JSON` } };
  }
}

interface PackageFindings {
  problems: PackageError[];
  warnings: Finding[];
}

function packageProblems(app: RegistryApp, bytes: Uint8Array): PackageFindings {
  const where = `apps/${app.code}.json`;
  if (bytes.length !== app.size || sha256Hex(bytes) !== app.sha256) {
    return {
      problems: [
        { code: 'E_INTEGRITY', message: `${where}: the package differs from its size or SHA-256` },
      ],
      warnings: [],
    };
  }
  const validated = validatePackage(bytes, { checkHosts: false });
  if (!validated.ok) {
    return {
      problems: [
        { code: validated.error.code, message: `${app.packageUrl}: ${validated.error.message}` },
      ],
      warnings: [],
    };
  }
  const { manifest, signature, files } = validated.value;
  const findings = checkUndeclaredHosts(files, manifest);
  const prefixed = <T extends Finding>(list: T[]): T[] =>
    list.map((item) => ({ ...item, message: `${app.packageUrl}: ${item.message}` }));
  const isSame =
    canonicalJson(manifest) === canonicalJson(app.manifest) &&
    canonicalJson(signature) === canonicalJson(app.signature);
  const mismatch: PackageError[] = isSame
    ? []
    : [
        {
          code: 'E_METADATA_MISMATCH',
          message: `${where}: the package manifest or signature differs`,
        },
      ];
  return {
    problems: [...mismatch, ...prefixed(findings.errors)],
    warnings: prefixed(findings.warnings),
  };
}

async function checkApp(
  folder: string,
  app: RegistryApp,
  checked: Set<string>,
): Promise<PackageFindings> {
  const where = `apps/${app.code}.json`;
  const path = resolve(folder, app.packageUrl);
  if (!app.packageUrl.startsWith(LOCAL_PACKAGE_PREFIX) || relative(folder, path).startsWith('..')) {
    return {
      problems: [
        { code: 'E_PKG_BAD_PATH', message: `${where}: packageUrl is not a file of this registry` },
      ],
      warnings: [],
    };
  }
  checked.add(path);
  const bytes = await readFile(path).catch(() => undefined);
  if (bytes === undefined) {
    return {
      problems: [
        { code: 'E_PKG_MISSING_FILE', message: `${where}: ${app.packageUrl} does not exist` },
      ],
      warnings: [],
    };
  }
  return packageProblems(app, bytes);
}

/** Older versions that no app metadata points at: still signed and well-formed, but they predate today's host rule. */
async function checkOlderPackages(
  folder: string,
  checked: Set<string>,
): Promise<{ packages: number; problems: PackageError[] }> {
  const found = await readdir(join(folder, 'packages'), { recursive: true }).catch(() => []);
  const problems: PackageError[] = [];
  let packages = 0;
  for (const name of found.filter((entry) => entry.endsWith(PACKAGE_EXTENSION))) {
    const path = resolve(folder, 'packages', name);
    if (checked.has(path)) continue;
    packages += 1;
    const result = validatePackage(await readFile(path), { checkHosts: false });
    if (!result.ok) {
      problems.push({
        code: result.error.code,
        message: `packages/${name}: ${result.error.message}`,
      });
    }
  }
  return { packages, problems };
}

/**
 * Re-validates every package of a registry folder: container, schema, signature and the publish-time host rule for the
 * current version of each app, plus its metadata (size, SHA-256, manifest and signature copies). Older versions get the
 * same checks except the host rule. Hosts that are only mentioned are always warnings.
 */
export async function checkRegistry(
  folder: string,
  options: RegistryCheckOptions = {},
): Promise<RegistryCheck> {
  if (!(await isRegistry(folder))) {
    throw new CoreError(
      'E_INVALID_ARGUMENT',
      `${folder} is not a registry (no kipkit-registry.json)`,
    );
  }
  const files = (await readdir(join(folder, 'apps')).catch(() => [])).filter((name) =>
    name.endsWith('.json'),
  );
  const checked = new Set<string>();
  const problems: PackageError[] = [];
  const mentioned: Finding[] = [];
  let apps = 0;
  for (const file of files) {
    const read = await readApp(folder, file);
    if ('problem' in read) {
      problems.push(read.problem);
      continue;
    }
    apps += 1;
    const found = await checkApp(folder, read.app, checked);
    problems.push(...found.problems);
    mentioned.push(...found.warnings);
  }
  const older = await checkOlderPackages(folder, checked);
  const all = [...problems, ...older.problems];
  const isHost = ({ code }: PackageError): boolean => code === 'E_UNDECLARED_HOST';
  const warns = options.hosts === 'warn';
  return {
    apps,
    packages: checked.size + older.packages,
    problems: warns ? all.filter((problem) => !isHost(problem)) : all,
    warnings: [...(warns ? all.filter(isHost) : []), ...mentioned],
  };
}
