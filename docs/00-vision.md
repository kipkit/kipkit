# Vision and scope

**Status:** Normative · **Version:** 2 · **Last updated:** 2026-12-14

## Problem

More and more people build small tools with AI (dashboards, trackers, utilities). Today, to use them on a phone or share them, you have to:

- keep them running on a server, or
- package each app with Electron or Tauri per platform, with installers and signing, or
- settle for a PWA without scheduled local notifications or background tasks.

## Proposal

A **launcher** that installs web mini apps from a **link, code or QR**, runs them **isolated** and, through an **SDK with permissions**, gives them controlled native capabilities. An open format plus tools (CLI, MCP, skill) designed so an AI produces and publishes valid apps on the first try.

## Positioning

Kipkit is presented as **the new way to make simple, fast apps with AI**: describe the app, publish it with one command, open it with a code. The launcher is the means, not the product, so public copy (website, stores, posts) leads with that idea and names platforms only as a fact ("Android today; Windows will follow"), never in the headline. Decided by the owner on 2026-12-14.

## Kipkit vs a PWA

The single source for this comparison (the landing page copies from here). Only claims we can show are allowed; performance claims need a published measurement first.

| | PWA | Kipkit app |
| --- | --- | --- |
| Install | From a hosted website, through the browser menu | Code, link or QR from any static registry, even your PC |
| Offline | Only what the service worker cached; the browser may evict it under storage pressure | The whole signed package is on the device; nothing is evicted |
| Opening | Browser engine plus service worker start; first visit needs the network | Served from local disk, no service worker *(time to first paint: to be measured and published)* |
| Scheduled notifications | Not available (Notification Triggers was abandoned) | `host.schedule` (M7) |
| Background work | Periodic Background Sync: Chromium only, engagement-gated, hours apart | Periodic tasks (phase 2) |
| Code integrity | The server can change the code at any time | Signed; updates only from the same author key |
| Network | Any site by default | Denied by default; only declared domains |
| Secrets | Plain web storage | Encrypted with the Android Keystore (phase 2) |
| Reach | Every browser, including iOS | Needs the launcher (Android first, Windows in phase 3) |

## Product principles

1. **The web as usual.** Anything that compiles to static HTML, CSS, JS and WASM works (React, Angular, Vue, Svelte, Vite, npm). We do not invent a UI framework.
2. **Secure by default.** Per-origin isolation, network denied by default, explicit permissions, signed packages.
3. **No mandatory server.** A registry can be a folder of static files or your PC. The hosted backend is optional and future.
4. **Graceful degradation.** The same package runs in a browser (without native capabilities) and in the launcher (with them).
5. **Built for AI.** Schemas, types, skill and MCP are product, not extras.

## Scope

| In | Out (for now) |
| --- | --- |
| Android launcher (phase 1), Windows (phase 3) | iOS with native capabilities (blocked by Apple guideline 4.7.2) |
| `.kip` format, `host.*` SDK, permissions | Native code inside packages |
| Static registry and `kipkit serve` on a PC | Hosted backend (designed in `specs/backend.md`, not built) |
| CLI, local MCP server, skill | Public store with discovery and ratings |
| Local notifications and background tasks | Remote push (needs the backend) |

## Business model

Open core ([ADR 0014](adr/0014-open-core-license-and-business-model.md)):

- **Free and Apache-2.0:** launchers, SDK, CLI, MCP server, skills, format, self-hosted registry; personal accounts and sign-in, private apps.
- **Paid:** enterprise features companies need to roll Kipkit out (enterprise SSO, audit log, admin console, app approval), and Kipkit Cloud (hosted registry, push, backup and sync, AI app builder with credits).
- **Who it is for:** developers and company teams that build internal tools with any AI and need a private, cross-device home for them. Not a consumer "make a mini app" product, where large players already compete.

## Non-goals

- Not a general browser: an app cannot navigate outside its origin.
- Not a replacement for heavy native apps (3D games, apps needing specific hardware).
- On Android, does not run server backends (Node, Python, .NET) inside the package; on desktop they come with phase 3 ([ADR 0012](adr/0012-app-backends-on-desktop-android-alpha-first.md)). Those live elsewhere and are declared as network access, or are rewritten for the browser (WASM, SQLite in WASM).

## Glossary

| Term | Meaning |
| --- | --- |
| **App** / **mini app** | A web package installed in the launcher |
| **Package** (`.kip`) | Zip with `index.html`, assets and `manifest.json` |
| **Manifest** | `manifest.json`: identity, version, permissions and tasks of the app |
| **Launcher** | Native app that installs, isolates and runs packages. On Android it is a **regular app** with its own in-app grid of mini apps, **not** a home-screen replacement (ADR 0008) |
| **Host** | The part of the launcher that serves the SDK (bridge, permissions, scheduler) |
| **SDK** | The `host.*` library apps use to request capabilities |
| **Registry** | Server (static or hosted) packages are downloaded from |
| **Code** | Short identifier of an app within a registry (`K7Q2XM`) |
| **Full reference** | Code + registry (`K7Q2XM@registry.example`) |
| **Author key** | Ed25519 key pair an author signs packages with |
| **TOFU** | *Trust on first use*: the key seen at first install is pinned for that app |
| **Task** | Script declared in the manifest that the host runs in the background |
