# Architecture

**Status:** Normative · **Version:** 1 · **Last updated:** 2026-12-12
**Depends on:** [`00-vision.md`](00-vision.md), [`02-security.md`](02-security.md)

## Overview

```mermaid
flowchart LR
  subgraph Author["Author's machine"]
    AI["AI (Claude Code, etc.)"] -->|MCP tools| MCP["mcp-server"]
    AI -->|or directly| CLI["kipkit CLI"]
    MCP --> CORE["CLI core\n(validate, pack, sign, publish)"]
    CLI --> CORE
    CORE --> KEYS[("OS keychain\nauthor key, tokens")]
  end

  CORE -->|static files| REG["Registry\n(static, kipkit serve or future backend)"]

  subgraph Device["User's device"]
    L["Launcher"] --> INST["Installer"]
    L --> HOME["App grid"]
    L --> RT["Per-app runtime\n(WebView, own origin)"]
    RT <-->|origin-scoped bridge| HOST["Host\n(permissions, scheduler, store)"]
    HOST --> SCHED["OS scheduler"]
    HOST --> BG["Task JS engine\n(QuickJS)"]
    HOST --> SEC[("Keystore / encrypted store")]
  end

  REG -->|HTTPS: metadata + package| INST
  NAV["Browser without launcher"] -->|/i/CODE| REG
```

## Components

| Component | Responsibility | Spec |
| --- | --- | --- |
| `packages/manifest` | Schemas and validator shared by all TS components | [`package-format.md`](specs/package-format.md) |
| `packages/sdk` | `host.*` API, types and browser polyfill | [`sdk-api.md`](specs/sdk-api.md) |
| `packages/cli` | Create, validate, pack, sign, publish, serve | [`cli.md`](specs/cli.md) |
| `packages/mcp-server` | Exposes the CLI core to AI agents | [`mcp-server.md`](specs/mcp-server.md) |
| `packages/cards-server` | Rooms for the Last Card sample app (Cloudflare Worker), not part of the platform | [ADR 0018](adr/0018-rooms-server-for-a-sample-app.md) |
| `launcher-android` | Install, isolate, run, schedule | [`launcher-android.md`](specs/launcher-android.md) |
| `launcher-windows` | The same on Windows (phase 3) | [`launcher-windows.md`](specs/launcher-windows.md) |
| Static registry | Serve metadata and packages | [`registry-protocol.md`](specs/registry-protocol.md) |
| `server` (future) | Accounts, authenticated publishing, paid services | [`backend.md`](specs/backend.md) |

## Flow: publish

```mermaid
sequenceDiagram
  participant AI as AI / author
  participant C as CLI core
  participant K as Keychain
  participant R as Registry
  AI->>C: kipkit publish ./dist --to <target>
  C->>C: validate manifest and package (schema + rules)
  C->>C: deterministic .kip, compute SHA-256
  C->>K: sign with the author key
  C->>R: upload package + metadata (file copy or authenticated API)
  R-->>C: code + link
  C-->>AI: link, code, QR (no secrets)
```

## Flow: install from link or code

```mermaid
sequenceDiagram
  participant U as User
  participant L as Launcher
  participant R as Registry
  U->>L: paste link / code / scan QR
  L->>R: GET /kipkit-registry.json
  L->>R: GET /apps/{code}.json
  L->>L: validate metadata against schema
  L->>U: sheet: name, author, registry, size, permissions
  U->>L: confirm
  L->>R: GET package
  L->>L: check size, SHA-256, signature, key TOFU, version
  L->>L: safe extraction, register app
  L-->>U: install animation, icon in the app grid
```

## Flow: run an app and use a capability

1. The user opens the app. The launcher creates a WebView on the app's own origin (`https://{label}.kipkit.invalid`, see [`launcher-android.md`](specs/launcher-android.md) → Per-app origin).
2. The local resource server serves the package files with CSP headers generated from the permissions.
3. The host injects the bridge (`addWebMessageListener`) **only** for that origin.
4. The app calls `host.schedule(...)`. The host checks the permission, applies quotas and schedules the notification with the OS.

## Flow: background task

1. On install, the host registers each manifest task with the OS scheduler.
2. When it fires, the host loads the task script into a fresh QuickJS context with the reduced task API and a time limit.
3. The task reads and writes the host key-value store (the same one the app sees via `host.storage`) and may notify.
4. The context is destroyed afterwards. Nothing persists outside the store.

## Key decisions

See [`adr/`](adr/). Most important: one origin per app (ADR 0002), static registry first (ADR 0003), author signature independent of the account (ADR 0004).
