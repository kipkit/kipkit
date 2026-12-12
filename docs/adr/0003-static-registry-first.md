# 0003. Static registry first, hosted backend later

**Status:** Accepted · **Date:** 2026-12-12

## Context

There is no hosting budget yet, the author wants to self-host (PC, NAS, Tailscale), and a backend adds accounts, security and legal load before the product is validated.

## Decision

The registry protocol is defined as plain static files. Phases 0–3 publish by writing files (folder, SSH). The future hosted backend (phase 4) writes the same files to object storage and only adds an authenticated write API. Launchers never need to know which kind of registry they read from.

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| Backend from day one | Cost, security and legal load before validation |
| Peer-to-peer distribution | Complex, poor UX, hard to update |
| Only local `.kip` files | No install-by-link, no updates |

## Consequences

- Anyone can run a registry with GitHub Pages or `kipkit serve`.
- Without accounts, trust relies on author signatures and TOFU (ADR 0004).
- Web versions of apps share an origin on static registries (documented limitation).
