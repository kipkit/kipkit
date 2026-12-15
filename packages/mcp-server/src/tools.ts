import { writeFile } from 'node:fs/promises';
import { join } from 'node:path';
import {
  defaultPackageName,
  displayCode,
  listAuthorKeys,
  listTargets,
  packDirectory,
  publish,
  runDoctor,
  validateTarget,
  type CoreContext,
} from '@kipkit/cli/core';
import { resolveInWorkspace } from './workspace.ts';

// docs/specs/mcp-server.md#security-rules (rule 6)
const MAX_THIRD_PARTY_TEXT = 200;

export interface ToolEnvironment {
  context: CoreContext;
  roots: () => Promise<string[]>;
}

/** Text that came from a package or registry: truncated and returned only as data. */
function untrusted(text: string): string {
  return text.slice(0, MAX_THIRD_PARTY_TEXT);
}

export async function status({ context }: ToolEnvironment) {
  const keys = await listAuthorKeys(context);
  const targets = await listTargets(context);
  const adb = (await runDoctor(context)).find((check) => check.name === 'adb');
  return {
    authorKey: keys.find((key) => key.isDefault)?.fingerprint ?? null,
    targets: targets.map((target) => ({ name: target.name, url: target.baseUrl ?? null })),
    adbAvailable: adb?.isOk ?? false,
  };
}

export async function validate(environment: ToolEnvironment, args: { path: string }) {
  const path = await resolveInWorkspace(await environment.roots(), args.path);
  const report = await validateTarget(path);
  return {
    ok: report.isValid,
    errors: report.errors.map((error) => ({ code: error.code, message: untrusted(error.message) })),
    warnings: report.warnings.map((warning) => ({
      code: warning.code,
      message: untrusted(warning.message),
    })),
    ...(report.manifest
      ? {
          app: {
            id: report.manifest.id,
            version: report.manifest.version,
            name: untrusted(report.manifest.name),
          },
        }
      : {}),
  };
}

export async function pack(
  environment: ToolEnvironment,
  args: { dir: string; out?: string | undefined },
) {
  const roots = await environment.roots();
  const directory = await resolveInWorkspace(roots, args.dir);
  const packed = await packDirectory(environment.context, directory);
  const file = await resolveInWorkspace(
    roots,
    args.out ?? join(directory, '..', defaultPackageName(packed.manifest)),
  );
  await writeFile(file, packed.bytes);
  return {
    file,
    id: packed.manifest.id,
    version: packed.manifest.version,
    size: packed.size,
    sha256: packed.sha256,
    fingerprint: packed.fingerprint,
  };
}

export async function publishApp(
  environment: ToolEnvironment,
  args: { path: string; target: string; listed?: boolean | undefined },
) {
  const source = await resolveInWorkspace(await environment.roots(), args.path);
  const result = await publish(environment.context, {
    source,
    targetName: args.target,
    ...(args.listed === undefined ? {} : { listed: args.listed }),
  });
  return {
    code: displayCode(result.code),
    id: result.id,
    version: result.version,
    target: result.target,
    url: result.link ?? null,
    isNewApp: result.isNewApp,
    warnings: result.warnings.map((warning) => ({
      code: warning.code,
      message: untrusted(warning.message),
    })),
  };
}
