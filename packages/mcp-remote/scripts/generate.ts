import { readFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { loadScaffoldAssets } from '@kipkit/cli/scaffold-assets';
import { format, resolveConfig } from 'prettier';

const ROOT = new URL('../../../', import.meta.url);
const OUTPUT = new URL('../src/generated/content.ts', import.meta.url);
const BANNER = '// Generated from skills/, docs/ and packages/ by `pnpm generate`. Do not edit.\n';

async function read(path: string): Promise<string> {
  return readFile(new URL(path, ROOT), 'utf8');
}

/** Splits a SKILL.md into its front matter fields and its body. */
function parseSkill(text: string): { name: string; description: string; body: string } {
  const match = /^---\r?\n([\s\S]*?)\r?\n---\r?\n([\s\S]*)$/.exec(text);
  if (match?.[1] === undefined || match[2] === undefined)
    throw new Error('Skill without front matter');
  const field = (key: string): string => {
    const line = match[1]?.split('\n').find((candidate) => candidate.startsWith(`${key}:`));
    if (line === undefined) throw new Error(`Skill without ${key}`);
    return line.slice(key.length + 1).trim();
  };
  return { name: field('name'), description: field('description'), body: match[2].trim() };
}

function section(body: string, heading: string): string {
  const start = body.indexOf(`## ${heading}\n`);
  if (start < 0) throw new Error(`Missing section: ${heading}`);
  const next = body.indexOf('\n## ', start + 1);
  return body.slice(start, next < 0 ? undefined : next).trim();
}

const assets = await loadScaffoldAssets();
const skill = parseSkill(await read('skills/kipkit-app-builder/SKILL.md'));
const content = {
  skills: {
    appBuilder: skill,
    migrate: parseSkill(await read('skills/kipkit-migrate/SKILL.md')),
  },
  limits: section(skill.body, 'Limits to design around'),
  hardRules: section(skill.body, 'Hard rules'),
  manifestSchema: await read('docs/schemas/manifest.schema.json'),
  sdkTypes: await read('packages/sdk/src/types.ts'),
  specs: {
    sdkApi: await read('docs/specs/sdk-api.md'),
    packageFormat: await read('docs/specs/package-format.md'),
    permissions: await read('docs/specs/permissions.md'),
  },
  scaffold: {
    template: Object.fromEntries(
      Object.entries(assets.template).map(([file, bytes]) => [
        file,
        typeof bytes === 'string'
          ? { text: bytes }
          : { base64: Buffer.from(bytes).toString('base64') },
      ]),
    ),
    sdk: assets.sdk,
  },
};

const outputPath = fileURLToPath(OUTPUT);
const source = `${BANNER}export const content = ${JSON.stringify(content)} as const;\n`;
const output = await format(source, { ...(await resolveConfig(outputPath)), filepath: outputPath });
if (process.argv.includes('--check')) {
  const current = await readFile(OUTPUT, 'utf8').catch(() => '');
  if (current !== output) {
    console.error('packages/mcp-remote/src/generated/content.ts is stale: run pnpm generate');
    process.exit(1);
  }
} else {
  await writeFile(OUTPUT, output);
}
