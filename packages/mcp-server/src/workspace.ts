import { realpath } from 'node:fs/promises';
import { dirname, isAbsolute, relative, resolve } from 'node:path';
import { CoreError } from '@kipkit/cli/core';

async function realOrNearestParent(path: string): Promise<string> {
  const real = await realpath(path).catch(() => undefined);
  if (real !== undefined) return real;
  const parent = dirname(path);
  if (parent === path) return path;
  const realParent = await realOrNearestParent(parent);
  return resolve(realParent, relative(parent, path));
}

function isInside(root: string, path: string): boolean {
  const fromRoot = relative(root, path);
  return fromRoot === '' || (!fromRoot.startsWith('..') && !isAbsolute(fromRoot));
}

/**
 * Resolves a tool path against the first root and rejects anything outside every root,
 * symlinks included. docs/specs/mcp-server.md#security-rules (rule 4)
 */
export async function resolveInWorkspace(roots: readonly string[], path: string): Promise<string> {
  const [firstRoot] = roots;
  if (firstRoot === undefined) throw new CoreError('E_PATH_OUTSIDE_WORKSPACE', 'No workspace root');
  const candidate = await realOrNearestParent(resolve(firstRoot, path));
  const realRoots = await Promise.all(roots.map((root) => realOrNearestParent(root)));
  if (!realRoots.some((root) => isInside(root, candidate))) {
    throw new CoreError('E_PATH_OUTSIDE_WORKSPACE', `Path is outside the workspace: ${path}`);
  }
  return candidate;
}
