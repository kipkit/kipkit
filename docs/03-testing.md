# Testing strategy

**Status:** Normative · **Version:** 1 · **Last updated:** 2026-12-12
**Depends on:** [`02-security.md`](02-security.md)

## Philosophy

Tests go where a bug is **likely** or **expensive**: formats shared between components, security controls and the few flows that make the product useful. We do not chase coverage numbers.

**Do not write tests for:**
- getters, setters, constructors, data classes, DTO mapping;
- glue code that only calls another function;
- UI layout and styles (checked by eye or E2E);
- implementation details that would break on refactor without a behaviour change;
- third-party libraries (we test our use of them, not them).

**Always test:**
- anything that parses or validates untrusted input;
- every `SEC-*` control;
- every bug that reached `main` (regression test at the cheapest level that would have caught it);
- pure logic with real branching (version comparison, permission resolution, CSP generation, code parsing, digest computation).

## Levels

| Level | What | Tools | When it runs |
| --- | --- | --- | --- |
| 1. Static | Strict types, linters, JSON Schema meta-validation | `tsc --strict`, ESLint, ktlint/detekt, Ajv | Every save / pre-commit / CI |
| 2. Contract | Each implementation against the **shared fixtures** | Vitest (TS), JUnit 5 (Kotlin JVM) | Every push |
| 3. Security | `SEC-*` catalog | Same as contract; E2E for `SEC-RT-*` | Every push (contract part) / main (E2E part) |
| 4. Integration | CLI commands on temp folders; registry client against a fake server | Vitest + `execa`; OkHttp `MockWebServer` | Every push |
| 5. E2E | Critical flows on a real emulator or browser | Maestro (Android), Playwright (polyfill, `kipkit dev`) | `main` and nightly |
| 6. Manual | Release checklist in `02-security.md` | — | Before each external release |

## Contract fixtures

The single most valuable test asset. Every implementation (TS validator, Kotlin `:core-package`, future backend and Windows launcher) runs the same fixtures and MUST produce the same result.

```
fixtures/
  keys/                       Test-only Ed25519 keys (TEST-ONLY-*.json, never used for real)
  packages/
    build.ts                  Generates every package.kip below (`pnpm fixtures`; `pnpm test` runs it first)
    hostile.ts                Byte-level builders for packages that cannot be stored as folders
    valid/<case>/             src/ + expected.json { "ok": true, "id": "...", "version": "..." }
      minimal, full-manifest, single-file-inline-script, with-task
    invalid/<case>/           expected.json { "ok": false, "error": "E_...", "spec": "SEC-..." }, src/ when built from files
      zip-slip, absolute-path, backslash-path, colon-path, symlink, zip-bomb, lying-size-header,
      too-many-files, duplicate-case, encrypted-entry, bad-compression, file-in-kipkit-dir,
      crc-mismatch, truncated, missing-manifest, manifest-not-json, manifest-with-bom, unknown-permission,
      missing-icon, small-icon, missing-task-script, task-without-background,
      task-every-too-short, task-at-without-days, unsigned, tampered-file, corrupt-signature,
      signature-other-app, unknown-signature-alg
    (phase 2: spa-routing, key-rotation, bad-rotation)
  registry/
    build.ts                  Generates the trees below from packages/valid/minimal (`node fixtures/registry/build.ts`)
    valid/                    A complete static registry tree
    invalid/<case>/           oversized-metadata, http-package-url, unsupported-protocol, oversized-package,
                              bad-sha256, manifest-mismatch (expected.json: appCode, ok, error, spec)
```

Rules:
- Hostile ZIPs (zip-slip, symlinks, bombs) cannot be stored as folders, so `hostile.ts` creates them byte by byte. Generated `.kip` files are git-ignored and rebuilt before tests (`pnpm test`, and the `:core-package` Gradle test task).
- Each fixture's `expected.json` holds the exact error code. An implementation that rejects for a **different** reason fails the test.
- A new spec rule = a new fixture first, then the code (fixtures are the executable spec).

## E2E catalog

Kept small on purpose. Each flow maps to something a user would notice immediately if broken.

| ID | Flow | Tool |
| --- | --- | --- |
| E2E-01 | Install from a code against a local registry → icon appears → app opens | Maestro |
| E2E-02 | Install from a `kipkit://install` link | Maestro |
| E2E-03 | Tampered package → clear error, nothing installed | Maestro |
| E2E-04 | `host.notify` and a `host.schedule` 1 minute ahead both fire | Maestro |
| E2E-05 | Revoke a permission → the app gets `E_PERMISSION_DENIED` and keeps working | Maestro |
| E2E-06 | Update with a new permission → waits for consent → applies after accepting | Maestro |
| E2E-07 | Uninstall → app data, secrets and schedules gone | Maestro |
| E2E-08 | Background task runs (forced via `adb shell cmd jobscheduler run`) and notifies | Maestro + adb |
| E2E-09 | `kipkit dev`: app runs with the polyfill, CSP blocks an undeclared `fetch` | Playwright |
| E2E-10 | MCP: scaffold → pack → publish to a folder target → install on emulator | Vitest + Maestro |

`SEC-RT-*` tests use a dedicated hostile test app (`fixtures/apps/hostile/`) that attempts each attack and reports results to the test.

## Rules

- Test names start with their spec ID when one exists (`SEC-PKG-01: rejects ../ paths`, `E2E-04: scheduled notification fires`).
- Flaky tests are fixed or deleted within a week. No automatic retries that hide flakiness.
- No mocks of our own code across module boundaries in contract tests: they test real implementations against real fixtures.
- Fakes are allowed for external systems (HTTP server, clock, keychain).
- CI gate: levels 1–4 green on every PR; level 5 green before tagging a release.

## For AI agents writing tests

Before writing a test, answer: *"Which bug would this catch that the type system, the fixtures or an existing test would not?"* If there is no clear answer, don't write it.
