import type { Manifest } from '@kipkit/manifest';
import { displayCode } from './registry.ts';

export interface InstallPageInput {
  manifest: Manifest;
  code: string;
  qrSvg?: string;
}

const ESCAPES: Record<string, string> = {
  '&': '&amp;',
  '<': '&lt;',
  '>': '&gt;',
  '"': '&quot;',
  "'": '&#39;',
};

function escapeHtml(value: string): string {
  return value.replace(/[&<>"']/g, (character) => ESCAPES[character] ?? character);
}

// The registry base is only known where the page is served, so the deep link is built in the page.
const DEEP_LINK_SCRIPT = `const base = location.href.slice(0, location.href.indexOf('/i/'));
const code = document.body.dataset.code;
document.getElementById('icon').src = base + '/apps/' + code + '/icon.png';
document.getElementById('open').href = 'kipkit://install?r=' + encodeURIComponent(base) + '&c=' + code;
document.getElementById('reference').textContent = code + '@' + base.replace(/^https?:\\/\\//, '');`;

/** Static `/i/{code}` page. docs/specs/registry-protocol.md#icode-page */
export function renderInstallPage({ manifest, code, qrSvg }: InstallPageInput): string {
  const name = escapeHtml(manifest.name);
  const author = escapeHtml(manifest.author.name);
  const description = manifest.description ? `<p>${escapeHtml(manifest.description)}</p>` : '';
  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src 'self' data:; style-src 'unsafe-inline'; script-src 'unsafe-inline'">
<title>${name} · kipkit</title>
<style>
body { font-family: system-ui, sans-serif; max-width: 28rem; margin: 3rem auto; padding: 0 1rem; text-align: center; color: #1f2937; }
img.icon { width: 96px; height: 96px; border-radius: 22px; }
.code { font: 600 1.5rem ui-monospace, monospace; letter-spacing: .1em; }
a.button { display: inline-block; margin: 1rem 0; padding: .75rem 1.5rem; border-radius: 999px; background: #2563eb; color: #fff; text-decoration: none; }
.qr svg { width: 200px; height: 200px; }
small { color: #6b7280; }
</style>
</head>
<body data-code="${code}">
<img id="icon" class="icon" alt="">
<h1>${name}</h1>
<p>by ${author} · version ${escapeHtml(manifest.version)}</p>
${description}
<p class="code">${displayCode(code)}</p>
<a id="open" class="button" href="#">Open in kipkit</a>
${qrSvg ? `<div class="qr">${qrSvg}</div>` : ''}
<p><small>In the kipkit app: Add app → paste <span id="reference">${code}</span> or scan this page's QR.</small></p>
<script>${DEEP_LINK_SCRIPT}</script>
</body>
</html>
`;
}
