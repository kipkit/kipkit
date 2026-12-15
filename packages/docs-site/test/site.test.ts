import { mkdtemp, mkdir, readFile, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { pathToFileURL } from 'node:url';
import { describe, expect, it } from 'vitest';
import { slugify, rewriteSpecLinks, sectionsOf } from '../src/markdown-sections.ts';
import { buildSite, relativeUrl } from '../src/site.ts';

const repo = new URL('../../../', import.meta.url);
const assets = new URL('../assets/', import.meta.url);
const logo = new URL('brand/kipkit-icon.svg', repo);

async function temp(): Promise<URL> {
  return pathToFileURL(`${await mkdtemp(join(tmpdir(), 'kipkit-docs-'))}/`);
}

async function buildGuide(
  files: Record<string, string>,
): Promise<{ out: URL; problems: string[] }> {
  const guide = await temp();
  for (const [name, text] of Object.entries(files)) {
    await mkdir(new URL('./', new URL(name, guide)), { recursive: true });
    await writeFile(new URL(name, guide), text);
  }
  const out = await temp();
  const result = await buildSite({ guide, repo, assets, logo, out, siteUrl: 'https://docs.test' });
  return { out, problems: result.problems };
}

const front = (title: string, extra = ''): string =>
  `---\ntitle: ${title}\nsection: Start\norder: 1\ndescription: d\n${extra}---\n\n`;

describe('the real guide', () => {
  it('builds with every internal link and anchor resolving', async () => {
    const out = await temp();
    const result = await buildSite({
      guide: new URL('docs/guide/', repo),
      repo,
      assets,
      logo,
      out,
      siteUrl: 'https://docs.kipkit.dev',
    });
    expect(result.problems).toEqual([]);
    expect(result.pages).toBeGreaterThan(20);
  });
});

describe('link checking', () => {
  it('reports a link to a page that does not exist', async () => {
    const { problems } = await buildGuide({ 'index.md': `${front('Home')}[x](missing.md)\n` });
    expect(problems).toEqual(['index.md: broken link missing.md']);
  });

  it('reports an anchor that does not exist and accepts one that does', async () => {
    const { problems } = await buildGuide({
      'index.md': `${front('Home')}[ok](other.md#real) [bad](other.md#nope) [self](#top)\n\n## Top\n`,
      'other.md': `${front('Other')}## Real\n`,
    });
    expect(problems).toEqual(['index.md: link to other.md#nope has no such heading']);
  });

  it('turns links to repository files into GitHub links and rejects missing ones', async () => {
    const { out, problems } = await buildGuide({
      'index.md': `${front('Home')}[a](../../CHANGELOG.md) [b](../../NOPE.md)\n`,
    });
    expect(problems.length).toBe(1);
    expect(await readFile(new URL('index.html', out), 'utf8')).toContain('github.com');
  });
});

describe('output', () => {
  it('uses relative links, strict CSP and no inline script or third-party origin', async () => {
    const { out } = await buildGuide({
      'index.md': `${front('Home')}[deep](a/b.md)\n`,
      'a/b.md': `${front('Deep')}[home](../index.md)\n\n\`\`\`js\nconst x = 1;\n\`\`\`\n`,
    });
    const home = await readFile(new URL('index.html', out), 'utf8');
    const deep = await readFile(new URL('a/b/index.html', out), 'utf8');
    expect(home).toContain('href="a/b/"');
    expect(deep).toContain('href="../../"');
    expect(deep).toContain('<span class="hljs-keyword">const</span>');
    for (const html of [home, deep]) {
      expect(html).toContain("default-src 'none'");
      expect(html).not.toMatch(/<script(?![^>]*\ssrc=)/);
      expect(html).not.toMatch(/\sstyle=/);
      expect(html).not.toMatch(/(src|href)="https?:\/\/(?!github\.com|kipkit\.dev|docs\.test)/);
    }
    const index = JSON.parse(await readFile(new URL('assets/search-index.json', out), 'utf8')) as {
      t: string;
    }[];
    expect(index.map((entry) => entry.t)).toContain('Deep');
  });

  it('renders the title once, also when a comment comes before the heading', async () => {
    const { out } = await buildGuide({
      'index.md': `${front('Home')}<!-- generated -->\n\n# Home\n\ntext\n`,
    });
    const html = await readFile(new URL('index.html', out), 'utf8');
    expect(html.match(/<h1/g)).toHaveLength(1);
  });

  it('escapes the page title', async () => {
    const { out } = await buildGuide({ 'index.md': front('A <b> & "c"') });
    expect(await readFile(new URL('index.html', out), 'utf8')).toContain(
      'A &lt;b&gt; &amp; &quot;c&quot;',
    );
  });
});

describe('helpers', () => {
  it('computes relative URLs between pages', () => {
    expect(relativeUrl([], ['a', 'b'])).toBe('a/b/');
    expect(relativeUrl(['a', 'b'], [])).toBe('../../');
    expect(relativeUrl(['a', 'b'], ['a', 'c'])).toBe('../c/');
    expect(relativeUrl(['a'], ['a'])).toBe('./');
  });

  it('slugifies like GitHub', () => {
    expect(slugify('Sign-in')).toBe('sign-in');
    expect(slugify('`apps/{code}.json`')).toBe('appscodejson');
    expect(slugify('Key-value storage')).toBe('key-value-storage');
  });

  it('cuts sections outside code fences', () => {
    const text = '# T\n\n## A\n\n```sh\n# not a heading\n```\n\n### A1\n\nx\n\n## B\n\ny';
    expect(sectionsOf(text).map((s) => s.title)).toEqual(['T', 'A', 'A1', 'B']);
  });

  it('maps spec links to guide pages or GitHub', () => {
    const out = rewriteSpecLinks(
      '[a](permissions.md#x) [b](../02-security.md)',
      'docs/specs/sdk-api.md',
      {
        'docs/specs/permissions.md': 'permissions.md',
      },
    );
    expect(out).toBe(
      '[a](permissions.md#x) [b](https://github.com/kipkit/kipkit/blob/main/docs/02-security.md)',
    );
  });
});
