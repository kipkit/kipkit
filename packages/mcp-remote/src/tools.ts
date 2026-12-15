import { scaffoldFiles, type ScaffoldAssets } from '@kipkit/cli/scaffold';
import { listFileErrors, listFileWarnings, listManifestErrors } from '@kipkit/manifest';
import { z } from 'zod';
import { DOC_TOPICS, docsFor, type DocTopic } from './docs.ts';
import { content } from './generated/content.ts';
import { MAX_FILES, MAX_FILE_BYTES, MAX_PATH_LENGTH } from './limits.ts';

/** A failure the AI can read and act on, never an internal detail. */
export class ToolError extends Error {
  readonly code: string;

  constructor(code: string, message: string) {
    super(message);
    this.code = code;
  }
}

export const docsInput = {
  topic: z.enum(DOC_TOPICS).describe('Which reference to read'),
};

export const scaffoldInput = {
  template: z.enum(['vanilla']).optional().describe('Template; only "vanilla" exists'),
  id: z.string().max(128).optional().describe('Reverse-DNS app id, e.g. dev.example.todo'),
  name: z.string().max(40).optional().describe('App name shown in the launcher'),
};

export const validateInput = {
  manifest: z.record(z.string(), z.unknown()).describe('The parsed manifest.json'),
  files: z
    .array(
      z.object({
        path: z.string().max(MAX_PATH_LENGTH).describe('Path inside the app, e.g. index.html'),
        text: z.string().optional().describe('UTF-8 content'),
        base64: z.string().optional().describe('Binary content (icons)'),
      }),
    )
    .max(MAX_FILES)
    .optional()
    .describe('Every file of the app except manifest.json; enables the file checks'),
};

export function readDocs(args: { topic: DocTopic }) {
  return { topic: args.topic, text: docsFor(args.topic) };
}

function toAssets(): ScaffoldAssets {
  const template: Record<string, string | Uint8Array> = {};
  for (const [file, entry] of Object.entries(content.scaffold.template)) {
    template[file] =
      'text' in entry ? entry.text : Uint8Array.from(atob(entry.base64), (c) => c.charCodeAt(0));
  }
  return { template, sdk: content.scaffold.sdk };
}

export function scaffold(args: {
  template?: 'vanilla' | undefined;
  id?: string | undefined;
  name?: string | undefined;
}) {
  const { manifest, files } = scaffoldFiles(toAssets(), {
    folderName: args.name ?? 'my-app',
    template: args.template,
    id: args.id,
    name: args.name,
  });
  return {
    manifest,
    files: [...files].map(([path, body]) =>
      typeof body === 'string'
        ? { path, encoding: 'utf8', content: body }
        : { path, encoding: 'base64', content: btoa(String.fromCharCode(...body)) },
    ),
    next: 'Write these files, build the app, then call kipkit_validate with the manifest and every file. Publishing happens on the author machine with the kipkit CLI.',
  };
}

function decode(file: {
  path: string;
  text?: string | undefined;
  base64?: string | undefined;
}): Uint8Array {
  if ((file.text === undefined) === (file.base64 === undefined)) {
    throw new ToolError('E_INVALID_ARGUMENT', `${file.path}: give exactly one of text or base64`);
  }
  if (file.text !== undefined) return new TextEncoder().encode(file.text);
  try {
    return Uint8Array.from(atob(file.base64 ?? ''), (character) => character.charCodeAt(0));
  } catch {
    throw new ToolError('E_INVALID_ARGUMENT', `${file.path}: base64 is not valid`);
  }
}

function filesMap(
  manifest: Record<string, unknown>,
  files: NonNullable<z.infer<z.ZodObject<typeof validateInput>>['files']>,
): Map<string, Uint8Array> {
  const map = new Map<string, Uint8Array>();
  for (const file of files) {
    if (file.path === 'manifest.json')
      throw new ToolError('E_INVALID_ARGUMENT', 'Pass the manifest in "manifest", not in "files"');
    const bytes = decode(file);
    if (bytes.length > MAX_FILE_BYTES)
      throw new ToolError(
        'E_INVALID_ARGUMENT',
        `${file.path} is larger than ${String(MAX_FILE_BYTES)} bytes`,
      );
    map.set(file.path, bytes);
  }
  map.set('manifest.json', new TextEncoder().encode(JSON.stringify(manifest)));
  return map;
}

export function validate(args: z.infer<z.ZodObject<typeof validateInput>>) {
  if (args.files === undefined) {
    const errors = listManifestErrors(args.manifest).map((message) => ({
      code: 'E_MANIFEST_INVALID',
      message,
    }));
    return { ok: errors.length === 0, errors, warnings: [], checkedFiles: false };
  }
  const files = filesMap(args.manifest, args.files);
  const errors = listFileErrors(files);
  return {
    ok: errors.length === 0,
    errors,
    warnings: listFileWarnings(files),
    checkedFiles: true,
  };
}
