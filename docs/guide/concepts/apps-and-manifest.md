---
title: Apps and the manifest
section: Concepts
order: 1
description: What a Kipkit app is, what is inside a .kip package and what manifest.json declares.
---

# Apps and the manifest

A Kipkit app is a **static web app**: HTML, CSS, JavaScript and WASM, built with any tool that produces static files (Vite, Angular CLI, Astro, plain files). There is no server code and no Node.js APIs in the app; backends live elsewhere and are reached over HTTPS.

## The `.kip` package

`kipkit pack` turns your built folder into one ZIP file with the extension `.kip`:

```text
my-app.kip
├── manifest.json          required
├── index.html             required (or the file named in "entry")
├── icon.png               required, a square PNG of at least 192×192
├── assets/…               anything else
├── tasks/…                background task scripts
└── _kipkit/signature.json added by `kipkit pack`
```

Packing is deterministic: the same content always produces the same bytes. A package without a signature is not installable. The container limits (size, number of files, compression) are in the [manifest reference](../reference/manifest.md#zip-container-rules).

## The manifest

`manifest.json` says who the app is and what it asks for. A small one:

```json
{
  "manifestVersion": 1,
  "id": "dev.me.my-app",
  "name": "My App",
  "version": "0.1.0",
  "author": { "name": "Me" },
  "icon": "icon.png",
  "minHostApi": 1,
  "permissions": ["notifications"],
  "network": { "connect": ["api.example.com"] }
}
```

| Field | Meaning |
| --- | --- |
| `id` | Reverse-domain name, such as `dev.me.my-app`. It is the app's stable identity and never changes between versions. |
| `version` | Semantic version. Every release must be **greater** than the one before; the launcher refuses a lower one. |
| `permissions` | What the app may do. See [Permissions](permissions.md). |
| `network.connect` | The only sites the app may reach. See [Network allowlist](network.md). |
| `tasks` | Background jobs. See [Background tasks](../develop/background-tasks.md). |
| `minHostApi` | The oldest SDK version the app needs. |

Every field, with its limits, is in the generated [manifest reference](../reference/manifest.md). `kipkit validate` checks all of it, plus rules a schema cannot express (the icon and entry files exist, tasks need the `background` permission, intervals are at least 15 minutes).

## What works and what does not

- Any static build works. Absolute paths like `/assets/app.js` work because each app has its own origin.
- Single-page apps with a history router work: an unknown path without an extension serves your entry page.
- Scripts, styles and fonts must be **bundled** in the package. The launcher loads them only from the package, even from a site you listed under `network.connect`. Declared sites cover `fetch`, WebSocket, images and media.
- `eval` and `new Function` do not work.
- `alert()`, `confirm()` and `prompt()` do nothing; build the confirmation into your page.
- Service workers are blocked. The app already works offline because it is installed.

More detail in the [framework compatibility notes](../reference/manifest.md#framework-compatibility).
