# `.kip` package format

**Status:** Draft · **Version:** 1.3 · **Last updated:** 2026-12-15
**Depends on:** [`permissions.md`](permissions.md), [`signing.md`](signing.md) · **Schema:** [`../schemas/manifest.schema.json`](../schemas/manifest.schema.json)

## Summary

A package is a ZIP file with the `.kip` extension containing a static web app and a `manifest.json`. Any tool that outputs static HTML, CSS, JS and WASM works (Vite, Angular CLI, etc.): you package the build output folder.

## Layout

```
my-app.kip
├── manifest.json          (required)
├── index.html             (required, or the file named in "entry")
├── icon.png               (required, or the file named in "icon")
├── assets/…               (free)
├── tasks/…                (background task scripts, if any)
└── _kipkit/
    ├── signature.json     (added by `kipkit pack`; see signing.md)
    └── rotation.json      (only when rotating the author key)
```

The `_kipkit/` directory is reserved. Authors MUST NOT put their own files there; validators reject any file in `_kipkit/` other than `signature.json` and `rotation.json` (see [`signing.md`](signing.md)). A package without `signature.json` is not installable.

## ZIP container rules

Every validator (CLI, launcher, backend) MUST apply these rules and reject the package with the listed error code. They exist for security (see `SEC-PKG-*` in [`../02-security.md`](../02-security.md)).

