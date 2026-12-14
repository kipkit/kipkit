// HTML templates for every page. Output is static: the only script is
// site.js (copy buttons), and the hero animation is CSS.

import { content, languages, snippet, type Content, type Lang } from './content.ts';
import { CONTROLLER } from './legal.ts';

export const ORIGIN = 'https://kipkit.dev';
export const CONTACT = 'contact@kipkit.dev';
export const REPO = 'https://github.com/kipkit/kipkit';
// An example install code for the hero; not a real app yet.
export const EXAMPLE_CODE = ['K', '7', 'Q', '2', 'X', 'M'] as const;

export interface Download {
  version: string;
  file: string;
  sha256: string;
  bytes: number;
}

type PageKind = 'home' | 'privacy';

const escapeMap: Record<string, string> = {
  '&': '&amp;',
  '<': '&lt;',
  '>': '&gt;',
  '"': '&quot;',
  "'": '&#39;',
};

export function esc(text: string): string {
  return text.replace(/[&<>"']/g, (ch) => escapeMap[ch] ?? ch);
}

// The brand mark (brand/kipkit-mark.svg) with the K in currentColor, so it
// follows the text colour of wherever it is placed.
export const mark = `<svg class="mark" viewBox="0 0 1000 1000" aria-hidden="true" focusable="false">
<path fill="currentColor" d="M189.082,251 A83,83 0 0,1 272.082,168 L272.082,168 A83,83 0 0,1 355.082,251 L355.082,749 A83,83 0 0,1 272.082,832 L272.082,832 A83,83 0 0,1 189.082,749 Z"/>
<path fill="currentColor" d="M400.082,388.561 A16,16 0 0,1 404.769,377.248 L592.049,189.967 A75,75 0 0,1 698.115,189.967 L698.115,189.967 A75,75 0 0,1 698.115,296.033 L427.396,566.752 A16,16 0 0,1 400.082,555.439 Z"/>
<path fill="currentColor" d="M525.261,553.74 A16,16 0 0,1 547.888,553.74 L698.115,703.967 A75,75 0 0,1 698.115,810.033 L698.115,810.033 A75,75 0 0,1 592.049,810.033 L441.822,659.806 A16,16 0 0,1 441.822,637.179 Z"/>
<path fill="#FFC93C" d="M707.959,371.042 A34,34 0 0,1 756.043,371.042 L860.959,475.958 A34,34 0 0,1 860.959,524.042 L756.043,628.958 A34,34 0 0,1 707.959,628.958 L603.043,524.042 A34,34 0 0,1 603.043,475.958 Z"/>
</svg>`;

function pathOf(lang: Lang, kind: PageKind | '404'): string {
  return kind === '404' ? content[lang].home.path : content[lang][kind].path;
}

function head(lang: Lang, kind: PageKind | '404', title: string, description: string): string {
  const c = content[lang];
  const alternates =
    kind === '404'
      ? ''
      : languages
          .map(
            (l) =>
              `<link rel="alternate" hreflang="${content[l].code}" href="${ORIGIN}${pathOf(l, kind)}">`,
          )
          .join('\n') +
        `\n<link rel="alternate" hreflang="x-default" href="${ORIGIN}${pathOf('en', kind)}">`;
  const canonical =
    kind === '404' ? '' : `<link rel="canonical" href="${ORIGIN}${pathOf(lang, kind)}">`;
  const url = `${ORIGIN}${pathOf(lang, kind)}`;
  const otherLocales = languages
    .filter((l) => l !== lang)
    .map((l) => `<meta property="og:locale:alternate" content="${content[l].locale}">`)
    .join('\n');
  return `<!doctype html>
<html lang="${c.code}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${esc(title)}</title>
<meta name="description" content="${esc(description)}">
${kind === '404' ? '<meta name="robots" content="noindex">' : ''}
${canonical}
${alternates}
<meta name="theme-color" content="#2E3CFF">
<link rel="icon" href="/favicon.svg" type="image/svg+xml">
<link rel="preload" href="/fonts/unbounded-latin-wght-normal.woff2" as="font" type="font/woff2" crossorigin>
<link rel="stylesheet" href="/site.css">
<meta property="og:type" content="website">
<meta property="og:site_name" content="Kipkit">
<meta property="og:locale" content="${c.locale}">
${otherLocales}
<meta property="og:title" content="${esc(title)}">
<meta property="og:description" content="${esc(description)}">
<meta property="og:url" content="${url}">
<meta property="og:image" content="${ORIGIN}/og-${lang}.png">
<meta property="og:image:width" content="1200">
<meta property="og:image:height" content="630">
<meta name="twitter:card" content="summary_large_image">
<script type="module" src="/site.js"></script>
</head>`;
}

// Links to the same page in every language; the current one is marked.
function languageLinks(lang: Lang, kind: PageKind | '404'): string {
  return languages
    .map((l) => {
      const current = l === lang ? ' aria-current="page"' : '';
      return `<li><a href="${pathOf(l, kind)}" hreflang="${content[l].code}" lang="${content[l].code}"${current}>${esc(content[l].name)}</a></li>`;
    })
    .join('\n');
}

function header(lang: Lang, kind: PageKind | '404', onBlue: boolean): string {
  const c = content[lang];
  const home = c.home.path;
  return `<a class="skip" href="#content">${esc(c.skip)}</a>
<header class="site-header${onBlue ? ' on-blue' : ''}">
<a class="brand" href="${home}">${mark}<span>kipkit</span></a>
<nav aria-label="${esc(c.nav.label)}">
<ul role="list">
<li><a href="${home}#build">${esc(c.nav.build)}</a></li>
<li><a href="${home}#download">${esc(c.nav.download)}</a></li>
<li class="lang">
<button type="button" class="lang-button" popovertarget="lang-menu" aria-controls="lang-menu" aria-label="${esc(c.nav.language)}: ${esc(c.name)}"><span class="globe" aria-hidden="true"></span>${esc(c.name)}</button>
<ul id="lang-menu" class="lang-menu" popover="auto" role="list">
${languageLinks(lang, kind)}
</ul>
</li>
</ul>
</nav>
</header>`;
}

function footer(lang: Lang, kind: PageKind | '404'): string {
  const c = content[lang];
  return `<footer class="site-footer">
<p>${esc(c.footer.license)}</p>
<ul role="list">
<li><a href="mailto:${CONTACT}">${esc(c.footer.contact)}: ${CONTACT}</a></li>
<li><a href="${c.privacy.path}">${esc(c.footer.privacy)}</a></li>
<li><a href="${REPO}">${esc(c.footer.source)}</a></li>
<li><a href="${REPO}/issues/new/choose">${esc(c.footer.issues)}</a></li>
</ul>
<nav class="footer-langs" aria-label="${esc(c.footer.languages)}">
<ul role="list">
${languageLinks(lang, kind)}
</ul>
</nav>
</footer>`;
}

// One sentence per line, so a two-sentence headline never breaks mid-sentence.
function sentences(text: string): string {
  return text
    .split(/(?<=[.!?])\s+/)
    .map((s) => `<span class="sentence">${esc(s)}</span>`)
    .join(' ');
}

function hero(c: Content): string {
  const code = EXAMPLE_CODE.join('');
  const keys = EXAMPLE_CODE.map((ch) => `<span class="key">${ch}</span>`).join('');
  const installed = c.hero.apps
    .map(
      (name) =>
        `<li class="tile"><span class="tile-icon" aria-hidden="true">${esc(name.charAt(0))}</span><span>${esc(name)}</span></li>`,
    )
    .join('');
  return `<section class="hero" aria-labelledby="hero-title">
<div class="hero-copy">
<h1 id="hero-title">${sentences(c.hero.title)}</h1>
<p class="lead">${esc(c.hero.lead)}</p>
<p class="actions">
<a class="button spark" href="#download">${esc(c.hero.download)}</a>
<a class="button ghost" href="#build">${esc(c.hero.build)}</a>
</p>
<p class="platforms">${esc(c.hero.platforms)}</p>
</div>
<figure class="install" aria-label="${esc(c.hero.codeLabel)}: ${code}">
<div class="code" aria-hidden="true">${keys}</div>
<figcaption>${esc(c.hero.exampleNote)}</figcaption>
<ul class="grid" role="list" aria-label="${esc(c.hero.gridLabel)}">
${installed}
<li class="tile new"><span class="tile-icon" aria-hidden="true">${esc(c.hero.newApp.charAt(0))}</span><span>${esc(c.hero.newApp)}</span></li>
</ul>
</figure>
</section>`;
}

function steps(c: Content): string {
  const items = c.steps.items
    .map(
      (s) => `<li>
<h3>${esc(s.title)}</h3>
<p>${esc(s.text)}</p>
${s.code ? `<p><code>${esc(s.code)}</code></p>` : ''}
</li>`,
    )
    .join('\n');
  return `<section class="band steps" aria-labelledby="steps-title">
<h2 id="steps-title">${esc(c.steps.title)}</h2>
<ol role="list">
${items}
</ol>
</section>`;
}

function comparison(c: Content): string {
  const rows = c.comparison.rows
    .map(
      (r) =>
        `<tr><th scope="row">${esc(r.topic)}</th><td data-label="${esc(c.comparison.web)}">${esc(r.web)}</td><td data-label="${esc(c.comparison.kipkit)}">${esc(r.kipkit)}</td></tr>`,
    )
    .join('\n');
  return `<section class="band compare" aria-labelledby="compare-title">
<h2 id="compare-title">${esc(c.comparison.title)}</h2>
<p class="section-lead">${esc(c.comparison.lead)}</p>
<div class="table-wrap" tabindex="0" role="region" aria-labelledby="compare-caption">
<table>
<caption id="compare-caption">${esc(c.comparison.caption)}</caption>
<thead><tr><td></td><th scope="col">${esc(c.comparison.web)}</th><th scope="col">${esc(c.comparison.kipkit)}</th></tr></thead>
<tbody>
${rows}
</tbody>
</table>
</div>
</section>`;
}

function safety(c: Content): string {
  const facts = c.safety.facts
    .map((f) => `<div><dt>${esc(f.term)}</dt><dd>${esc(f.text)}</dd></div>`)
    .join('\n');
  return `<section class="band safety" aria-labelledby="safety-title">
<h2 id="safety-title">${esc(c.safety.title)}</h2>
<dl>
${facts}
</dl>
</section>`;
}

function copyButton(target: string, label: string, c: Content): string {
  return `<span class="copy" data-copied-text="${esc(c.build.copied)}" data-failed-text="${esc(c.build.copyFailed)}">
<button type="button" class="copy-button" command="--copy" commandfor="${target}" aria-label="${esc(label)}"><span class="copy-icon" aria-hidden="true"></span></button>
<span class="tip" role="status"></span>
</span>`;
}

function build(c: Content): string {
  const points = c.build.points.map((p) => `<li>${esc(p)}</li>`).join('\n');
  return `<section class="band build" id="build" aria-labelledby="build-title">
<div class="build-copy">
<h2 id="build-title">${esc(c.build.title)}</h2>
<p class="section-lead">${esc(c.build.lead)}</p>
<ul>
${points}
</ul>
</div>
<figure class="snippet">
<figcaption>${esc(c.build.snippetLabel)}</figcaption>
<div class="copyable">
${copyButton('snippet', c.build.copy, c)}
<pre tabindex="0"><code id="snippet">${esc(snippet)}</code></pre>
</div>
</figure>
</section>`;
}

function megabytes(bytes: number): string {
  return `${(bytes / 1_000_000).toFixed(0)} MB`;
}

function download(c: Content, apk: Download | null): string {
  const body = apk
    ? `<p class="actions"><a class="button spark" href="/download/${esc(apk.file)}" download>${esc(c.download.button(apk.version, megabytes(apk.bytes)))}</a></p>
<p>${esc(c.download.sideload)} ${esc(c.download.requirements)}</p>
<div class="checksum copyable">
<span>${esc(c.download.checksum)}</span>
<code id="sha256">${esc(apk.sha256)}</code>
${copyButton('sha256', c.download.copyChecksum, c)}
</div>`
    : `<p>${esc(c.download.soonText)} ${esc(c.download.requirements)}</p>
<p class="actions"><a class="button spark" href="mailto:${CONTACT}?subject=${encodeURIComponent(c.download.soonSubject)}">${esc(c.download.soonAction)}</a></p>
<p class="note">${esc(c.download.soonNote)} <a href="${c.privacy.path}">${esc(c.footer.privacy)}</a></p>`;
  return `<section class="download" id="download" aria-labelledby="download-title">
<h2 id="download-title">${esc(c.download.title)}</h2>
${body}
</section>`;
}

function jsonLd(c: Content): string {
  const data = {
    '@context': 'https://schema.org',
    '@graph': [
      {
        '@type': 'SoftwareApplication',
        name: 'Kipkit',
        operatingSystem: 'Android 8.0+',
        applicationCategory: 'DeveloperApplication',
        description: c.home.description,
        url: `${ORIGIN}${c.home.path}`,
        inLanguage: c.code,
        license: 'https://www.apache.org/licenses/LICENSE-2.0',
        offers: { '@type': 'Offer', price: '0', priceCurrency: 'EUR' },
      },
      {
        '@type': 'Organization',
        name: 'Kipkit',
        url: ORIGIN,
        logo: `${ORIGIN}/favicon.svg`,
        email: CONTACT,
        sameAs: [REPO],
      },
    ],
  };
  // JSON in a <script> must not contain "</": escape "<" as \u003c.
  return `<script type="application/ld+json">${JSON.stringify(data).replace(/</g, '\\u003c')}</script>`;
}

export function homePage(lang: Lang, apk: Download | null): string {
  const c = content[lang];
  return `${head(lang, 'home', c.home.title, c.home.description)}
<body class="home">
${header(lang, 'home', true)}
<main id="content">
${hero(c)}
${steps(c)}
${comparison(c)}
${safety(c)}
${build(c)}
${download(c, apk)}
</main>
${footer(lang, 'home')}
${jsonLd(c)}
</body>
</html>
`;
}

export function privacyPage(lang: Lang): string {
  const c = content[lang];
  const sections = c.privacyPage.sections
    .map(
      (s) =>
        `<h2>${esc(s.title)}</h2>\n${s.paragraphs.map((p) => `<p>${esc(p.replace('{controller}', CONTROLLER || '[controller name missing]'))}</p>`).join('\n')}`,
    )
    .join('\n');
  return `${head(lang, 'privacy', c.privacy.title, c.privacy.description)}
<body class="page">
${header(lang, 'privacy', false)}
<main id="content" class="prose">
<h1>${esc(c.privacy.title.split(' | ')[0] ?? c.privacy.title)}</h1>
<p class="updated">${esc(c.privacyPage.updated)}</p>
${sections}
</main>
${footer(lang, 'privacy')}
</body>
</html>
`;
}

export function notFoundPage(): string {
  const c = content.en;
  // One message per language: the 404 page cannot know which one was wanted.
  const messages = languages
    .map((l) => {
      const t = content[l].notFound;
      return `<p lang="${content[l].code}">${esc(t.text)} <a href="${content[l].home.path}">${esc(t.back)}</a></p>`;
    })
    .join('\n');
  return `${head('en', '404', c.notFound.title, c.notFound.text)}
<body class="page">
${header('en', '404', false)}
<main id="content" class="prose">
<h1>${esc(c.notFound.title.split(' | ')[0] ?? '')}</h1>
${messages}
</main>
${footer('en', '404')}
</body>
</html>
`;
}
