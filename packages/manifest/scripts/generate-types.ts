import { readFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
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

const isCheck = process.argv.includes('--check');
let isStale = false;
for (const target of targets) {
  const content = await generate(target);
  const outputUrl = new URL(target.output, OUTPUT_DIR);
  if (!isCheck) {
    await writeFile(outputUrl, content);
    continue;
  }
  const current = await readFile(outputUrl, 'utf8').catch(() => '');
  if (current !== content) {
    console.error(`${target.output} is stale: run pnpm generate`);
    isStale = true;
  }
}
if (isStale) process.exit(1);
