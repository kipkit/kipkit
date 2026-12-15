import { existsSync, statSync } from 'node:fs';
import { cp, mkdir, readdir, readFile, rm, writeFile } from 'node:fs/promises';
import hljs from 'highlight.js/lib/core';
import bash from 'highlight.js/lib/languages/bash';
import css from 'highlight.js/lib/languages/css';
import javascript from 'highlight.js/lib/languages/javascript';
import json from 'highlight.js/lib/languages/json';
import powershell from 'highlight.js/lib/languages/powershell';
import typescript from 'highlight.js/lib/languages/typescript';
import xml from 'highlight.js/lib/languages/xml';
import { Marked, type Tokens } from 'marked';
import { REPO_BLOB, REPO_URL, slugify } from './markdown-sections.ts';
import { renderPage, renderNotFound, type NavSection, type PageView } from './template.ts';

hljs.registerLanguage('bash', bash);
hljs.registerLanguage('css', css);
hljs.registerLanguage('javascript', javascript);
hljs.registerLanguage('json', json);
hljs.registerLanguage('powershell', powershell);
hljs.registerLanguage('typescript', typescript);
hljs.registerLanguage('xml', xml);
hljs.registerAliases(['sh', 'shell', 'console'], { languageName: 'bash' });
hljs.registerAliases(['js', 'mjs'], { languageName: 'javascript' });
hljs.registerAliases(['ts'], { languageName: 'typescript' });
hljs.registerAliases(['html'], { languageName: 'xml' });
hljs.registerAliases(['ps1'], { languageName: 'powershell' });

/** Sections of the navigation, in order. A page names its section in its front matter. */
export const SECTIONS = ['Start', 'Concepts', 'Build', 'Reference', 'More'] as const;

export interface BuildOptions {
  /** Folder with the Markdown sources (docs/guide). */
  guide: URL;
  /** Repository root, to resolve links to files outside the guide. */
  repo: URL;
  /** Folder with site.css, site.js, logo and favicon. */
  assets: URL;
  /** The brand icon, published as the logo and the favicon. */
  logo: URL;
  /** Output folder; it is emptied first. */
  out: URL;
  /** Public origin of the site, for canonical links and the sitemap. */
  siteUrl: string;
}

export interface BuildResult {
  pages: number;
  /** Broken links and other problems; the build fails when this is not empty. */
  problems: string[];
}

interface Page {
  /** Source path relative to the guide, `concepts/permissions.md`. */
  source: string;
  /** URL directory segments: `['concepts', 'permissions']`, empty for the home page. */
  segments: string[];
  title: string;
  section: string;
  order: number;
  description: string;
  generated: string | undefined;
  body: string;
  ids: Set<string>;
  html: string;
  toc: { id: string; text: string; depth: number }[];
  searchText: { heading: string; id: string; text: string }[];
}

interface LinkRef {
  from: Page;
  target: Page;
  anchor: string | undefined;
}

function parseFront(text: string, source: string): { meta: Record<string, string>; body: string } {
  const match = /^---\n([\s\S]*?)\n---\n([\s\S]*)$/.exec(text);
  if (match?.[1] === undefined || match[2] === undefined)
    throw new Error(`${source}: missing front matter`);
  const meta: Record<string, string> = {};
  for (const line of match[1].split('\n')) {
    const split = /^(\w+):\s*(.*)$/.exec(line);
    if (split?.[1] !== undefined) meta[split[1]] = split[2] ?? '';
  }
  return { meta, body: match[2] };
}

async function walk(dir: URL, prefix = ''): Promise<string[]> {
  const found: string[] = [];
  for (const entry of await readdir(dir, { withFileTypes: true })) {
    if (entry.isDirectory())
      found.push(...(await walk(new URL(`${entry.name}/`, dir), `${prefix}${entry.name}/`)));
    else if (entry.name.endsWith('.md')) found.push(`${prefix}${entry.name}`);
  }
  return found.sort();
}

/** URL path of `to` as seen from the directory `from`, both as segment lists. */
export function relativeUrl(from: string[], to: string[]): string {
  let common = 0;
  while (common < from.length && common < to.length && from[common] === to[common]) common += 1;
  const up = '../'.repeat(from.length - common);
  const down = to
    .slice(common)
    .map((segment) => `${segment}/`)
    .join('');
  return `${up}${down}` || './';
}

const escapeHtml = (text: string): string =>
  text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');

