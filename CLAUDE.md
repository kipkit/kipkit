# CLAUDE.md — Instructions for the AI working in this repository

> Project name: **Kipkit** (ADR 0010). Identifiers use lowercase `kipkit`; packages use the `.kip` extension.

## What this project is (5 lines)

A **launcher** (Android first, Windows later) that installs **web mini apps** (HTML, CSS, JS, WASM; built with any framework that compiles to static files) from a **link, code or QR** pointing to a **registry** (any server, including a PC). Each app runs isolated in its own origin and, through an **SDK with permissions**, gets capabilities the web lacks: scheduled notifications, background tasks, encrypted secrets and files. It ships a CLI, an MCP server and a skill so any AI can create and publish apps.

## Before touching anything

1. Read `docs/STATUS.md` (current state, phase, next task). While the MVP is open, also read `MVP.md`: it fixes scope and milestone order.
2. Read `docs/README.md` (documentation map: what goes in each file).
3. Read the spec for what you are about to change in `docs/specs/`. **Specs are normative.**
4. Before writing code, read `docs/06-code-guidelines.md`.
5. If the task touches security, network, permissions, the native bridge, signing, auth or installation: read `docs/02-security.md` in full.

## Non-negotiable rules

### Specs and code
- Code implements specs. If code and spec disagree, **never diverge silently**: either fix the code or propose the spec change (plus an ADR if it is a decision) in the same change.
- MUST / MUST NOT / SHOULD / MAY in specs follow RFC 2119.
- The JSON Schemas in `docs/schemas/` are the single source of truth for formats. Code imports them; it never copies them by hand.

### Security (see `docs/02-security.md`)
- Never use `addJavascriptInterface`. The bridge is `addWebMessageListener` restricted to the app's origin.
- Network is denied by default for apps. Only domains declared in the manifest.
- Never store secrets (tokens, private keys) in text files, logs, MCP tool output or the repository. Only in the OS secure store (Android Keystore, Credential Manager / keychain).
- Never accept tokens as an MCP tool parameter or return them in a response.
- Everything coming from a package, a registry or the network is **untrusted**: validate it against the schema before using it.
- Every new security control MUST have its test in the `SEC-*` catalog (`docs/02-security.md`).

### Tests (see `docs/03-testing.md`)
- Do not write unit tests for getters, glue code, layout or anything without branching logic.
- Priority: schemas and strict types → contract tests with shared fixtures → `SEC-*` security tests → a few E2E tests of critical flows.
- Every bug fix comes with a regression test at the cheapest level that would have caught it.

### Documentation (see `docs/04-documentation.md`)
- Documentation is updated **in the same change** as the code, never "later".
- Each fact lives in **one** document; others link to it. Use the "If you change X → update Y" table in `docs/README.md`.
- At the end of every work session, update `docs/STATUS.md` (done, next, blockers) and `CHANGELOG.md` (*Unreleased* section).
- A decision that changes architecture, format, security or major dependencies → new ADR in `docs/adr/`.
- Do not create stray .md files. If you don't know where something goes, check the map in `docs/README.md`; if it fits nowhere, add the entry to the map first.

## Definition of Done

A task is done only if:

- [ ] It meets the relevant spec (or the spec was updated in the same change).
- [ ] Strict types and linter pass.
- [ ] Affected contract and `SEC-*` tests pass; E2E smoke tests pass if a critical flow was touched.
- [ ] Documentation updated per the "If you change X → update Y" table, **including the user guide** (`docs/guide/`, published at https://docs.kipkit.dev): run `pnpm generate` for the reference pages and update the hand-written page that teaches the change.
- [ ] `docs/STATUS.md` and `CHANGELOG.md` updated.
- [ ] No secrets, debug `console.log` or TODOs without an issue.

Shortcut: run the `/close-task` command (`.claude/commands/close-task.md`).

## Monorepo layout (target)

```
packages/
  manifest/        Schemas + shared validator (TS). Source: docs/schemas/
  sdk/             host.js, host.d.ts and browser polyfill (TS)
  cli/             `kipkit` CLI (Node + TS)
  mcp-server/      Local MCP server (TS, reuses the CLI core)
  mcp-remote/      Remote MCP server mcp.kipkit.dev (Cloudflare Worker, build help only, ADR 0017)
  cards-server/    Rooms for the Last Card sample app, cards.kipkit.dev (Cloudflare Worker, ADR 0018)
  vite-plugin/     Vite plugin (phase 2)
launcher-android/  Android app (Kotlin)
launcher-windows/  Windows app (C#, phase 3)
server/            Hosted backend (future, see docs/specs/backend.md)
examples/          Sample apps published in the public registry (apps.kipkit.dev)
fixtures/
  packages/valid/    Packages EVERY implementation must accept
  packages/invalid/  Packages EVERY implementation must reject (with expected error code)
  registry/          Fake registry tree for client tests
skills/kipkit-app-builder/  Skill for AIs that build apps
brand/             Logo geometry and generator (master SVG + Android icons)
scripts/           Repo tooling (Android release build)
docs/              Documentation (see docs/README.md); docs/guide/ is the public user guide
                   (the guide is built by packages/docs-site and deployed to docs.kipkit.dev)
```

## Commands

> Fill in as they come to exist. Keep this list short and true.

| What | Command |
| --- | --- |
| Install dependencies | `pnpm install` (Node LTS from `.nvmrc`, pnpm via `corepack enable pnpm`) |
| Types + lint + format check | `pnpm check` |
| Format | `pnpm format` |
| Contract and security tests (TS) | `pnpm test` |
| Build TS packages | `pnpm build` (none yet: TS runs from source, ADR 0009) |
| Regenerate types, guide reference pages and remote MCP content | `pnpm generate` |
| Build / preview the docs site | `pnpm docs:build` · `pnpm docs:serve` (http://127.0.0.1:4173) |
| Remote MCP server: run locally / deploy | `pnpm --filter @kipkit/mcp-remote run dev` · `… run deploy` (needs `wrangler login`); `pnpm generate` refreshes its prompts and docs |
| Last Card rooms server: run locally / deploy | `pnpm --filter @kipkit/cards-server run dev` · `… run deploy` (needs `wrangler login`) |
| Rebuild contract fixtures | `pnpm fixtures` |
| Run the CLI from the repo | `pnpm kipkit <command>` |
| Regenerate logo and app icons | `pnpm brand` (edit `brand/generate.ts`, never the generated files) |
| Android release key (once) | `pnpm android-release key` |
| Signed Android release APK | `pnpm android-release build <x.y.z>` · `… publish <x.y.z> [--beta]` (GitHub Release `kipkit.apk`) · `… promote <x.y.z>` (beta → stable) |
| Android tests + lint | `cd launcher-android && ./gradlew test ktlintCheck lintDebug` |
| Android debug APK | `cd launcher-android && ./gradlew assembleDebug` |
| Android instrumented (emulator running) | `cd launcher-android && ./gradlew :runtime:connectedDebugAndroidTest` |
| Android E2E | `maestro test launcher-android/e2e` *(pending)* |

## Style

- Everything in English: code, identifiers, comments, commit messages and documentation.
- TypeScript in `strict` mode. Kotlin with `explicitApi` in shared modules.
- Small, single-purpose commits (Conventional Commits: `feat:`, `fix:`, `docs:`, `sec:`, `test:`).
