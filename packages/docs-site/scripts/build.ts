// Builds the documentation site from docs/guide into packages/docs-site/dist (or --out <folder>).
// Fails on a broken internal link or a missing front matter field.
import { pathToFileURL } from 'node:url';
import { resolve } from 'node:path';
import { buildSite } from '../src/site.ts';

const SITE_URL = 'https://docs.kipkit.dev';
const outArgument = process.argv.indexOf('--out');
const outPath = outArgument > 0 ? process.argv[outArgument + 1] : undefined;
const out =
  outPath === undefined
    ? new URL('../dist/', import.meta.url)
    : pathToFileURL(`${resolve(outPath)}/`);

const result = await buildSite({
  guide: new URL('../../../docs/guide/', import.meta.url),
  repo: new URL('../../../', import.meta.url),
  assets: new URL('../assets/', import.meta.url),
  logo: new URL('../../../brand/kipkit-icon.svg', import.meta.url),
  out,
  siteUrl: SITE_URL,
});
for (const problem of result.problems) console.error(`docs: ${problem}`);
if (result.problems.length > 0) process.exit(1);
console.warn(`docs: built ${String(result.pages)} pages`);
