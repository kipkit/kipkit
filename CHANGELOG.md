# Changelog

Format based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). The project will follow [SemVer](https://semver.org/) from its first published version.

Each versioned component is tagged with a prefix: `[format]`, `[sdk]`, `[registry]`, `[cli]`, `[mcp]`, `[android]`, `[windows]`, `[docs]`.

## [Unreleased]

### Changed
- `[android]` Launcher spec 1.1: per-app WebView profile required (`deleteOrigin` does not clear `localStorage`), cookies disabled, clear data vs uninstall, install failure and backup rules.
- `[all]` Project renamed from the working name `wapp` to **Kipkit** (ADR 0010): CLI `kipkit`, scope `@kipkit/*`, extension `.kip`, `kipkit://` links, `dev.kipkit.launcher`.

### Added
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
