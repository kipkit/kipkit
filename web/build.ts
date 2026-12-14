// Builds kipkit.dev into web/dist: HTML per language, CSS, the copy-button
// script, self-hosted fonts, SEO files and Cloudflare headers.
// Usage: node web/build.ts (or `pnpm --filter @kipkit/web build`).

import { createHash } from 'node:crypto';
import { cp, mkdir, readFile, rm, writeFile } from 'node:fs/promises';
import { existsSync } from 'node:fs';
import { stripTypeScriptTypes } from 'node:module';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { content, languages } from './src/content.ts';
import { CONTROLLER } from './src/legal.ts';
import {
  CONTACT,
  ORIGIN,
  homePage,
  notFoundPage,
  privacyPage,
  type Download,
} from './src/pages.ts';

const root = dirname(fileURLToPath(import.meta.url));
const dist = join(root, 'dist');

// GDPR Art. 13: the privacy policy must name the controller before it is published.
if (CONTROLLER === '') {
  if (process.argv.includes('--release')) {
    throw new Error(
      'web/src/legal.ts: CONTROLLER is empty; the privacy policy must name who is responsible.',
    );
  }
  console.warn('Warning: web/src/legal.ts has no CONTROLLER; deploy is blocked until it does.');
}
const fontFiles = [
  ['@fontsource-variable/unbounded', 'unbounded-latin-wght-normal.woff2', 'unbounded-OFL.txt'],
  [
    '@fontsource-variable/instrument-sans',
    'instrument-sans-latin-wght-normal.woff2',
    'instrument-sans-OFL.txt',
  ],
] as const;

async function write(path: string, text: string): Promise<void> {
  const file = join(dist, path);
  await mkdir(dirname(file), { recursive: true });
  await writeFile(file, text);
}

// web/download.json is optional; without it the page asks visitors to write
// for the alpha. When present, the APK must sit in web/downloads/ and match
// the declared SHA-256, so the page never shows a wrong checksum.
async function loadDownload(): Promise<Download | null> {
  const manifest = join(root, 'download.json');
  if (!existsSync(manifest)) return null;
  const value: unknown = JSON.parse(await readFile(manifest, 'utf8'));
  if (typeof value !== 'object' || value === null)
    throw new Error('download.json: expected an object');
  const { version, file, sha256 } = value as Record<string, unknown>;
  if (typeof version !== 'string' || !/^\d+\.\d+\.\d+(-[0-9A-Za-z.]+)?$/.test(version))
    throw new Error('download.json: bad version');
  if (typeof file !== 'string' || !/^[\w.-]+\.apk$/.test(file))
    throw new Error('download.json: bad file name');
  if (typeof sha256 !== 'string' || !/^[0-9a-f]{64}$/.test(sha256))
    throw new Error('download.json: bad sha256');
  const apk = await readFile(join(root, 'downloads', file));
  const actual = createHash('sha256').update(apk).digest('hex');
  if (actual !== sha256)
    throw new Error(`download.json: ${file} has SHA-256 ${actual}, not ${sha256}`);
  await mkdir(join(dist, 'download'), { recursive: true });
  await writeFile(join(dist, 'download', file), apk);
  return { version, file, sha256, bytes: apk.length };
}

const copyIcon = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="#000" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="9" y="9" width="12" height="12" rx="2.5"/><path d="M5 15H4.5A1.5 1.5 0 0 1 3 13.5v-9A1.5 1.5 0 0 1 4.5 3h9A1.5 1.5 0 0 1 15 4.5V5"/></svg>`;
const globeIcon = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="#000" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3c2.5 2.7 3.8 5.7 3.8 9s-1.3 6.3-3.8 9c-2.5-2.7-3.8-5.7-3.8-9S9.5 5.7 12 3z"/></svg>`;
const checkIcon = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="#000" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round"><path d="M4 12.5l5 5L20 6.5"/></svg>`;

