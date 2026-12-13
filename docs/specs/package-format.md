# `.kip` package format

**Status:** Draft · **Version:** 1.1 · **Last updated:** 2026-12-12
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
