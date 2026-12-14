// Renders the share images (Open Graph, 1200×630) into web/public/og-{lang}.png
// with Playwright. Run after changing the hero copy: `pnpm --filter @kipkit/web og`.

import { mkdir, rm, writeFile } from 'node:fs/promises';
import { dirname, join } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { chromium } from 'playwright';
import { content, languages } from './src/content.ts';
import { EXAMPLE_CODE, esc, mark } from './src/pages.ts';

const root = dirname(fileURLToPath(import.meta.url));
const work = join(root, '.og');
const font = (pkg: string, file: string): string =>
  pathToFileURL(join(root, 'node_modules', pkg, 'files', file)).href;

function card(title: string): string {
  const keys = EXAMPLE_CODE.map((ch) => `<span>${ch}</span>`).join('');
  return `<!doctype html><html><head><style>
@font-face { font-family: U; src: url('${font('@fontsource-variable/unbounded', 'unbounded-latin-wght-normal.woff2')}'); font-weight: 200 900; }
body { margin: 0; width: 1200px; height: 630px; background: #2e3cff; color: #f4f5ff; font-family: U; display: grid; grid-template-rows: auto 1fr auto; padding: 64px 72px; box-sizing: border-box; }
.brand { font-size: 40px; font-weight: 650; letter-spacing: -0.02em; display: flex; gap: 14px; align-items: center; }
.brand .mark { width: 52px; height: 52px; }
h1 { font-size: 64px; line-height: 1.1; font-weight: 650; letter-spacing: -0.02em; margin: 0; max-width: 1000px; align-self: center; text-wrap: balance; }
.code { display: flex; gap: 14px; }
.code span { width: 76px; height: 92px; display: grid; place-items: center; background: #f4f5ff; color: #10154a; border-radius: 16px; box-shadow: 0 7px 0 #1a23b8; font-size: 44px; font-weight: 700; }
</style></head><body>
<div class="brand">${mark}kipkit</div>
<h1>${esc(title)}</h1>
<div class="code">${keys}</div>
</body></html>`;
}

await mkdir(work, { recursive: true });
await mkdir(join(root, 'public'), { recursive: true });
const browser = await chromium.launch();
try {
  const page = await browser.newPage({ viewport: { width: 1200, height: 630 } });
  for (const lang of languages) {
    const file = join(work, `og-${lang}.html`);
    await writeFile(file, card(content[lang].hero.title));
    await page.goto(pathToFileURL(file).href);
    await page.evaluate(() => document.fonts.ready);
    await page.screenshot({ path: join(root, 'public', `og-${lang}.png`) });
  }
} finally {
  await browser.close();
  await rm(work, { recursive: true, force: true });
}
console.warn(`Wrote web/public/og-{${languages.join(',')}}.png`);
