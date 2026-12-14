# Project status

> Living document. The AI updates it at the end of **every** work session. Keep it short: old items move to the CHANGELOG or disappear.

**Last updated:** 2026-12-14
**Current phase:** MVP (phases 0 + 1, reduced scope) — see [`../MVP.md`](../MVP.md)

## Recently done

- 2026-12-14: Logo and launcher icon. Owner picked a "K with a tile pulled out" from Nano Banana candidates; redrawn as vectors from one geometry in `brand/generate.ts` (`pnpm brand`): master SVG, adaptive icon (foreground, gradient background, monochrome), notification icon, brand colours, Android 12 splash on brand blue, notifications tinted. Mark centred optically (halfway between box and circle centre). Android lint is now part of the Android checks: it found `URLEncoder`/`ByteArrayOutputStream` `Charset` overloads that need API 33 (sign-in would crash on Android 8–12); the same bug in `:core-registry` link parsing was fixed by hand because lint does not check the plain Kotlin modules. Not yet seen on the phone.
- 2026-12-14: Scope decision (ADR 0012): app backends (Node, Python, local DB) go to the desktop launcher for Windows + Linux (macOS out); Android ships first as a frontend-only alpha. Roadmap phase 3 renamed; Windows spec stack reopened.
- 2026-12-13: Automatic updates (owner found that DG Equipo 1.1.0 never reached the phone: MVP only updated by re-entering the code). Check on home start and app open, hourly per app; silent install when nothing new is asked; dot + *Update to x* menu item otherwise (SEC-PKG-14). JVM-tested only. **Follow-ups:** daily background check (with background tasks), per-app auto-update switch in the app settings screen.
- 2026-12-13: M7 done (one Sonnet subagent + integration). `notify`, `schedule` (inexact `setAndAllowWhileIdle`, exact only with `notifications.exact` + OS grant), `cancel`, `scheduled`; one channel per app with the app name as sub-text; reboot/update re-registration; quotas SEC-STO-02 and SEC-BG-04; `resume`/`pause` events and `host.on` in the SDK. No Room migration (table already existed). **Follow-ups:** per-app settings screen (grant/revoke, open the channel settings; revoke must call `LauncherNotifications.clear(appId, false)`), reuse an open window when a notification is tapped, exact-alarm settings prompt, re-register on time-zone change.
- 2026-12-13: First real migration (DG Equipo, Firebase) by another session. Fixes from its report: loopback redirect moved to the root path, `<input type=file>` with `files.read` now opens the system picker (`host.files` itself is still phase 2), skill notes for Firebase `initializeAuth` without `popupRedirectResolver`, broken encoding in both skills repaired. **Verified on the owner's phone:** Google sign-in (desktop client, loopback at the root path) → Firebase `signInWithCredential` works first time; Firebase accepts the `*.kipkit.invalid` origin without listing it as an authorized domain. DG Equipo 1.0.0 published to `pc` (code W47-GJ4).
- 2026-12-13: `host.auth` (ADR 0011), provider-agnostic sign-in through the system browser; TS SDK + `oauth` helper (107 TS tests) and Android (57 new JVM tests, SEC-RT-19..24; SEC-RT-25 in the SDK). `androidx.browser` 1.10.0 added. **Review:** SEC-RT-24 is checked on the pure decision, not on a real `Intent` (no Robolectric); androidTest compiles but was not run (owner on the PC). `kipkit-migrate` skill and global links to both skills in `~/.claude/skills`.
- **Launcher polish and dedup (2026-12-12).** Install tile (grey fill, pop, cancel), home-screen shortcuts, system bars in the app's colour, close running app before clear/uninstall; trust code unified in `:core-package`. Suggested follow-up: shared `fixtures/packages/valid/key-rotation` (+ invalid variants) so TS and Kotlin share rotation contract tests. Owner is testing on his phone over Tailscale (registry `https://laptop.wampus-dinosaur.ts.net/kipkit`).
- 2026-12-12: M6 done (two Sonnet subagents + integration). `:storage` (Room), install state machine with TOFU and rollback, Compose UI (grid, paste, ZXing QR, review sheet, progress ring, settings, developer mode), `:runtime` (per-app origin and WebView profile, resource server, CSP, interception, origin-scoped bridge with `host.storage`). Verified: all JVM tests, 17/17 instrumented runtime tests on an API 36 emulator, and by hand `kipkit new` → `publish` → `serve` → deep link → install → open twice (counter persisted). **Review:** okhttp pinned to 5.4.0 (5.5 needs compileSdk 37); `ksp.incremental=false` (KSP cache breaks when `:runtime` changes); per-app WebView profile now required and cookies disabled (`launcher-android.md` 1.1); `E_INSTALL_FAILED`; clear data keeps the package. **Follow-ups:** E2E-01/03 as Maestro flows (verified by hand and JVM tests only); move the fingerprint, icon check and rotation verification into `:core-package` (small copies now in `:app` and `:core-registry`); Room DAO instrumented test; cancel a running download; close a running app when its data is cleared; launcher frame that always shows app name and registry (anti-phishing, before public launch).
- 2026-12-12: Post-quantum plan: hybrid `ed25519+ml-dsa-65` reserved in `signing.md` 1.2, hybrid X25519 + ML-KEM-768 required for backend E2E data, SEC-SIG-09 (unknown `alg` fails closed as `E_SIG_MISSING`) added to both validators.
- 2026-12-12: Renamed to **Kipkit** (ADR 0010). **Review:** package extension `.kip`. Reserved: `kipkit.dev` (Cloudflare), GitHub org `kipkit`, npm user `kipkit` (owns the `@kipkit` scope, 2FA on); EUIPO search for "kipkit": no marks. Pending: social handles.
- 2026-12-12: Feasibility study completed (Android and Windows viable; iOS only as a viewer).
- 2026-12-12: Base documentation created: specs, security, testing, ADRs 0001–0007, skill for AIs.
- 2026-12-12: MVP defined (`MVP.md`, ADR 0008): regular Android app, developer's PC as registry.
- 2026-12-12: M0 closed. Node LTS 26 pinned in `.nvmrc` (local Node 24 also works); TypeScript 6.0 (typescript-eslint does not support 7 yet); Compose BOM 2026.06.01 because newer BOMs need compileSdk 37.
- 2026-12-12: M2, M3, M4 closed (`new` was finished together with M4 because the template ships the SDK). **Review:** `__kipkitInit` document-start bootstrap for a synchronous `host.has()` (sdk-api 1.1); `pack` skips dotfiles; config keeps public key metadata; targets take an optional public `--url`; install page builds its deep link client-side; publish refuses same/lower versions and other keys.
- 2026-12-12: M8 closed. **Review:** `kipkit mcp` imports `packages/mcp-server/src/main.ts` by path to avoid a CLI ↔ MCP package cycle.
- 2026-12-12: M5 `:core-package` done (Kotlin, same fixtures + SEC-SIG-05/06). Its `Manifest` is a hand-written `@Serializable` class decoded only after schema validation (deviation from "types generated from schemas"; revisit with a generator). `:core-registry` done (OkHttp, SEC-REG-01..07, RFC 8785 comparison, new client error codes in `registry-protocol.md` 1.1). Not yet: icon download (≤ 512 KiB) and TOFU pinning, both for M6. SEC-REG-02 over real TLS is a unit test of the URL policy (no `okhttp-tls`).
- 2026-12-12: M1 closed. **Review:** spec choices made while implementing (see `specs/package-format.md` 1.1 and ADR 0009): new codes `E_PKG_CORRUPT` and `E_PKG_BAD_ICON`; fixed validation order (total size checked while inflating, ratio after each entry); directory entries allowed; `_kipkit/` checked case-insensitively; no ZIP64; TS runs from source via Node type stripping.

