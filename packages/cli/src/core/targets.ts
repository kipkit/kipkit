import { resolve } from 'node:path';
import { loadConfig, saveConfig, type FolderTarget } from './config.ts';
import type { CoreContext } from './context.ts';
import { CoreError } from './errors.ts';
import { isRegistry } from './registry.ts';

const TARGET_NAME = /^[a-z0-9][a-z0-9-]{0,31}$/;
const BASE_URL = /^https:\/\/[^/?#\s]+(\/[^?#\s]*[^/?#\s])?$|^http:\/\/127\.0\.0\.1:\d{1,5}$/;

export interface NamedTarget extends FolderTarget {
  name: string;
}

/** Registers a folder registry as a publish target. docs/specs/cli.md#publish-targets */
export async function addTarget(
  context: CoreContext,
  options: { name: string; path: string; baseUrl?: string },
): Promise<NamedTarget> {
  if (!TARGET_NAME.test(options.name)) {
    throw new CoreError('E_INVALID_ARGUMENT', 'Target names use a-z, 0-9 and "-" (max 32)');
  }
  if (options.baseUrl !== undefined && !BASE_URL.test(options.baseUrl)) {
    throw new CoreError(
      'E_INVALID_ARGUMENT',
      'The public URL must be https:// without a trailing slash',
    );
  }
  const path = resolve(options.path);
  if (!(await isRegistry(path))) {
    throw new CoreError('E_INVALID_ARGUMENT', `${path} is not a registry`, {
      hint: `Run \`kipkit registry init ${options.path} --name <name>\` first`,
    });
  }
  const target: FolderTarget = {
    type: 'folder',
    path,
    ...(options.baseUrl ? { baseUrl: options.baseUrl } : {}),
  };
  const config = await loadConfig(context.configDir);
  await saveConfig(context.configDir, {
    ...config,
    targets: { ...config.targets, [options.name]: target },
  });
  return { name: options.name, ...target };
}

export async function listTargets(context: CoreContext): Promise<NamedTarget[]> {
  const { targets } = await loadConfig(context.configDir);
  return Object.entries(targets).map(([name, target]) => ({ name, ...target }));
}

export async function removeTarget(context: CoreContext, name: string): Promise<void> {
  const config = await loadConfig(context.configDir);
  if (!(name in config.targets)) throw new CoreError('E_TARGET_UNKNOWN', `Unknown target: ${name}`);
  const targets = Object.fromEntries(
    Object.entries(config.targets).filter(([key]) => key !== name),
  );
  await saveConfig(context.configDir, { ...config, targets });
}

/** Only configured names are accepted, so nobody can invent a destination. SEC-CLI-02 */
export async function resolveTarget(context: CoreContext, name: string): Promise<NamedTarget> {
  const target = (await listTargets(context)).find((candidate) => candidate.name === name);
  if (target === undefined) {
    throw new CoreError('E_TARGET_UNKNOWN', `Unknown target: ${name}`, {
      hint: 'See `kipkit targets list`',
    });
  }
  return target;
}