| Rule | Limit | Error |
| --- | --- | --- |
| Compression methods | *Store* and *Deflate* only | `E_PKG_COMPRESSION` |
| Compressed size | ≤ 50 MiB | `E_PKG_TOO_LARGE` |
| Total uncompressed size | ≤ 100 MiB, counted **during** extraction, never trusted from headers | `E_PKG_TOO_LARGE` |
| Per-file compression ratio | ≤ 100:1 | `E_PKG_ZIP_BOMB` |
| Number of entries | ≤ 5000 | `E_PKG_TOO_MANY_FILES` |
| Paths | UTF-8, `/` separator, no leading `/`, no empty, `.` or `..` segments, no `\`, no `:`, no control bytes, ≤ 255 bytes | `E_PKG_BAD_PATH` |
| Reserved directory | Nothing in `_kipkit/` (compared case-insensitively) except exactly `_kipkit/signature.json` and `_kipkit/rotation.json` | `E_PKG_BAD_PATH` |
| Duplicates | No repeated path, compared case-insensitively in Unicode NFC | `E_PKG_DUPLICATE` |
| Symlinks and special files | Forbidden: if the upper 16 bits of the external attributes hold a Unix file type, it MUST be a regular file (or a directory for names ending in `/`) | `E_PKG_BAD_ENTRY` |
| Directory entries | Allowed only as names ending in `/` with size 0; they are skipped after their path is checked | `E_PKG_BAD_ENTRY` |
| ZIP encryption | Forbidden (general purpose flag bits 0 or 6) | `E_PKG_ENCRYPTED` |
| Structure | Single disk, no ZIP64, central directory contiguous and immediately before the end record, local headers match the central directory (name and method), no overlapping entries, sizes and CRC-32 match after inflating | `E_PKG_CORRUPT` |
| Required files | `manifest.json`, the entry and the icon exist | `E_PKG_MISSING_FILE` |
| Icon | PNG, square, at least 192×192 (read from the `IHDR` chunk) | `E_PKG_BAD_ICON` |
| Manifest | Valid JSON, valid against the schema and the semantic rules below | `E_MANIFEST_INVALID` |
| Hosts (publish-time only) | No text file loads an undeclared host ([below](#publish-time-host-check)); other mentions are warnings | `E_UNDECLARED_HOST` |

Extraction MUST go to a temporary directory and be moved to its final place only if the whole package is valid (atomic install).

### Validation order

A package can break several rules at once; every implementation MUST report the first failure in this order, so all of them return the same code for the shared fixtures:

1. File size (`E_PKG_TOO_LARGE`).
2. ZIP structure and entry count, read from the central directory (`E_PKG_CORRUPT`, `E_PKG_TOO_MANY_FILES`).
3. For each entry, in central directory order: encryption, compression method, UTF-8 name and path rules, reserved directory, entry type, duplicates.
4. Inflate each file entry in order. The running total is checked **while** inflating (`E_PKG_TOO_LARGE`); the per-file ratio (uncompressed size ÷ compressed size) once the entry is complete (`E_PKG_ZIP_BOMB`); then size and CRC-32 against the headers (`E_PKG_CORRUPT`).
5. `manifest.json` exists (`E_PKG_MISSING_FILE`), parses (`E_MANIFEST_INVALID`), passes the schema and the task rules (`E_MANIFEST_INVALID`).
6. Entry, icon and task scripts exist (`E_PKG_MISSING_FILE`), then the icon check (`E_PKG_BAD_ICON`).
7. Signature verification as in [`signing.md`](signing.md) (`E_SIG_*`). A malformed `signature.json` counts as missing.
8. Publishing tools only: the [publish-time host check](#publish-time-host-check) (`E_UNDECLARED_HOST`).

Text is decoded as strict UTF-8 and a byte-order mark is **not** stripped: a `manifest.json` starting with a BOM is `E_MANIFEST_INVALID`.

Duplicate comparison: NFC-normalise, then lowercase with the locale-independent Unicode mapping (`toLowerCase()` in JS, `lowercase(Locale.ROOT)` in Kotlin). Directory names keep their trailing `/` for this comparison.

## Deterministic packing

`kipkit pack` MUST produce a byte-identical file for identical content:

- Entries sorted by path (UTF-8 byte order).
- Timestamp of every entry: 1980-01-01 00:00:00.
- No extra fields or comments.
- Deflate level 9 for text; *Store* for already-compressed formats (`png`, `jpg`, `webp`, `woff2`, `zip`).

This enables reproducible builds and a stable transport hash.

## Manifest

Full example:

```json
{
  "$schema": "https://kipkit.example/schemas/manifest-1.json",
  "manifestVersion": 1,
  "id": "dev.salex.jira-dashboard",
  "name": "Jira Dashboard",
  "description": "My open tickets and change alerts.",
  "version": "1.2.0",
  "author": { "name": "Salex", "url": "https://salex.dev" },
  "icon": "icon.png",
  "entry": "index.html",
  "minHostApi": 1,
  "permissions": ["notifications", "background", "secrets"],
  "network": {
    "connect": ["*.atlassian.net"]
  },
  "tasks": [
    { "id": "check-tickets", "script": "tasks/check.js", "every": "1h", "requiresNetwork": true }
  ]
}
```

### Fields

| Field | Required | Rule |
| --- | --- | --- |
| `manifestVersion` | Yes | Integer, `1` in this version |
| `id` | Yes | Lowercase reverse-domain notation, 2–8 segments, ≤ 128 chars. Stable app identity: MUST NOT change between versions |
| `name` | Yes | 1–40 chars, no control characters |
| `description` | No | ≤ 280 chars |
| `version` | Yes | Strict SemVer 2.0. Every release MUST be greater than the previous one |
| `author.name` | Yes | 1–60 chars. Informational: the real author identity is the key (see `signing.md`) |
| `author.url` | No | `https` URL |
| `icon` | Yes | Path to a square PNG, min 192×192, recommended 512×512 |
| `entry` | No | Start HTML path. Default `index.html` |
| `minHostApi` | Yes | Minimum host API version (see `sdk-api.md`). The launcher rejects the package if its API is older (`E_HOST_TOO_OLD`) |
| `permissions` | No | List from the [`permissions.md`](permissions.md) catalog. No duplicates. Unknown → `E_MANIFEST_INVALID` |
| `network.connect` | No | Host patterns the app may reach over HTTPS/WSS. See permissions.md → Network |
| `network.lan` | No | `true` allows local-network hosts. Shown with a warning on the review sheet |
| `tasks` | No | At most 5. Requires the `background` permission |
| `tasks[].id` | Yes | `[a-z0-9-]{1,32}`, unique within the app |
| `tasks[].script` | Yes | Path to a `.js` file in the package (ES module, no DOM) |
| `tasks[].every` | Yes | `Nm`, `Nh` or `Nd`. Minimum `15m` |
| `tasks[].at` | No | `HH:MM` local time. Only with `every` in days |
| `tasks[].requiresNetwork` | No | If `true`, the host runs it only when online |

### Semantic rules (beyond the schema)

- `icon`, `entry` and `tasks[].script` paths MUST exist in the package.
- If `tasks` is present, `permissions` MUST include `background`.
- `tasks[].every` MUST be at least `15m`.
- `tasks[].at` is only valid when `every` is in days.
- `tasks[].id` values are unique within the app.

## Publish-time host check

A deterrent, **not** the security boundary: the launcher enforces `network.connect` at run time (CSP and request interception, [`../02-security.md`](../02-security.md)). It catches the mistake of using a host the manifest does not declare before the package is published, so the author fixes it instead of finding a blocked request on a phone.

Tools that publish (`kipkit validate`, `pack`, `publish`, the MCP `kipkit_validate` tools, registry checks and a future hosted registry) scan every text file for absolute `https`/`wss` URLs (and `//host` protocol-relative ones) whose host is neither declared nor an allowed non-network case, and sort each finding by **where the URL sits**:

