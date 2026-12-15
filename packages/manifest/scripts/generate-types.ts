import { readFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { Ajv2020 } from 'ajv/dist/2020.js';
import standaloneModule from 'ajv/dist/standalone/index.js';
import addFormatsModule from 'ajv-formats';
import { compile, type JSONSchema } from 'json-schema-to-typescript';
import { format, resolveConfig } from 'prettier';

const SCHEMAS_DIR = new URL('../../../docs/schemas/', import.meta.url);
const OUTPUT_DIR = new URL('../src/generated/', import.meta.url);
const BANNER = '// Generated from docs/schemas by `pnpm generate`. Do not edit.';

const targets = [
  { schema: 'manifest.schema.json', output: 'manifest.ts', typeName: 'Manifest', imports: '' },
  {
    schema: 'registry-app.schema.json',
    output: 'registry-app.ts',
    typeName: 'RegistryApp',
    imports: "import type { Manifest } from './manifest.ts';",
  },
  {
    schema: 'registry-catalog.schema.json',
    output: 'registry-catalog.ts',
    typeName: 'RegistryCatalog',
    imports: '',
  },
] as const;

async function generate(target: (typeof targets)[number]): Promise<string> {
  const schemaText = await readFile(new URL(target.schema, SCHEMAS_DIR), 'utf8');
  const schema = JSON.parse(schemaText) as JSONSchema;
  const source = await compile({ ...schema, title: target.typeName }, target.typeName, {
    bannerComment: [BANNER, target.imports].filter(Boolean).join('\n'),
    format: false,
    ignoreMinAndMaxItems: true,
    $refOptions: {
      resolve: {
        kipkit: {
          order: 1,
          canRead: /^https:\/\/kipkit\.example\/schemas\/manifest-1\.json/,
          read: () => ({ tsType: 'Manifest' }),
        },
      },
    },
  });
  const outputPath = fileURLToPath(new URL(target.output, OUTPUT_DIR));
  const prettierConfig = await resolveConfig(outputPath);
  return format(source, { ...prettierConfig, filepath: outputPath });
}

// ajv's standalone is CommonJS: the function arrives under `default`
const standaloneCode = (standaloneModule as unknown as { default: typeof standaloneModule })
  .default as unknown as (ajv: Ajv2020, ids: Record<string, string>) => string;
const VALIDATORS_OUTPUT = 'validators.ts';
const VALIDATOR_SCHEMAS = {
  validateManifestSchema: 'manifest.schema.json',
  validateRegistryAppSchema: 'registry-app.schema.json',
  validateRegistryCatalogSchema: 'registry-catalog.schema.json',
} as const;

/** Precompiled schema validators: ajv compiles with `new Function`, which Workers forbid. */
async function generateValidators(): Promise<string> {
  const addFormats = addFormatsModule as unknown as (ajv: Ajv2020) => Ajv2020;
  const ajv = addFormats(
    new Ajv2020({ allErrors: true, strict: true, code: { source: true, esm: true } }),
  );
  const ids: Record<string, string> = {};
  for (const [name, file] of Object.entries(VALIDATOR_SCHEMAS)) {
    const schema = JSON.parse(await readFile(new URL(file, SCHEMAS_DIR), 'utf8')) as {
      $id: string;
    };
    ajv.addSchema(schema);
    ids[name] = schema.$id;
  }
  const code = standaloneCode(ajv, ids)
    .replace('"use strict";', '')
    .replaceAll('require("ajv/dist/runtime/ucs2length").default', 'ucs2length')
    .replaceAll('require("ajv/dist/runtime/equal").default', 'equal')
    .replaceAll('require("ajv-formats/dist/formats").fullFormats', 'fullFormats');
  if (code.includes('require(')) throw new Error('The generated validators still call require()');
  return [
    BANNER,
    '// @ts-nocheck',
    "import { fullFormats } from 'ajv-formats/dist/formats.js';",
    "import { equal, ucs2length } from '../validator-runtime.ts';",
    code,
    '',
  ].join('\n');
}

const isCheck = process.argv.includes('--check');
let isStale = false;
const outputs = [
  ...(await Promise.all(
    targets.map(async (target) => ({ file: target.output, content: await generate(target) })),
  )),
  { file: VALIDATORS_OUTPUT, content: await generateValidators() },
];
for (const { file, content } of outputs) {
  const outputUrl = new URL(file, OUTPUT_DIR);
  if (!isCheck) {
    await writeFile(outputUrl, content);
    continue;
  }
  const current = await readFile(outputUrl, 'utf8').catch(() => '');
  if (current !== content) {
    console.error(`${file} is stale: run pnpm generate`);
    isStale = true;
  }
}
if (isStale) process.exit(1);
