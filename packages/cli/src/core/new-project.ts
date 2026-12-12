import { copyFile, mkdir, readdir, readFile, writeFile } from 'node:fs/promises';
import { stripTypeScriptTypes } from 'node:module';
import { basename, join, resolve } from 'node:path';
import { validateManifest, type Manifest } from '@kipkit/manifest';
import { CoreError } from './errors.ts';

const TEMPLATES_DIR = new URL('../../templates/', import.meta.url);
const SDK_SOURCE_DIR = new URL('../../../sdk/src/', import.meta.url);
const SDK_TARGET = 'kipkit-sdk';
const TEMPLATES = ['vanilla'] as const;
const MAX_NAME_LENGTH = 40;

export type TemplateName = (typeof TEMPLATES)[number];

export interface NewProjectOptions {
  directory: string;
  template?: string;
  id?: string;
  name?: string;
}

function slug(text: string): string {
  const cleaned = text
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '');
  return /^[a-z]/.test(cleaned) ? cleaned : `app-${cleaned || 'new'}`;
}

function buildManifest(options: NewProjectOptions): Manifest {
  const folderName = basename(resolve(options.directory));
  const manifest = {
    manifestVersion: 1,
    id: options.id ?? `dev.local.${slug(folderName)}`,
    name: options.name ?? folderName.slice(0, MAX_NAME_LENGTH),
    version: '0.1.0',
    author: { name: 'Me' },
    icon: 'icon.png',
    minHostApi: 1,
    permissions: ['notifications'],
  };
  const checked = validateManifest(manifest);
  if (!checked.ok)
    throw new CoreError('E_INVALID_ARGUMENT', checked.error.message, {
      hint: 'Check --id and --name',
    });
  return checked.value;
}

async function ensureEmpty(directory: string): Promise<void> {
  const entries = await readdir(directory).catch(() => []);
  if (entries.length > 0) throw new CoreError('E_INVALID_ARGUMENT', `${directory} is not empty`);
  await mkdir(directory, { recursive: true });
}

function escapeHtml(text: string): string {
  return text.replace(/[&<>"']/g, (character) => `&#${String(character.charCodeAt(0))};`);
}

/** Copies the SDK as plain ES modules, so apps without a bundler can import it. */
async function copySdk(directory: string): Promise<void> {
  await mkdir(join(directory, SDK_TARGET));
  for (const file of await readdir(SDK_SOURCE_DIR)) {
    const source = await readFile(new URL(file, SDK_SOURCE_DIR), 'utf8');
    const javascript = stripTypeScriptTypes(source).replace(/(from '\.\/[\w-]+)\.ts'/g, "$1.js'");
    await writeFile(join(directory, SDK_TARGET, file.replace(/\.ts$/, '.js')), javascript);
  }
}

async function copyTemplate(
  template: TemplateName,
  directory: string,
  manifest: Manifest,
): Promise<void> {
  const templateDir = new URL(`${template}/`, TEMPLATES_DIR);
  for (const file of await readdir(templateDir)) {
    const source = new URL(file, templateDir);
    if (file !== 'index.html') {
      await copyFile(source, join(directory, file));
      continue;
    }
    const html = (await readFile(source, 'utf8')).replaceAll('{{name}}', escapeHtml(manifest.name));
    await writeFile(join(directory, file), html);
  }
}

/** `kipkit new`: an empty folder becomes a runnable app with manifest, icon and SDK. */
export async function createProject(options: NewProjectOptions): Promise<Manifest> {
  const template = options.template ?? 'vanilla';
  if (!TEMPLATES.includes(template as TemplateName)) {
    throw new CoreError('E_INVALID_ARGUMENT', `Unknown template: ${template}`, {
      hint: 'Available: vanilla',
    });
  }
  const manifest = buildManifest(options);
  await ensureEmpty(options.directory);
  await copyTemplate(template as TemplateName, options.directory, manifest);
  await copySdk(options.directory);
  await writeFile(
    join(options.directory, 'manifest.json'),
    `${JSON.stringify(manifest, null, 2)}\n`,
  );
  return manifest;
}
