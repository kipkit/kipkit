# Roadmap

**Status:** Normative · **Version:** 1 · **Last updated:** 2026-12-12

Each phase unlocks only when the previous gate is met. If a gate is missed, stop and rethink before investing further.

> **Current plan:** phases 0 and 1 are delivered together as the MVP, with a reduced scope and the developer's PC as the registry. See [`../MVP.md`](../MVP.md). Items listed below but excluded there move to phase 2.

## Phase 0 — Format, SDK and CLI

**Goal:** the format and SDK work in the browser with real tools.

- `packages/manifest`, contract fixtures.
- `packages/sdk` with browser polyfill.
- CLI: `new`, `validate`, `pack`, `keys`, `dev`, `registry init`, `publish` to folder targets, `serve`.
- `kipkit-app-builder` skill (first version).

**Gate:** 3 own tools (Jira dashboard + 2) packaged and working in the browser with the polyfill.

## Phase 1 — Android launcher (MVP)

**Goal:** prove what a PWA cannot do.

- Install via link, code or QR from a configured registry; local `.kip` as fallback.
- Review sheet, verification (hash, signature, TOFU), install animation.
- In-app app grid, per-origin isolation, origin-scoped bridge, CSP from permissions.
- `host.storage`, `host.secrets`, `host.notify`, `host.schedule` (inexact alarms).
- Permission sheet and per-app settings (revoke, clear data, uninstall).
- Local MCP server with `validate`, `pack`, `publish`, `serve`.

**Gate:** 3 or more apps used daily for 2 weeks without install or notification failures.

**Android alpha:** before that gate, the Android app ships publicly as a frontend-only alpha ([ADR 0012](adr/0012-app-backends-on-desktop-android-alpha-first.md)); its checklist lives in `STATUS.md`.

## Phase 2 — Tasks, full permissions and AI workflow

- Background tasks with QuickJS.
- `host.files` (pickers), wildcard network permissions.
- Automatic updates with re-consent when permissions grow.
- `https` App Link callback for `host.auth` once the production domain serves `assetlinks.json` ([ADR 0011](adr/0011-generic-browser-sign-in.md)); launcher-mediated token request for providers whose token endpoint lacks CORS, if apps need it.
- Vite plugin, per-framework templates.

**Gate:** 20 active external users and no security incident.

## Phase 3 — Desktop launcher (Windows + Linux) and install links

- Desktop launcher for Windows and Linux (macOS to follow from the same code; direction: Rust + Tauri 2, paused, see [`STATUS.md`](STATUS.md)), with **app backends**: an app part that runs Node, Python or other server code and a local database next to the frontend ([ADR 0012](adr/0012-app-backends-on-desktop-android-alpha-first.md)). Stack decided in its own ADR.
- Verified App Links for the production domain, `kipkit://` scheme.
- `.xdc` (Webxdc) import with a local shim.
- Public `llms.txt`.

**Gate:** 5 or more apps per weekly active user.

## Phase 4 — Hosted backend and services

- Accounts, authenticated publishing, production registry.
- Paid services: encrypted sync, remote push, self-hosted enterprise edition.

See [`specs/backend.md`](specs/backend.md).