| Severity | When | Effect |
| --- | --- | --- |
| **Error** `E_UNDECLARED_HOST` | The URL is in a **load position**: the WebView would fetch it | Blocks `validate`, `pack`, `publish` and `registry check` |
| **Warning** `W_UNDECLARED_HOST` | Any other mention: a plain string, a link or embed builder, an OAuth endpoint, documentation or error text in a bundled library | Printed, never blocks. `validatePackage` returns it in `warnings`; MCP tools return a `warnings[]` array |

A host is reported once per file, with the first line (file, line and host in the message; never file content). If a file loads a host anywhere, only the error is reported for it. Launchers do **not** apply the check: an installed package is never rejected for it (the runtime already blocks the request), and fixtures with `"scope": "publish"` in `expected.json` are skipped by the Kotlin contract test.

Load positions (error):

| Where | Positions |
| --- | --- |
| HTML and SVG attributes | `src`, `srcset`, `imagesrcset`, `poster`, `data` of `<object>`, `action`, `formaction`, `background`, `ping`, `href` of `<base>`, of `<link>` (unless its `rel` is only `canonical`, `alternate`, `author`, `license`, `help`, `bookmark`, `prev`, `next`, `me`, `search`, `external`, `nofollow`, `noopener`, `noreferrer`, `tag`, `privacy-policy`, `terms-of-service`) and of the SVG `image`, `use`, `script`, `feImage` and `mpath`, `content` of `<meta http-equiv="refresh">`, `manifest` of `<html>`, `style` attributes (`url()`, `@import`) |
| CSS (`.css`, `<style>`) | `url()` and `@import` |
| Script (`.js` `.mjs` `.cjs` `.ts`…, `<script>`, `on*` attributes, background task scripts) | A string or static-prefix template literal that is the first argument of `fetch(`, `new WebSocket(`, `new EventSource(`, `navigator.sendBeacon(`, `import(`, `importScripts(`, `new Worker(` / `new SharedWorker(` / `new Request(`, `axios(`, `$.get/post/ajax(`, or the URL of `xhr.open("GET", url)`; a static `import … from "url"`; the value of `.src`, `.srcset` or `.poster` assignments and of `setAttribute("src" …)`; `.href =` / `setAttribute("href" …)` only in a file that also gives some element a loading `rel` (`stylesheet`, `preload`, `icon`…); HTML text in a string (`<img src="…">`, `<link href="…">`); CSS `url(…)` in a string |

