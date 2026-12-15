import { mkdir, readdir, writeFile } from 'node:fs/promises';
import { basename, dirname, join, resolve } from 'node:path';
import type { Manifest } from '@kipkit/manifest';
import { CoreError } from './errors.ts';
import { scaffoldFiles } from './scaffold.ts';
import { loadScaffoldAssets } from './scaffold-assets.ts';

export type { TemplateName } from './scaffold.ts';

export interface NewProjectOptions {
  directory: string;
  template?: string;
  id?: string;
  name?: string;
}

async function ensureEmpty(directory: string): Promise<void> {
  const entries = await readdir(directory).catch(() => []);
  if (entries.length > 0) throw new CoreError('E_INVALID_ARGUMENT', `${directory} is not empty`);
  await mkdir(directory, { recursive: true });
}

/** `kipkit new`: an empty folder becomes a runnable app with manifest, icon and SDK. */
export async function createProject(options: NewProjectOptions): Promise<Manifest> {
  const { manifest, files } = scaffoldFiles(await loadScaffoldAssets(options.template), {
    folderName: basename(resolve(options.directory)),
    template: options.template,
    id: options.id,
    name: options.name,
  });
  await ensureEmpty(options.directory);
  for (const [file, content] of files) {
    const target = join(options.directory, file);
    await mkdir(dirname(target), { recursive: true });
    await writeFile(target, content);
  }
  return manifest;
}
