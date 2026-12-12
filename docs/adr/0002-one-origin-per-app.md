# 0002. One web origin per app

**Status:** Accepted · **Date:** 2026-12-12

## Context

Apps from different authors run inside the same launcher. Browser storage (localStorage, IndexedDB, cookies), service workers and bridge exposure are all scoped by origin. If two apps share an origin, they share data.

## Decision

Each app is served from `https://{label}.kipkit.invalid`, where `label` = `a` + 25 Base32 chars of SHA-256(app id). The native bridge is injected only for that exact origin. `.invalid` is reserved by RFC 2606, so it can never resolve to a real or local-network host, and `https` makes it a secure context.

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| Single origin with path prefixes | Shared storage between apps; bridge cannot tell apps apart |
| `file://` URLs | Opaque origins, broken storage and modules, dangerous file access |
| `.local` domain | Collides with mDNS and with `network.lan` rules |
| Raw app id as subdomain | Ids can exceed DNS label limits and leak structure |

## Consequences

- Isolation comes from the web engine itself, not from our code.
- Absolute paths and SPA routing work as on any website.
- Clearing an app = deleting one origin's data plus our own tables.
