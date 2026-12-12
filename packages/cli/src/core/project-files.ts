import { lstat, readdir, readFile } from 'node:fs/promises';
import { join } from 'node:path';
import { CoreError } from './errors.ts';

/** Names `kipkit pack` leaves out: dotfiles and dot-directories (`.git`, `.DS_Store`…). */
function isIgnored(name: string): boolean {
  return name.startsWith('.');
}

async function collect(
  root: string,
  prefix: string,
  files: Map<string, Uint8Array>,
): Promise<void> {
  for (const entry of await readdir(join(root, prefix), { withFileTypes: true })) {
    if (isIgnored(entry.name)) continue;
    const path = prefix === '' ? entry.name : `${prefix}/${entry.name}`;
    if (entry.isDirectory()) {
      await collect(root, path, files);
      continue;
    }
    if (!entry.isFile()) {
      throw new CoreError(
        'E_PKG_BAD_ENTRY',
        `Symlinks and special files cannot be packed: ${path}`,
      );
    }
    files.set(path, await readFile(join(root, path)));
  }
}

/** Reads a built app folder as package files, keyed by `/`-separated relative path. */
export async function readProjectFiles(directory: string): Promise<Map<string, Uint8Array>> {
  const stats = await lstat(directory).catch(() => undefined);
  if (!stats?.isDirectory())
    throw new CoreError('E_INVALID_ARGUMENT', `Not a directory: ${directory}`);
  const files = new Map<string, Uint8Array>();
  await collect(directory, '', files);
  return files;
}
