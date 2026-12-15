# Code guidelines

**Status:** Normative · **Version:** 1 · **Last updated:** 2026-12-12

Goal: code a human can read in one pass, written without wasting tokens. The code itself is the explanation; specs explain the *what*, ADRs the *why*.

## 1. Comments

**Default: no comment.** Write one only when the code cannot say it.

| Write a comment for | Never comment |
| --- | --- |
| A non-obvious *why* (`// WebView ignores CSP here, so we also block in shouldInterceptRequest`) | What the next line does (`// increment counter`) |
| A link to the rule it implements (`// docs/specs/signing.md#digest-computation`) | Restating names, types or parameters |
| A workaround for a platform bug, with a link | History ("changed X to Y", "fixed bug") — that's git |
| Doc comments on **public API** of `packages/sdk` and `packages/manifest` only | Section banners, ASCII art, separators |
| | Commented-out code — delete it |
| | `TODO` without an issue link |

Doc comments (TSDoc/KDoc): one line summary; params only when the name isn't enough; no `@returns` that repeats the type.

## 2. Naming

- Names say what a thing **is** or **does**: `verifySignature`, `pinnedKey`, `isExpired`. No `data`, `info`, `helper`, `manager`, `utils`, `tmp`.
- Booleans read as questions: `is…`, `has…`, `can…`, `should…`.
- Functions start with a verb; types and classes are nouns.
- Use the spec vocabulary (glossary in `00-vision.md`): `package`, `manifest`, `registry`, `code`, `host`. One term per concept, everywhere.
- No abbreviations except universal ones (`id`, `url`, `http`, `json`, `sha256`).
- Error codes are the `E_*` codes from the specs, never new ad-hoc strings.

## 3. Functions and structure

- One function, one job. If you need "and" to describe it, split it.
- Aim for ≤ 30 lines per function and ≤ 300 per file. Over that, it needs a reason.
- Early returns over nested `if`s. Max 2 levels of nesting.
- ≤ 3 parameters; more → an options object.
- Pure functions for rules (validation, parsing, CSP generation, digest). Side effects (I/O, network, storage) at the edges.
- No cleverness: no one-liners that need a second read, no nested ternaries, no bit tricks outside crypto.
- No premature abstraction: duplicate twice, abstract on the third time.
- Magic numbers become named constants next to the spec rule they come from (`MAX_PACKAGE_BYTES = 50 * 1024 * 1024`).

## 4. Types and errors

- TypeScript `strict`, `noUncheckedIndexedAccess`, `exactOptionalPropertyTypes`. No `any`; `unknown` + validation at boundaries.
- Types for manifest and registry data are **generated from the JSON Schemas**, never hand-written.
- Model states with discriminated unions / sealed classes (`{ ok: true, value } | { ok: false, error }`), not boolean flags.
- Validate untrusted input once, at the boundary; inside, trust the types.
- Errors carry an `E_*` code and a short message. Never swallow errors; never `catch` just to log and rethrow.
- Never put secrets, tokens or file contents in error messages or logs.

## 5. Kotlin specifics

- `val` over `var`; immutable collections by default.
- `sealed interface` for results and states; `when` must be exhaustive.
- Coroutines with structured concurrency; no `GlobalScope`.
- No `!!`. Handle nulls explicitly.
- Rule-heavy code in modules without Android dependencies (see `launcher-android.md`).
- No user-facing literal in Kotlin: use string resources (`stringResource`, `pluralStringResource`) and, from code without a `Context`, a `UiText` ([`launcher-android.md`](specs/launcher-android.md#languages)).

## 6. Dependencies

- Prefer the platform and the standard library. A new dependency needs a reason in the PR/commit, and an ADR if it is large or security-relevant.
- Pin versions. No dependency for something under ~30 lines.
- Crypto only from vetted libraries (Tink, `@noble/ed25519`, Web Crypto). Never hand-rolled.

## 7. Diffs (for AI agents)

- Change only what the task needs. No drive-by reformatting, renaming or "improvements" in untouched code.
- No placeholder or stub code left behind; if something is out of scope, it doesn't exist yet.
- No dead code, unused exports, or "for later" parameters.
- Don't explain the change inside the code; that goes in the commit message and, if relevant, `CHANGELOG.md`.
- Formatting is the formatter's job (Prettier, ktlint). Never hand-format.

## 8. Tests

- Follow `03-testing.md`. Test names state behaviour and start with the spec ID when there is one: `SEC-PKG-01: rejects ../ paths`.
- Arrange–act–assert, no comments labelling the three parts.
- One behaviour per test. Fixtures over inline blobs.

## 9. Logging

- Logs are for operators, not narration. No "entering function" logs.
- Levels: `error` (needs action), `warn` (degraded), `info` (lifecycle events), `debug` (off by default).
- CLI and MCP: logs to stderr; stdout is for results only.

## 10. Commits

- Conventional Commits in English, imperative, ≤ 72 chars subject: `feat(cli): add publish to folder targets`.
- Body only when the *why* isn't obvious. Reference spec sections or ADRs instead of re-explaining them.

## Quick self-check before finishing

- [ ] Could any comment be deleted without losing information? Delete it.
- [ ] Would a new reader understand each name without context?
- [ ] Is every function doing one thing, with ≤ 2 nesting levels?
- [ ] Did I touch only what the task needed?
- [ ] No `any`, `!!`, dead code, debug logs or TODOs without issue.