Everything else is a warning: any other string in code (an `embedUrl()` builder that returns `null` in Kipkit, a Google Calendar link builder, `authorizationEndpoint` for `host.auth.open`), a `<link rel="canonical">` or `data-*` attribute, `<meta content>`, and every URL in `.json`, `.webmanifest`, `.geojson` and non-script `<script type>` data (the launcher does not read web manifests). Vendored and minified bundles (`vendor/`, `*.min.js`) follow the same rules: their documentation and error-message URLs are warnings, a request to an undeclared host would still be an error. `host.auth.open` URLs are never fetched by the WebView (they open in the system browser after consent), so the manifest declares no auth hosts and none are needed: they are warnings at most.

| Scanned | How |
| --- | --- |
| `.html` `.htm` `.xhtml` `.svg` `.xml` | Tags are parsed. Attribute values, `//host` protocol-relative URLs and the content of `<script>` and `<style>` are checked. Comments and text between tags are not |
| `.js` `.mjs` `.cjs` `.ts` `.tsx` `.jsx` and background task scripts | Comments are skipped (strings, templates and regular expressions are tracked so a `//` inside a string is not taken for one); every URL in code and strings is classified, plus string literals that start with `//host.tld` |
| `.css` | Comments skipped; `url()`, `@import` and any URL |
| `.json` `.webmanifest` `.geojson` | Every string, including `https:\/\/` escapes (warnings only) |

Not scanned: `manifest.json` (`author.url` and `$schema` are information), `_kipkit/`, images, fonts, WASM, `.md`, `.txt`, `.csv`, `.map` and any other extension.

Allowed without a finding:

- A host matching `network.connect` (wildcards cover subdomains, not the apex; a declared port must match; no port means 443) and, with `network.lan`, the local suffixes.
- Cleartext `http://` and `ws://` URLs: the runtime refuses cleartext, so they reach nothing. This also covers XML namespaces and license links, which are nearly always `http://`.
- Namespace, schema and documentation hosts that are never fetched (`www.w3.org`, `purl.org`, `schema.org`, `json-schema.org`, `schemas.openxmlformats.org`, `reactjs.org`…; the list lives in `packages/manifest/src/hosts.ts`), the placeholder hosts `example.com/net/org` and the `.example`, `.invalid` and `.test` names.
- Text and navigation rather than requests: the `href` of `<a>` and `<area>` (an external link asks the user first, SEC-RT-08), `placeholder`, `title`, `alt` and `aria-label` values, a URL inside a sentence, one that ends in `…` or `...`, and the string given to `open(` (`window.open`, `host.auth.open`), `location.href =`, `location.assign(` or `location.replace(`.
- A host built at run time (`https://${host}/x`, `"https://" + host`) cannot be seen.

Known misses are anything the author builds dynamically or obfuscates, and a URL that reaches `fetch` through a variable; the runtime blocks those. A warning is not an error to fix: declare the host only if the app really contacts it (declaring a host the app never uses shows users a host it never contacts).

## Framework compatibility

Any build that outputs static files works. Limits:

- No SSR or server code (Next.js and Nuxt only with static export).
- No Node modules (`fs`, `net`…) in app code.
- Scripts, styles and fonts are always bundled: the CSP loads them only from the package, even from a domain in `network.connect`. Declared domains cover `fetch`/WebSocket, images and media.
- Absolute paths (`/assets/x.js`) work because each app has its own origin.
- SPA routers work: the resource server returns `entry` for any extension-less path that does not exist.
- Inline scripts work (single-file HTML apps are fine); `eval` does not (see ADR 0006).

## Format versioning

`manifestVersion` only changes on breaking changes (ADR required). New optional fields do not change it; a launcher MUST ignore unknown top-level fields **only** when `manifestVersion` matches its own, and MUST reject unknown permissions.
