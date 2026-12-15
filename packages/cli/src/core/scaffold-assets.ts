import { readdir, readFile } from 'node:fs/promises';
import { stripTypeScriptTypes } from 'node:module';
import { assertTemplate, type ScaffoldAssets } from './scaffold.ts';

const TEMPLATES_DIR = new URL('../../templates/', import.meta.url);
const SDK_SOURCE_DIR = new URL('../../../sdk/src/', import.meta.url);
const TEXT_FILE = /\.(html|css|js)$/;

/** Reads the template and the SDK sources from the repository (Node only). */
export async function loadScaffoldAssets(template = 'vanilla'): Promise<ScaffoldAssets> {
  assertTemplate(template);
  const templateDir = new URL(`${template}/`, TEMPLATES_DIR);
  const templateFiles: Record<string, string | Uint8Array> = {};
  for (const file of await readdir(templateDir)) {
    const bytes = await readFile(new URL(file, templateDir));
    templateFiles[file] = TEXT_FILE.test(file) ? bytes.toString('utf8') : new Uint8Array(bytes);
  }
  const sdk: Record<string, string> = {};
  for (const file of await readdir(SDK_SOURCE_DIR)) {
    const source = await readFile(new URL(file, SDK_SOURCE_DIR), 'utf8');
    // Plain ES modules, so apps without a bundler can import the SDK.
    sdk[file.replace(/\.ts$/, '.js')] = stripTypeScriptTypes(source).replace(
      /(from '\.\/[\w-]+)\.ts'/g,
      "$1.js'",
    );
  }
  return { template: templateFiles, sdk };
}