const plain = (html: string): string =>
  html
    .replace(/<[^>]*>/g, '')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&amp;/g, '&');

function highlight(code: string, lang: string | undefined): string {
  const language = lang?.split(/\s/)[0] ?? '';
  const body =
    language !== '' && hljs.getLanguage(language) !== undefined
      ? hljs.highlight(code, { language, ignoreIllegals: true }).value
      : escapeHtml(code);
  const label = language === '' ? 'text' : language;
  return `<pre tabindex="0" data-lang="${escapeHtml(label)}"><code class="hljs">${body}</code></pre>\n`;
}

export async function buildSite(options: BuildOptions): Promise<BuildResult> {
  const problems: string[] = [];
  const sources = await walk(options.guide);
  const pages: Page[] = [];
  for (const source of sources) {
    const text = (await readFile(new URL(source, options.guide), 'utf8')).replace(/\r\n/g, '\n');
    const { meta, body } = parseFront(text, source);
    const base = source.replace(/\.md$/, '');
    const segments = base === 'index' ? [] : base.split('/');
    for (const key of ['title', 'section', 'description'])
      if (!meta[key]) problems.push(`${source}: front matter needs "${key}"`);
    if (!(SECTIONS as readonly string[]).includes(meta.section ?? ''))
      problems.push(`${source}: unknown section "${meta.section ?? ''}"`);
    pages.push({
      source,
      segments,
      title: meta.title ?? source,
      section: meta.section ?? '',
      order: Number(meta.order ?? '100'),
      description: meta.description ?? '',
      generated: meta.generated,
      body: body.trim().replace(/^(<!--[\s\S]*?-->\s*)?# .*\n+/, '$1'),
      ids: new Set(),
      html: '',
      toc: [],
      searchText: [],
    });
  }
  const bySource = new Map(pages.map((page) => [page.source, page]));
  const refs: LinkRef[] = [];

  for (const page of pages) {
    const used = new Map<string, number>();
    const marked = new Marked({ gfm: true });
    marked.use({
      walkTokens(token) {
        if (token.type !== 'link') return;
        const link = token as Tokens.Link;
        link.href = resolveLink(page, link.href, bySource, options, refs, problems);
      },
      renderer: {
        heading({ tokens, depth }) {
          const inner = this.parser.parseInline(tokens);
          const text = plain(inner);
          const base = slugify(text) || 'section';
          const count = used.get(base) ?? 0;
          used.set(base, count + 1);
          const id = count === 0 ? base : `${base}-${String(count)}`;
          page.ids.add(id);
          if (depth === 2 || depth === 3) page.toc.push({ id, text, depth });
          return `<h${String(depth)} id="${id}">${inner}<a class="anchor" href="#${id}" aria-label="Link to this section">#</a></h${String(depth)}>\n`;
        },
        code({ text, lang }) {
          return highlight(text, lang);
        },
      },
    });
    page.html = marked
      .parse(page.body, { async: false })
      .replace(
        /<table>/g,
        '<div class="table-wrap" tabindex="0" role="region" aria-label="Table"><table>',
      )
      .replace(/<\/table>/g, '</table></div>');
    page.searchText = sectionsForSearch(page);
  }

  for (const ref of refs) {
    if (ref.anchor !== undefined && !ref.target.ids.has(ref.anchor))
      problems.push(
        `${ref.from.source}: link to ${ref.target.source}#${ref.anchor} has no such heading`,
      );
  }

  const nav: NavSection[] = SECTIONS.map((name) => ({
    name,
    pages: pages
      .filter((page) => page.section === name)
      .sort((a, b) => a.order - b.order || a.title.localeCompare(b.title))
      .map((page) => ({ title: page.title, segments: page.segments, source: page.source })),
  })).filter((section) => section.pages.length > 0);
  const flat = nav.flatMap((section) => section.pages);

  await rm(options.out, { recursive: true, force: true });
  await mkdir(new URL('assets/', options.out), { recursive: true });
  await cp(options.assets, new URL('assets/', options.out), { recursive: true });
  await cp(options.logo, new URL('assets/logo.svg', options.out));
  await cp(options.logo, new URL('assets/favicon.svg', options.out));

  const searchIndex: { t: string; h: string; u: string; x: string }[] = [];
  for (const page of pages) {
    const position = flat.findIndex((entry) => entry.source === page.source);
    const edit =
      page.generated === undefined
        ? `${REPO_BLOB}docs/guide/${page.source}`
        : `${REPO_BLOB}${(page.generated.split(',')[0] ?? '').trim().replace(/\*.*$/, '')}`;
    const view: PageView = {
      title: page.title,
      description: page.description,
      html: page.html,
      toc: page.toc,
      segments: page.segments,
      section: page.section,
      nav,
      previous: position > 0 ? flat[position - 1] : undefined,
      next: position >= 0 ? flat[position + 1] : undefined,
      editUrl: edit,
      editLabel:
        page.generated === undefined ? 'Edit this page on GitHub' : 'See the source on GitHub',
      siteUrl: options.siteUrl,
      isHome: page.segments.length === 0,
    };
    const dir = new URL(page.segments.map((segment) => `${segment}/`).join(''), options.out);
    await mkdir(dir, { recursive: true });
    await writeFile(new URL('index.html', dir), renderPage(view));
    const url = page.segments.map((segment) => `${segment}/`).join('');
    for (const part of page.searchText)
      searchIndex.push({
        t: page.title,
        h: part.heading,
        u: part.id === '' ? url : `${url}#${part.id}`,
        x: part.text,
      });
  }
  await writeFile(new URL('assets/search-index.json', options.out), JSON.stringify(searchIndex));
  await writeFile(new URL('404.html', options.out), renderNotFound(options.siteUrl));
  await writeFile(new URL('.nojekyll', options.out), '');
  await writeFile(new URL('CNAME', options.out), `${new URL(options.siteUrl).host}\n`);
  await writeFile(
    new URL('robots.txt', options.out),
    `User-agent: *\nAllow: /\nSitemap: ${options.siteUrl}/sitemap.xml\n`,
  );
  const urls = pages
    .map(
      (page) =>
        `  <url><loc>${options.siteUrl}/${page.segments.map((s) => `${s}/`).join('')}</loc></url>`,
    )
    .join('\n');
  await writeFile(
    new URL('sitemap.xml', options.out),
    `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n${urls}\n</urlset>\n`,
  );
  return { pages: pages.length, problems };
}

function sectionsForSearch(page: Page): { heading: string; id: string; text: string }[] {
  const parts = page.html.split(/(?=<h[23] id=")/);
  return parts.map((part, index) => {
    const match = /^<h[23] id="([^"]+)">([\s\S]*?)<a class="anchor"/.exec(part);
    const text = plain(
      part.replace(/<a class="anchor"[^>]*>#<\/a>/g, ' ').replace(/<\/(p|li|tr|h\d|pre)>/g, ' '),
    )
      .replace(/\s+/g, ' ')
      .trim();
    return {
      heading: index === 0 || match === null ? page.title : plain(match[2] ?? ''),
      id: index === 0 || match === null ? '' : (match[1] ?? ''),
      text: text.slice(0, 1500),
    };
  });
}

function resolveLink(
  page: Page,
  href: string,
  bySource: Map<string, Page>,
  options: BuildOptions,
  refs: LinkRef[],
  problems: string[],
): string {
  if (/^[a-z][a-z0-9+.-]*:/i.test(href)) return href;
  if (href.startsWith('#')) {
    refs.push({ from: page, target: page, anchor: href.slice(1) });
    return href;
  }
  const [path = '', anchor] = href.split('#');
  const sourceDir = new URL(`https://guide.invalid/${page.source}`);
  const resolved = new URL(path, sourceDir).pathname.slice(1);
  const target = bySource.get(resolved);
  if (target !== undefined) {
    refs.push({ from: page, target, anchor });
    return `${relativeUrl(page.segments, target.segments)}${anchor === undefined ? '' : `#${anchor}`}`;
  }
  // Outside the guide: a repository file or folder, linked on GitHub.
  const repoPath = new URL(path, `https://repo.invalid/docs/guide/${page.source}`).pathname.slice(
    1,
  );
  const onDisk = new URL(repoPath, options.repo);
  if (repoPath !== '' && !repoPath.startsWith('docs/guide/') && existsSync(onDisk)) {
    const kind = statSync(onDisk).isDirectory() ? 'tree' : 'blob';
    return `${REPO_URL}/${kind}/main/${repoPath}${anchor === undefined ? '' : `#${anchor}`}`;
  }
  problems.push(`${page.source}: broken link ${href}`);
  return href;
}
