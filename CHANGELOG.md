# Changelog

Format based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). The project will follow [SemVer](https://semver.org/) from its first published version.

Each versioned component is tagged with a prefix: `[format]`, `[sdk]`, `[registry]`, `[cli]`, `[mcp]`, `[android]`, `[windows]`, `[docs]`.

## [Unreleased]

### Changed

- `[format]` `[cli]` `[mcp]` Publish-time host check split by severity (package format 1.3, cli 1.4, mcp-server 1.5, `SEC-PKG-15`): an undeclared host in a **load position** (`fetch`/`WebSocket`/`import()`… calls, `src`, `srcset`, `<link href>`, CSS `url()`, `@import`, `<meta refresh>`…) still fails with `E_UNDECLARED_HOST`; any other mention (plain strings, link and embed builders, `host.auth.open` endpoints, vendored bundles' docs, JSON) is a `W_UNDECLARED_HOST` warning, printed by the CLI and returned in `warnings[]` by both `kipkit_validate` tools. DG Equipo 1.4.0 now passes with 11 warnings instead of 11 errors.
- `[android]` Release builds use R8 (shrink, optimise, obfuscate): the APK goes from 11.2 MB to 5.7 MB. Every library that loads code by name ships its own keep rules (WorkManager, Room, kotlinx-serialization, QuickJS, Tink, OkHttp, androidx.webkit); the launcher itself uses no reflection. `pnpm android-release build` keeps the R8 mapping next to the APK. First released in 0.2.1 (beta).
- `[android]` The launcher speaks six languages (launcher spec 1.13): English, Spanish, Portuguese, French, German and Italian, following the phone; Android 13+ lists Kipkit in the system's *App languages* and *Settings → Language* opens that screen. Every text moved to string resources (`UiText` for code without a `Context`). Also: the QR scanner follows the brand theme, the *New for you* cards are wider with two lines of name, *Installed before* rows no longer squeeze the name, the bottom *Share* button is an icon (no broken words at a large font), and the author key folds into *Details* once an app is installed (before installing it stays visible).
- `[android]` Runtime network lockdown (launcher spec 1.12, `SEC-RT-26..29`): WebRTC constructors removed in every frame (STUN/UDP could leave the app's allow-list), speculative loading and attribution reporting switched off, and an instrumented egress test with ~50 channels and local TCP/UDP listeners proves nothing reaches an undeclared host. `preconnect`/`dns-prefetch` and WebRTC in a script-created frame's first window stay open (documented limits in `02-security.md`).
- `[format]` `[cli]` `[mcp]` Publishing rejects undeclared hosts (`E_UNDECLARED_HOST`, `SEC-PKG-15`, package format 1.2): `kipkit validate`, `pack`, `publish` and both `kipkit_validate` tools scan every text file for `https`/`wss` URLs outside `network.connect`. A deterrent; the runtime is the boundary. Launchers do not apply it.
- `[android]` Launcher UI redesigned (launcher spec 1.11): brand colours with a white light mode and a slate-midnight dark mode (no dynamic colour; *Settings → Look* can force light or dark); the install review is now the app's own full screen page ("Install X?" with plain-words permissions and the exact domains), replacing the bottom sheet and the grey download tile (progress bar only if an install takes over 300 ms; a short "installed" moment on the new tile); *Library* became *Find apps* (search, filters, sort, "New for you"); every app has a page with *Open*, *Share*, *Uninstall*; texts avoid "registry".
- `[android]` Launcher updates: channels are Stable and Beta (GitHub pre-release flag), chosen in Settings with a *Check for updates* button; versions are plain `x.y.z`; a notice says when Kipkit was updated.
- `[docs]` The kipkit.dev website moved to its own private repository; `web/` is no longer part of this one.
- `[android]` `[sdk]` Loopback sign-in redirect is now `http://127.0.0.1:{port}/` (root path, the form Google documents) instead of `/callback`.
- `[format]` Package format: clarified that scripts, styles and fonts must be bundled even from domains in `network.connect` (matches the CSP); `kipkit-app-builder` skill corrected.
- `[android]` Launcher spec 1.2: install tile that fills, pops and can be cancelled; running app window colours the system bars; home-screen shortcuts.
- `[android]` Fingerprint, icon check, key rotation and the TOFU decision now live once in `:core-package` (public API); the `:app` and `:core-registry` copies were removed. Rotation signatures now require canonical base64url.
- `[android]` Launcher spec 1.1: per-app WebView profile required (`deleteOrigin` does not clear `localStorage`), cookies disabled, clear data vs uninstall, install failure and backup rules.
- `[all]` Project renamed from the working name `wapp` to **Kipkit** (ADR 0010): CLI `kipkit`, scope `@kipkit/*`, extension `.kip`, `kipkit://` links, `dev.kipkit.launcher`.

### Added
- `[docs]` Sample app **Last Card** (`examples/cards`, not in the public registry yet): a colour-matching card game for 2 to 6 players. Rooms with a code, each person on their own phone (`packages/cards-server`, `cards.kipkit.dev`, ADR 0018, `SEC-CARDS-01..05`), or offline against bots. +2 on +2 adds up until somebody cannot answer; forget to call your last card and anybody can catch you. Sound, vibration, animations and reactions; English and Spanish. The sample apps reference page lists unpublished samples (`SAMPLE_CODES` value `null`).
- `[android]` *Show QR code* in an installed app's long-press menu and on its app page: a dialog with the app's install link as a QR code, for someone to scan from another phone. First released in 0.2.2 (beta).
- `[docs]` Rain Alert 1.1.0 warns the evening before when tomorrow is likely wet (one alert per forecast day) and shows tomorrow in the page.
- `[cli]` `kipkit registry check <folder> [--hosts warn]` re-validates every package of a static registry (signature, schema, host check, size/SHA-256 and metadata copies; `SEC-CLI-04`), used by the CI of `kipkit/registry` and `kipkit/registry-beta`.
- `[android]` Share button (app page and tile menu) with the app's install link, and App Links: `https://apps.kipkit.dev/i/{CODE}` and `https://beta.kipkit.dev/i/{CODE}` open Kipkit directly once verified (`/.well-known/assetlinks.json` on both registries). `material-icons-core` added for the interface icons.
- `[docs]` Public documentation site https://docs.kipkit.dev (`docs/guide/`, generator in `packages/docs-site`): getting started, concepts, SDK, background tasks, sign-in, CLI, MCP, building with AI, migrating a website, sample apps, FAQ. The reference pages are generated by `pnpm generate` from the specs, SDK types, manifest schema and CLI source, and checked in CI; GitHub Pages deploys it from `.github/workflows/docs.yml` on every change to its sources.
- `[mcp]` Remote MCP server at `https://mcp.kipkit.dev/mcp` (package `packages/mcp-remote`, ADR 0017, `SEC-MCP-R01..08`): free, stateless Cloudflare Worker with `kipkit_docs`, `kipkit_scaffold` and `kipkit_validate`, prompts `build_app` and `migrate_site` generated from the skills, and resources (SDK types, manifest schema, specs). It helps build apps; it never signs or publishes. `kipkit_docs` gains topics `skill` and `migrate`.
- `[format]` `@kipkit/manifest` schema validators are precompiled at `pnpm generate` (no run-time schema compilation).
- `[android]` First-run introduction (what Kipkit is, how to add an app, sample apps from the default registry), shown once and reachable from Settings.
- `[docs]` Five sample apps in `examples/` (Habit Streaks, Pill Reminders, Shared Expenses, Focus Timer, Rain Alert, the last one with a background task) published in the public registry https://apps.kipkit.dev and listed in its catalog.
- `[android]` `[sdk]` Background tasks (ADR 0016, launcher spec 1.9, SDK spec 1.3, `SEC-BG-01..06`): manifest `tasks` run in QuickJS from WorkManager (about every 15 minutes or more, may be delayed) with `ctx.storage`, `ctx.notify` and `ctx.fetch` (HTTPS to the app's `network.connect` hosts only), 30 s and 32 MiB per run, 5 failed runs in a row switch a task off; cancelled on uninstall. `host.has("background")`, `TaskContext` types in `@kipkit/sdk`, skill section "Background tasks". New module `:scheduler`, `tasks` table (Room v3).
- `[android]` `[registry]` Public registry https://apps.kipkit.dev (repository `kipkit/registry`, Workers static assets) is the default registry of release builds (`kipkit.defaultRegistry`, saved once; the user's own choice wins). Testers' registry `beta.kipkit.dev` (private repository `kipkit/registry-beta`), unlisted apps only.
- `[docs]` Public repository at https://github.com/kipkit/kipkit with issue forms, a security policy (private vulnerability reports) and a contributing guide; kipkit.dev links to the source code and to bug reports.
- `[web]` Website for kipkit.dev in `web/`, positioned as the new way to make simple apps with AI (Android named only as today's platform), in six languages (English, Spanish, Brazilian Portuguese, French, German, Italian) with a language menu: home with how it works, Kipkit vs a web app, security, developer section and download, plus a GDPR privacy policy (controller, legal bases, retention, recipients, transfers to the US, rights and the AEPD; no cookies or analytics). Static, self-hosted fonts, strict CSP, hreflang, sitemap, `llms.txt`, Open Graph images. Live at https://kipkit.dev; www redirects to it.
- `[registry]` Optional `apps.json` catalog (`registry-catalog` schema); `kipkit publish --unlisted`/`--listed`, MCP `listed`; `kipkit serve` writes the catalog of older registries.
- `[android]` Library screen: reinstall apps removed from this phone, browse the apps of the registries you use (Room v2).
- `[all]` Licensed under Apache-2.0 (`LICENSE`, `NOTICE`); business model in ADR 0014.
- `[android]` The launcher can update itself from GitHub Releases, by channel (`stable`, `beta`, `alpha`, `nightly`): it downloads the newest release of its channel, checks it, offers *Install* on the home screen and deletes the file afterwards (ADR 0013, `SEC-UPD-*`). Off until a release repository is configured.
- `[android]` Signed release builds: `pnpm android-release key | build | publish`; first version `0.1.0-alpha.1`.
- `[android]` Kipkit logo: adaptive launcher icon with themed (monochrome) variant, notification icon, Android 12 splash on the brand blue. Generated from `brand/generate.ts`.
- `[android]` Automatic updates: the launcher checks each registry app when the home screen or the app opens (at most hourly), installs updates that ask for nothing new silently, and marks the ones with new permissions or hosts for review (SEC-PKG-14, registry protocol 1.2, launcher spec 1.5). An open app keeps its old files until it closes.
- `[android]` M7 local notifications: `host.notify`, `host.schedule` (daily/weekly repeats across DST), `host.cancel`, `host.scheduled`; per-app channel, reboot and update re-registration, quotas and rate limit (SEC-STO-02, SEC-BG-04); `resume`/`pause` events (launcher spec 1.4).
- `[sdk]` `host.on('resume' | 'pause')` in the bridge and the browser polyfill; `host.scheduled()` also returns `title` and `body`.
- `[android]` `<input type=file>` opens the system picker when the app holds `files.read` (SEC-RT-18); before it was always denied.
- `[sdk]` `host.auth.open` and the `@kipkit/sdk/oauth` helper (`signIn`, `OAuthError`): provider-agnostic sign-in through the system browser with PKCE, `state`, OIDC discovery and optional token exchange (ADR 0011, sdk-api 1.2).
- `[format]` Permission `auth` in `manifest.schema.json`.
- `[android]` Sign-in: Custom Tabs or the default browser, loopback (`127.0.0.1`) and `dev.kipkit.launcher:` callbacks, one session at a time with timeout and cancel; SEC-RT-19..24 as JVM tests (launcher spec 1.3).
- `[docs]` ADR 0011; skills explain sign-in per provider and the Firebase recipe.
- `[docs]` `kipkit-migrate` skill: turn any existing website, SPA or PWA into a kipkit app (classification, static build, CSP and network fixes, manifest, validation).
- `[android]` Install tile animation, cancel a running download, *Add to home screen* shortcuts that open the app inside the launcher, close a running app before clearing or uninstalling it, system bars in the app's colour.
- `[android]` M6: install from code, link or QR with review sheet, TOFU pinning and rollback; mini app runtime with per-app origin and WebView profile, CSP, request interception and an origin-scoped bridge (`host.storage` over Room); SEC-RT and SEC-STO-03 instrumented tests.
- `[android]` Fixture folders are now inputs of the Gradle test tasks, so fixture changes rerun the contract tests.
- `[security]` Post-quantum plan: reserved hybrid signature algorithm, hybrid ML-KEM required for future backend E2E data, SEC-SIG-09 contract fixture.
- `[docs]` Base documentation: specs for package format, SDK, permissions, registry, signing, auth, Android launcher, CLI, MCP and future backend; security model; test strategy; ADRs 0001–0007.
- `[docs]` `MVP.md` and ADR 0008: MVP scope, regular Android app, developer's PC as registry.
- `[format]` `manifest.schema.json` and `registry-app.schema.json` (version 1, draft).
- `[docs]` `docs/06-code-guidelines.md`.
- `[docs]` Monorepo bootstrap: pnpm workspace (`packages/*`, `fixtures`), strict TypeScript, ESLint, Prettier, Vitest, CI; Android Compose project with `:core-package`, `:core-registry`, `:storage`, `:runtime`, `:app`.
- `[format]` `@kipkit/manifest`: strict ZIP reader, container rules, manifest schema + semantic rules, icon check, digest, Ed25519 sign/verify, deterministic packing. Types generated from `docs/schemas`.
- `[format]` Contract fixtures for every package and signature rule (`fixtures/packages`, 31 cases).
- `[cli]` `kipkit keys new|list|export|import` (OS keychain only; scrypt + XChaCha20-Poly1305 backups), `validate` (every error of a folder), `pack` (deterministic, signed), `new` (vanilla template with the SDK), `registry init`, `targets add|list|remove`, `publish` (folder targets, stable codes, install page), `serve` (127.0.0.1 only), `doctor`. `--json` on every command.
- `[sdk]` `@kipkit/sdk`: `host.has`, `app`, `storage`, `notify`, `schedule`, `cancel`, `scheduled`; native bridge client and browser polyfill. Bridge bootstrap with `__kipkit` and `__kipkitInit` (sdk-api 1.1).
- `[mcp]` `kipkit mcp` / `packages/mcp-server`: `kipkit_status`, `kipkit_validate`, `kipkit_pack`, `kipkit_publish` over stdio, with workspace path checks and no credentials in or out.
- `[docs]` `kipkit-app-builder` skill updated to the MVP tool set.
- `[android]` `:core-registry`: reference parsing, registry client with size caps, HTTPS-only redirects, integrity and metadata-match checks; registry fixtures.
- `[registry]` Spec 1.1: client error codes, code parsing and developer-mode loopback rules.
- `[android]` `:core-package`: Kotlin validator passing the same fixtures as TS, plus SemVer and update checks (`E_DOWNGRADE`, `E_KEY_MISMATCH`).
- `[format]` Spec 1.1: error codes `E_PKG_CORRUPT` and `E_PKG_BAD_ICON`, a fixed validation order, directory entries, unique task ids (ADR 0009).
### Fixed
- `[android]` Crash on Android 8–12 when signing in (`host.auth`) or opening an install link with query parameters: three calls used Java APIs that exist only from Android 13. Android lint now runs with the Android checks.

