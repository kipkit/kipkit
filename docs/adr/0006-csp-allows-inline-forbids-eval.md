# 0006. CSP allows inline scripts and forbids eval

**Status:** Accepted · **Date:** 2026-12-12

## Context

Many AI-generated apps are a single HTML file with inline `<script>` and `<style>`. A strict CSP without `'unsafe-inline'` would break them. Inside the launcher, the main job of CSP is to control **network egress**; each app already runs in its own origin with no access to other apps.

## Decision

`script-src 'self' 'unsafe-inline' 'wasm-unsafe-eval'` and `style-src 'self' 'unsafe-inline'`. `'unsafe-eval'` is never granted. Network directives (`connect-src`, `img-src`, `media-src`) are derived strictly from the manifest. `frame-src`, `object-src` are `'none'`.

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| No `'unsafe-inline'` | Breaks single-file apps, the most common AI output |
| `kipkit pack` extracts inline scripts into files | Rewrites the author's output; fragile with frameworks; can be revisited as an opt-in |
| Nonces/hashes | Requires rewriting HTML at serve or pack time; same fragility |

## Consequences

- XSS inside an app can run code in that app's origin, but cannot reach undeclared domains, other apps, or undeclared permissions.
- `eval`-based libraries do not work; documented in the package format and the skill.
