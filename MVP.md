# MVP kickoff

> Hand this file to the AI that starts the project. Read [`CLAUDE.md`](CLAUDE.md) first; this file decides **what** to build first and in **which order**. Specs in `docs/specs/` decide **how**.

## Goal

Prove the full loop end to end:

> "I ask Claude for an app → `kipkit publish` on my PC → I scan a QR on my phone → the app installs inside the Android app → it sends me a notification."

## Fixed decisions for the MVP

1. **The Android app is a regular app.** It has a normal icon in the phone's app drawer and its own in-app grid of installed mini apps. It is **not** a home-screen launcher. ([ADR 0008](docs/adr/0008-regular-android-app-and-pc-as-registry.md))
2. **The developer's PC is the server.** `kipkit serve` serves a static registry folder on `127.0.0.1:8787`. The phone reaches it in one of two ways:
   - **USB (development):** `adb reverse tcp:8787 tcp:8787`, and the app uses `http://127.0.0.1:8787` in developer mode.
   - **Anywhere (daily use):** `tailscale serve` exposes the same port over HTTPS at `https://<pc-name>.<tailnet>.ts.net`.
   No other hosting, no accounts, no backend.
3. **Start from zero.** Empty repository; these docs are the only input.
4. **English everywhere.**
5. **Features are cut, security is not.** Per-app origin, origin-scoped bridge, network denied by default, strict ZIP validation and package signing are all in the MVP.

## Scope

| In the MVP | Out (after the MVP) |
| --- | --- |
| CLI: `keys`, `new` (vanilla template), `validate`, `pack` (signed, deterministic), `registry init`, `targets` (folder only), `publish`, `serve`, `doctor` | `kipkit dev` with permission panel, SSH/hosted targets, `login`, `open` |
| SDK: `host.has`, `host.app`, `host.storage`, `host.notify`, `host.schedule`, `host.cancel`, `host.scheduled`, browser polyfill | `secrets`, `files`, `clipboard`, background tasks (QuickJS) |
| Android: app grid, add via paste or QR, review sheet, download + verify (SHA-256, signature, key TOFU, version), install animation, run in WebView, uninstall, clear data | Daily background update check (the MVP checks when the launcher or the app opens), key rotation, App Links, `.kip` file import |
| Notifications: immediate + inexact scheduled, one channel per app, rescheduled after reboot | Exact alarms (`notifications.exact`) |
| MCP: `kipkit_status`, `kipkit_validate`, `kipkit_pack`, `kipkit_publish` | Other MCP tools |
| Tests: contract fixtures, `SEC-*` listed per milestone, E2E-01, E2E-03, E2E-04 | Remaining E2E, Windows, backend |

Packages that declare out-of-scope permissions or `tasks` still install. The review sheet marks those items as "Not available yet" and `host.has()` returns `false` for them.

## Milestones

Do them **in order**, one at a time. Each one ends with `/close-task` (docs, STATUS, CHANGELOG updated). Do not start out-of-scope work.

### M0 — Bootstrap the repository

- `git init`, `.gitignore` (Node, Gradle, Android Studio, generated `fixtures/**/*.kip`, `.env*`).
- pnpm workspace with `packages/manifest`, `packages/sdk`, `packages/cli`, `packages/mcp-server`; current Node LTS pinned in `.nvmrc`.
- `tsconfig.base.json` (`strict`, ESM, `NodeNext`), ESLint (flat config), Prettier, Vitest.
- Root scripts: `pnpm check` (types + lint), `pnpm test`, `pnpm build`.
- `launcher-android/`: new Compose project (Kotlin DSL, version catalog, `minSdk 26`) with modules `:core-package`, `:core-registry`, `:storage`, `:runtime`, `:app` (see `docs/specs/launcher-android.md`).
- `fixtures/` skeleton with `packages/build.ts`.
- GitHub Actions: `pnpm check && pnpm test` and `./gradlew test` on every push.
- Fill in the Commands table in `CLAUDE.md`.

**Done when:** a fresh clone runs `pnpm install && pnpm check && pnpm test` and `./gradlew test` green.

### M1 — Manifest, package validation and signing (TypeScript)

- `packages/manifest`: load `docs/schemas/*.json`, semantic rules, ZIP container rules, digest + Ed25519 verify.
- Fixtures for every package rule and signature case.

**Tests:** SEC-PKG-01..12, SEC-SIG-01..04.

### M2 — CLI core: keys, new, validate, pack

- Author key in the OS keychain only; `keys new|list|export|import`.
- `new` with the vanilla template (`index.html`, `manifest.json`, `icon.png`, SDK import).
- `pack`: deterministic and signed. `--json` output on every command.

**Tests:** SEC-CLI-01, SEC-CLI-03, integration tests on temp folders.

### M3 — The PC as registry: registry init, targets, publish, serve

- `registry init`, `targets add|list|remove` (folder type only), `publish --to <target>` (assigns code, writes metadata, package, icon, `/i/{code}` page), `serve` on `127.0.0.1` printing URL + QR.
- `doctor` checks Node, keychain, author key, targets, `adb`, and whether `tailscale` is available.

**Tests:** SEC-CLI-02; integration test: publish → serve → fetch metadata → validates against the schema → SHA-256 matches.

### M4 — SDK and browser polyfill

- `packages/sdk`: `host.d.ts`, bridge client, polyfill (storage in prefixed `localStorage`, `notify` via `Notification`, `schedule` unsupported).

**Tests:** bridge message validation; one Playwright test that a vanilla app runs with the polyfill.

### M5 — Android core modules (JVM)

- `:core-package`: Kotlin validator + signature verification passing **the same fixtures** as M1.
- `:core-registry`: reference parsing (link, `code@host`, bare code → default registry), HTTP client, metadata validation.

**Tests:** SEC-PKG-01..12, SEC-SIG-01..06, SEC-REG-01..07 (OkHttp `MockWebServer`).

### M6 — Android app: install and run

- App grid, "Add app" (paste field + QR scanner), registry settings (default registry = the PC URL), developer mode toggle (enables `http://127.0.0.1`).
- Install state machine with review sheet and progress-ring animation (`docs/specs/launcher-android.md` → Installation).
- Runtime: per-app origin, `WebViewAssetLoader`, CSP, interception, origin-scoped bridge, WebView settings table, navigation rules.
- `host.storage` backed by Room. Uninstall and clear data.

**Tests:** E2E-01, E2E-03; SEC-PKG-13, SEC-RT-01..04, 07, 09, 11, 12, 14..16, SEC-STO-03.

### M7 — Notifications

- `host.notify`, `host.schedule` (inexact `AlarmManager.setWindow`), `cancel`, `scheduled`; one `NotificationChannel` per app; reschedule on `BOOT_COMPLETED`; tapping opens the mini app.

**Tests:** E2E-04, SEC-BG-04, SEC-STO-02 (schedule quota).

### M8 — Minimal MCP and skill

- `kipkit mcp` over stdio with `kipkit_status`, `kipkit_validate`, `kipkit_pack`, `kipkit_publish`.
- Update `skills/kipkit-app-builder/SKILL.md` to the MVP tool set.

**Tests:** SEC-MCP-01..04, SEC-MCP-06.

## MVP done

All milestones closed, CI green, and the gate from `docs/05-roadmap.md`: **3 own tools used daily for 2 weeks** without install or notification failures, served from the PC.

## If a spec is missing a detail

Pick the simplest secure option, write it into the spec in the same change, and add a line to `docs/STATUS.md` → Recently done so the human can review it. Ask the human only if the choice is hard to reverse.
