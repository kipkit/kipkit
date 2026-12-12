# Project status

> Living document. The AI updates it at the end of **every** work session. Keep it short: old items move to the CHANGELOG or disappear.

**Last updated:** 2026-12-12
**Current phase:** MVP (phases 0 + 1, reduced scope) — see [`../MVP.md`](../MVP.md)

## Recently done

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
- [ ] M7 — Notifications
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
