import { REPO_URL } from './markdown-sections.ts';

export interface NavEntry {
  title: string;
  segments: string[];
  source: string;
}

export interface NavSection {
  name: string;
  pages: NavEntry[];
}

export interface PageView {
  title: string;
  description: string;
  html: string;
  toc: { id: string; text: string; depth: number }[];
  segments: string[];
  section: string;
  nav: NavSection[];
  previous: NavEntry | undefined;
  next: NavEntry | undefined;
  editUrl: string;
  editLabel: string;
  siteUrl: string;
  isHome: boolean;
}

const esc = (text: string): string =>
  text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');

function up(segments: string[]): string {
  return segments.length === 0 ? './' : '../'.repeat(segments.length);
}

function relative(from: string[], to: string[]): string {
  let common = 0;
  while (common < from.length && common < to.length && from[common] === to[common]) common += 1;
  return (
    `${'../'.repeat(from.length - common)}${to
      .slice(common)
      .map((s) => `${s}/`)
      .join('')}` || './'
  );
}

/** No third-party origin, no inline script or style: everything comes from the site itself. */
const CSP = [
  "default-src 'none'",
  "script-src 'self'",
  "style-src 'self'",
  "img-src 'self' data:",
  "font-src 'self'",
  "connect-src 'self'",
  "base-uri 'none'",
  "form-action 'none'",
].join('; ');

function head(
  title: string,
  description: string,
  root: string,
  canonical: string,
  csp = CSP,
): string {
  return `<!doctype html>
<html lang="en" data-root="${root}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="${csp}">
<meta name="referrer" content="no-referrer">
<title>${esc(title)}</title>
<meta name="description" content="${esc(description)}">
<link rel="canonical" href="${canonical}">
<meta name="color-scheme" content="light dark">
<meta name="theme-color" content="#ffffff" media="(prefers-color-scheme: light)">
<meta name="theme-color" content="#0b1020" media="(prefers-color-scheme: dark)">
<meta property="og:title" content="${esc(title)}">
<meta property="og:description" content="${esc(description)}">
<meta property="og:type" content="website">
<link rel="icon" href="${root}assets/favicon.svg" type="image/svg+xml">
<link rel="stylesheet" href="${root}assets/site.css">
<script src="${root}assets/site.js"></script>
</head>`;
}

function sidebar(nav: NavSection[], current: string[]): string {
  const groups = nav
    .map((section) => {
      const items = section.pages
        .map((entry) => {
          const here = entry.segments.join('/') === current.join('/');
          const href = relative(current, entry.segments);
          return `<li><a href="${href}"${here ? ' aria-current="page"' : ''}>${esc(entry.title)}</a></li>`;
        })
        .join('');
      return `<div class="nav-group"><h2>${esc(section.name)}</h2><ul>${items}</ul></div>`;
    })
    .join('');
  return `<nav id="sidebar" class="sidebar" aria-label="Documentation">${groups}</nav>`;
}

function topbar(root: string, searchEnabled = true): string {
  return `<a class="skip" href="#main">Skip to content</a>
<header class="topbar">
<button class="menu-btn" type="button" aria-controls="sidebar" aria-expanded="false" aria-label="Open the menu"><svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true"><path d="M3 6h18M3 12h18M3 18h18" stroke="currentColor" stroke-width="2" stroke-linecap="round" fill="none"/></svg></button>
<a class="brand" href="${root}"><img src="${root}assets/logo.svg" alt="" width="28" height="28"><span>Kipkit <b>Docs</b></span></a>
${
  searchEnabled
    ? `<div class="search" role="search">
<label class="sr-only" for="q">Search the docs</label>
<input id="q" type="search" placeholder="Search the docs" autocomplete="off" spellcheck="false" role="combobox" aria-expanded="false" aria-controls="results" aria-autocomplete="list">
<kbd class="hint" aria-hidden="true">/</kbd>
<ul id="results" role="listbox" aria-label="Search results" hidden></ul>
</div>`
    : ''
}
<nav class="top-links" aria-label="Kipkit sites"><a href="https://kipkit.dev">kipkit.dev</a><a href="${REPO_URL}">GitHub</a></nav>
</header>`;
}

const FOOTER = `<footer class="site-footer"><p>Kipkit is open source under Apache-2.0. These pages are built from the <a href="${REPO_URL}/tree/main/docs/guide">repository</a> on every change. This site loads no third-party scripts, fonts or analytics.</p></footer>`;

export function renderPage(view: PageView): string {
  const root = up(view.segments);
  const title = view.isHome ? 'Kipkit Docs' : `${view.title} · Kipkit Docs`;
  const canonical = `${view.siteUrl}/${view.segments.map((s) => `${s}/`).join('')}`;
  const toc =
    view.toc.length > 1
      ? `<aside class="toc" aria-label="On this page"><h2>On this page</h2><ul>${view.toc
          .map(
            (entry) =>
              `<li class="d${String(entry.depth)}"><a href="#${entry.id}">${esc(entry.text)}</a></li>`,
          )
          .join('')}</ul></aside>`
      : '<aside class="toc" aria-hidden="true"></aside>';
  const pager = [
    view.previous === undefined
      ? '<span></span>'
      : `<a class="prev" href="${relative(view.segments, view.previous.segments)}" rel="prev"><small>Previous</small>${esc(view.previous.title)}</a>`,
    view.next === undefined
      ? '<span></span>'
      : `<a class="next" href="${relative(view.segments, view.next.segments)}" rel="next"><small>Next</small>${esc(view.next.title)}</a>`,
  ].join('');
  return `${head(title, view.description, root, canonical)}
<body>
${topbar(root)}
<div class="layout">
${sidebar(view.nav, view.segments)}
<main id="main" tabindex="-1">
<article>
<p class="eyebrow">${esc(view.section)}</p>
<h1>${esc(view.title)}</h1>
${view.html}
<p class="edit"><a href="${view.editUrl}">${esc(view.editLabel)}</a></p>
<nav class="pager" aria-label="Pages">${pager}</nav>
</article>
${FOOTER}
</main>
${toc}
</div>
<div class="scrim" hidden></div>
</body>
</html>
`;
}

/** The 404 page can be served at any depth, so it uses absolute URLs of the site itself. */
export function renderNotFound(siteUrl: string): string {
  const origin = siteUrl;
  const csp = CSP.replace("script-src 'self'", `script-src 'self' ${origin}`)
    .replace("style-src 'self'", `style-src 'self' ${origin}`)
    .replace("img-src 'self' data:", `img-src 'self' data: ${origin}`);
  return `${head('Page not found · Kipkit Docs', 'This page does not exist.', `${origin}/`, `${origin}/404.html`, csp)}
<body>
${topbar(`${origin}/`, false)}
<div class="layout narrow">
<main id="main" tabindex="-1">
<article>
<p class="eyebrow">404</p>
<h1>Page not found</h1>
<p>That page does not exist, or it moved. Start from the <a href="${origin}/">home page</a> or the <a href="${origin}/first-app/">first app guide</a>.</p>
</article>
</main>
</div>
</body>
</html>
`;
}
