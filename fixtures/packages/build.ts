import { readdir, readFile, writeFile } from 'node:fs/promises';
import { packFiles } from '@kipkit/manifest';
import { hostileBuilders } from './hostile.ts';
import { signFiles, type Files } from './signing.ts';

const PACKAGES_DIR = new URL('./', import.meta.url);
const KEYS_DIR = new URL('../keys/', import.meta.url);
const PACKAGE_FILE = 'package.kip';

async function readTree(root: URL, prefix = ''): Promise<Files> {
  const files: Files = new Map();
  for (const entry of await readdir(new URL(prefix, root), { withFileTypes: true })) {
    const path = `${prefix}${entry.name}`;
    if (entry.isDirectory()) {
      for (const [nested, content] of await readTree(root, `${path}/`)) files.set(nested, content);
    } else {
      files.set(path, await readFile(new URL(path, root)));
    }
  }
  return files;
}

async function loadTestSeed(): Promise<Uint8Array> {
  const keyFile = new URL('TEST-ONLY-author-a.json', KEYS_DIR);
  const key = JSON.parse(await readFile(keyFile, 'utf8')) as { seed: string };
  return Buffer.from(key.seed, 'base64url');
}

async function caseNames(group: 'valid' | 'invalid'): Promise<string[]> {
  const entries = await readdir(new URL(`${group}/`, PACKAGES_DIR), { withFileTypes: true });
  return entries.filter((entry) => entry.isDirectory()).map((entry) => entry.name);
}

const seed = await loadTestSeed();
const base = await readTree(new URL('valid/minimal/src/', PACKAGES_DIR));
for (const group of ['valid', 'invalid'] as const) {
  for (const name of await caseNames(group)) {
    const caseDir = new URL(`${group}/${name}/`, PACKAGES_DIR);
    const hostile = group === 'invalid' ? hostileBuilders[name] : undefined;
    const bytes = hostile
      ? hostile({ base, seed })
      : packFiles(signFiles(await readTree(new URL('src/', caseDir)), seed));
    await writeFile(new URL(PACKAGE_FILE, caseDir), bytes);
  }
}
