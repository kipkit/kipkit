# 0001. ZIP package with a JSON manifest

**Status:** Accepted · **Date:** 2026-12-12

## Context

Apps must travel as one file, be easy to produce from any web build, and be validated identically by TypeScript, Kotlin and C# implementations. Prior art: Webxdc (`.xdc` = zip + optional `manifest.toml`) and the W3C MiniApp Packaging draft (zip + `manifest.json`).

## Decision

A package is a ZIP (`.kip`) with `index.html`, assets and a `manifest.json` validated by a JSON Schema (draft 2020-12). Field names follow W3C MiniApp / Web App Manifest conventions where they overlap.

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| TOML manifest (Webxdc) | JSON Schema tooling is far richer in every target language; AIs produce JSON reliably |
| Custom binary container | No benefit; ZIP tooling exists everywhere |
| Web Bundles / signed exchanges | Not widely supported, complex, tied to Chromium |
| Plain URL to a hosted site (no package) | Loses offline install, integrity, signing and per-app isolation |

## Consequences

- One JSON Schema is the source of truth for every implementation.
- ZIP parsing is an attack surface: strict container rules and `SEC-PKG-*` tests are mandatory.
- Importing `.xdc` later is a simple conversion.