## Next

> Ordered by priority. The first unchecked item is the next task. Details and acceptance criteria in [`../MVP.md`](../MVP.md).

- [x] M0 — Bootstrap the repository
- [x] M1 — Manifest, package validation and signing (TypeScript)
- [x] M2 — CLI core: keys, new, validate, pack
- [x] M3 — The PC as registry: registry init, targets, publish, serve
- [x] M4 — SDK and browser polyfill
- [x] M5 — Android core modules (JVM)
- [x] M6 — Android app: install and run
- [x] Launcher polish: grey tile that fills and pops on install, cancel download, home-screen shortcuts, close a running app before clearing it, system bars in the app's colour (pending device check by the owner: pop/shake feel, remove-animations, shortcut to an uninstalled app, light pages and `theme-color`, clear data while open, update tile)
- [x] `host.auth` generic browser sign-in (ADR 0011): loopback + scheme callbacks, `auth` permission, SDK `oauth` helper. Verified on a real phone with Google (Custom Tab + loopback). Still to check: scheme return, cancel by closing the tab, GitHub (needs a backend for the code exchange), Microsoft and Keycloak
- [x] M7 — Notifications (JVM-tested; E2E-04 pending on the owner's phone)
- [x] Automatic updates on home and app open (silent unless new permissions or hosts)
- [ ] **Android alpha** ([ADR 0012](adr/0012-app-backends-on-desktop-android-alpha-first.md)), in this order:
  - [x] Logo, launcher icon (adaptive + monochrome), notification icon, splash (`brand/`)
  - [ ] Own palette and type in the launcher UI instead of default Material 3; wordmark "kipkit" with a licensed font (owner has Nano Banana lockups as reference)
  - [ ] Owner checks on his phone: notifications (E2E-04 with Avisos and DG Equipo 1.1.0), automatic updates, install animations, sign-in scheme return
  - [ ] Per-app settings screen: grant/revoke permissions, notifications, storage, info (revoke must call `LauncherNotifications.clear(appId, false)`)
  - [ ] Tapping a notification reuses the open window of the app
  - [ ] App frame that always shows the app name and its registry (anti-phishing)
  - [ ] Public static registry on `kipkit.dev` with 3–5 sample apps, as the default registry of release builds
  - [ ] First-run screen: what Kipkit is, add an app by code or QR, sample apps
  - [ ] Release build: signed with a release key kept out of the repo, `0.1.0-alpha`, R8 on, no developer mode by default
  - [ ] Landing page on `kipkit.dev` (download, privacy policy, how to report bugs)
  - [ ] Owner decisions: license, distribution (GitHub Releases APK or Play internal testing), repository public or private
- [ ] Measure Kipkit vs PWA opening time and publish the method and numbers (after the alpha)
- [x] M8 — Minimal MCP and skill (done ahead of M6–M7: TypeScript only, no dependency on them)
- [ ] MVP gate: 3 own tools used daily for 2 weeks

## Blockers

None.

## Open decisions

| Decision | Options | Notes |
| --- | --- | --- |
| License | MIT / Apache-2.0 / AGPL-3.0 for the server | MIT or Apache maximise adoption of the format; AGPL protects the hosted backend. Possible mix: client Apache-2.0, server AGPL. |
| JSON edge cases across validators | Reject or accept `1.0` / `1e0` for integers, duplicate keys | TS (`JSON.parse`) and Kotlin may differ; no fixture covers them yet. Proposed: reject duplicate keys and non-integer number tokens everywhere, with fixtures. |
| Backend identity provider | Own passkeys / external OIDC (GitHub, Google) | Phase 4 only. See `specs/auth.md`. |