const headers = `/*
  Content-Security-Policy: default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self'; font-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'
  X-Content-Type-Options: nosniff
  Referrer-Policy: strict-origin-when-cross-origin
  Permissions-Policy: camera=(), microphone=(), geolocation=(), interest-cohort=()
  Cross-Origin-Opener-Policy: same-origin

/fonts/*
  Cache-Control: public, max-age=31536000, immutable

/download/*
  Content-Type: application/vnd.android.package-archive
  Content-Disposition: attachment
`;

function sitemap(): string {
  const kinds = ['home', 'privacy'] as const;
  const urls = kinds.flatMap((kind) =>
    languages.map((lang) => {
      const links = languages
        .map(
          (l) =>
            `    <xhtml:link rel="alternate" hreflang="${content[l].code}" href="${ORIGIN}${content[l][kind].path}"/>`,
        )
        .join('\n');
      const fallback = `    <xhtml:link rel="alternate" hreflang="x-default" href="${ORIGIN}${content.en[kind].path}"/>`;
      return `  <url>\n    <loc>${ORIGIN}${content[lang][kind].path}</loc>\n${links}\n${fallback}\n  </url>`;
    }),
  );
  return `<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:xhtml="http://www.w3.org/1999/xhtml">
${urls.join('\n')}
</urlset>
`;
}

// llms.txt: a plain summary for AI assistants that read the site.
function llms(): string {
  return `# Kipkit

> ${content.en.home.description}

Kipkit is an Android app (a launcher) for small web apps. An app is a signed package (.kip) of static HTML, CSS, JavaScript and WebAssembly with a manifest. Packages live in a registry: any static folder or host, even a PC. Users install an app by typing its six-character code, opening a link or scanning a QR.

- Each app runs isolated in its own origin; network access is denied except for the domains the manifest declares.
- Through the host.* SDK an app can schedule local notifications and keep persistent storage. The same package runs in a normal browser without those capabilities.
- Developers and AI assistants use the kipkit CLI, the Kipkit MCP server and the kipkit-app-builder skill to create, validate and publish apps.
- Open source under Apache-2.0. Contact: ${CONTACT}

## Pages

- [Home (English)](${ORIGIN}/)
${languages
  .filter((l) => l !== 'en')
  .map((l) => `- [${content[l].name}](${ORIGIN}${content[l].home.path})`)
  .join('\n')}
- [Privacy policy](${ORIGIN}/privacy/)
`;
}

async function main(): Promise<void> {
  await rm(dist, { recursive: true, force: true });
  const apk = await loadDownload();

  for (const lang of languages) {
    const c = content[lang];
    await write(join(c.home.path, 'index.html'), homePage(lang, apk));
    await write(join(c.privacy.path, 'index.html'), privacyPage(lang));
  }
  await write('404.html', notFoundPage());

  await write('site.css', await readFile(join(root, 'src/site.css'), 'utf8'));
  await write('site.js', stripTypeScriptTypes(await readFile(join(root, 'src/site.ts'), 'utf8')));
  await write('icons/copy.svg', copyIcon);
  await write('icons/check.svg', checkIcon);
  await write('icons/globe.svg', globeIcon);
  await cp(join(root, '../brand/kipkit-icon.svg'), join(dist, 'favicon.svg'));

  for (const [pkg, file, license] of fontFiles) {
    const base = join(root, 'node_modules', pkg);
    await mkdir(join(dist, 'fonts'), { recursive: true });
    await cp(join(base, 'files', file), join(dist, 'fonts', file));
    await cp(join(base, 'LICENSE'), join(dist, 'fonts', license));
  }

  // Generated by og.ts (share images); copied as they are.
  if (existsSync(join(root, 'public'))) await cp(join(root, 'public'), dist, { recursive: true });

  await write('_headers', headers);
  await write('robots.txt', `User-agent: *\nAllow: /\n\nSitemap: ${ORIGIN}/sitemap.xml\n`);
  await write('sitemap.xml', sitemap());
  await write('llms.txt', llms());
  console.warn(`Built ${dist}${apk ? ` with ${apk.file}` : ' (no APK: download.json absent)'}`);
}

await main();
