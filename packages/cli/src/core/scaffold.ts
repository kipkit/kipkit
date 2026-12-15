import { validateManifest, type Manifest } from '@kipkit/manifest';
import { CoreError } from './errors.ts';

const SDK_TARGET = 'kipkit-sdk';
const MAX_NAME_LENGTH = 40;
export const TEMPLATES = ['vanilla'] as const;

export type TemplateName = (typeof TEMPLATES)[number];
export type FileContent = string | Uint8Array;

/** What a new project is made of, read once from the CLI package (disk) or from a build snapshot. */
export interface ScaffoldAssets {
  /** Template files by name; `{{name}}` in `index.html` is replaced. */
  template: Readonly<Record<string, FileContent>>;
  /** The SDK as plain ES modules (`index.js`, …). */
  sdk: Readonly<Record<string, string>>;
}

export interface ScaffoldOptions {
  /** Last segment of the target folder; names the app when `name`/`id` are absent. */
  folderName: string;
  template?: string | undefined;
  id?: string | undefined;
  name?: string | undefined;
}

function slug(text: string): string {
  const cleaned = text
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '');
  return /^[a-z]/.test(cleaned) ? cleaned : `app-${cleaned || 'new'}`;
}

function buildManifest(options: ScaffoldOptions): Manifest {
  const manifest = {
    manifestVersion: 1,
    id: options.id ?? `dev.local.${slug(options.folderName)}`,
    name: options.name ?? options.folderName.slice(0, MAX_NAME_LENGTH),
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

function escapeHtml(text: string): string {
  return text.replace(/[&<>"']/g, (character) => `&#${String(character.charCodeAt(0))};`);
}

export function assertTemplate(template: string): asserts template is TemplateName {
  if (!(TEMPLATES as readonly string[]).includes(template)) {
    throw new CoreError('E_INVALID_ARGUMENT', `Unknown template: ${template}`, {
      hint: `Available: ${TEMPLATES.join(', ')}`,
    });
  }
}

/** Every file of a new app by path, with its manifest. Pure: no disk, no clock. */
export function scaffoldFiles(
  assets: ScaffoldAssets,
  options: ScaffoldOptions,
): { manifest: Manifest; files: Map<string, FileContent> } {
  assertTemplate(options.template ?? 'vanilla');
  const manifest = buildManifest(options);
  const files = new Map<string, FileContent>();
  for (const [file, content] of Object.entries(assets.template)) {
    files.set(
      file,
      file === 'index.html' && typeof content === 'string'
        ? content.replaceAll('{{name}}', escapeHtml(manifest.name))
        : content,
    );
  }
  for (const [file, content] of Object.entries(assets.sdk))
    files.set(`${SDK_TARGET}/${file}`, content);
  files.set('manifest.json', `${JSON.stringify(manifest, null, 2)}\n`);
  return { manifest, files };
}
