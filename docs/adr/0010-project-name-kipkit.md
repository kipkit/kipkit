# 0010. Name the project Kipkit

**Status:** Accepted · **Date:** 2026-12-12

## Context

`wapp` was a working name. It is taken on npm, GitHub and every domain, reads as an abbreviation of a large messaging brand, and gives no search identity. The name is baked into hard-to-change places: the package extension, the reserved `_…/` folder, the signed-message prefix, the `…://` deep link, the per-app origin suffix, the keychain service and the Android `applicationId`. Nothing had been published, so renaming was free now and expensive later.

## Decision

The project is **Kipkit** ("keep" + "kit": the kit of apps you carry with you). Lowercase `kipkit` everywhere identifiers are needed:

| Place | Value |
| --- | --- |
| CLI / npm scope | `kipkit`, `@kipkit/*` |
| Package extension, reserved folder | `.kip`, `_kipkit/` |
| Signed messages | `kipkit-signature-v1`, `kipkit-rotation-v1` |
| Deep link, per-app origin | `kipkit://`, `https://{label}.kipkit.invalid` |
| Registry root file | `kipkit-registry.json` |
| Android `applicationId` | `dev.kipkit.launcher` |
| Bridge globals | `__kipkit`, `__kipkitInit` |

Checked on 2026-12-12: `kipkit.dev` and `kipkit.app` unregistered, npm package and GitHub user free, nothing on PyPI or Google Play, no web results.

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| Keep `wapp` | Taken everywhere; confusable with an existing brand |
| Descriptive names (PockApp, AppPack, DropApp) | Existing companies in the same space; weak trademark; poor search identity |
| Coined names without meaning (flitum, skaiko…) | Free, but say nothing about the product |

## Consequences

- Every spec, schema, fixture, package and Android module was renamed in one change.
- Domains, the GitHub organisation, the npm scope and social handles must be reserved by the maintainer before anything is announced.
- A trademark search (TMview) is still pending before registering the mark.
