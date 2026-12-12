# Hosted backend (future)

**Status:** Draft · **Version:** 0 · **Last updated:** 2026-12-12
**Depends on:** [`registry-protocol.md`](registry-protocol.md), [`auth.md`](auth.md), [`signing.md`](signing.md)

> **Not built until phase 4.** This document exists so decisions in phases 0–3 don't block it. Before building it: review this draft, write the stack ADR and move the document to *Normative*.

## Goals

1. Production registry with accounts and authenticated publishing.
2. Private registries for companies (self-hostable, own domain and SSO).
3. Paid services: encrypted sync, remote push and, later, a managed database.

## Constraints that already shape today's design

- **The read path is the same static protocol.** The launcher cannot tell a static registry from a hosted one when reading public apps. The backend writes the same files to object storage behind a CDN.
- **The author signature stays authoritative.** The backend authorizes publishing but cannot sign for the author.
- **Post-quantum confidentiality from day one.** Anything end-to-end encrypted that the backend stores or relays (sync, remote push) MUST use a hybrid key exchange, X25519 + ML-KEM-768 (for example X-Wing in HPKE), with AES-256-GCM or XChaCha20-Poly1305. Ciphertext kept on a server can be recorded now and broken later, so classical-only key exchange is not allowed there. Public endpoints SHOULD offer hybrid post-quantum TLS (`X25519MLKEM768`). Author signatures follow [`signing.md`](signing.md) → Post-quantum migration.
- **Minimise user data.** Never store users' third-party tokens (Jira, etc.): those live in the device's `host.secrets`.

## Proposed architecture

```mermaid
flowchart LR
  CLI["CLI / MCP"] -->|API v1 + token| API["API (TypeScript)"]
  WEB["Account web"] --> API
  API --> DB[("PostgreSQL\naccounts, apps, keys, tokens, audit")]
  API --> VAL["Isolated validator\n(same core as the CLI)"]
  VAL --> OBJ[("Object storage\n(R2 / S3 / MinIO)")]
  OBJ --> CDN["CDN"] --> L["Launchers and browsers"]
  API --> PUSH["Push relay (FCM / WNS)"]
  API --> SYNC[("E2E-encrypted sync")]
```

| Piece | Proposal | Alternatives |
| --- | --- | --- |
| API | TypeScript (Hono or Fastify) reusing `packages/manifest` and the CLI core | .NET |
| Database | PostgreSQL | — |
| Packages and registry files | S3-compatible object storage (R2 in production, MinIO self-hosted) | Local disk for small installs |
| Self-hosted deployment | Docker Compose with all of the above | Helm (large companies) |

## API v1 (draft)

All under `{api}` = `https://…/api/v1`, JSON, Bearer-authenticated unless noted.

| Method and path | Scope | Use |
| --- | --- | --- |
| `GET /me` | `account:read` | Account, keys, organizations |
| `POST /apps` | `apps:publish` | Claim an `id` and get its code |
| `POST /apps/{id}/versions` | `apps:publish` | Upload a `.kip` (binary body). Full server-side validation; see `auth.md` → Publish authorization |
| `POST /apps/{id}/yank` | `apps:manage` | Withdraw a version: no longer offered; launchers warn those who have it |
| `DELETE /apps/{id}` | `apps:manage` | Delete an app (with step-up) |
| `GET/POST/DELETE /keys` | `keys:manage` | Registered author keys |
| `GET/POST/DELETE /tokens` | web session + step-up | PATs |
| `POST /oauth/device_authorization`, `/oauth/token`, `/oauth/revoke` | — | Device flow (`auth.md`) |
| `POST /reports` | — (rate limited) | Report an app (notice-and-action channel) |

Errors: `{ "error": { "code": "E_*", "message": "…" } }` with the same codes as the CLI where applicable.

## Backend security

- The validator processes each upload in an isolated process with memory and time limits, streaming, never extracting to a shared filesystem. Same rules as the launcher (`SEC-PKG-*`).
- Rate limits on login, device flow, publishing and reports.
- Immutable audit log of publishes, key changes, tokens and yanks.
- Server secrets in a secrets manager, never in the repo or images.
- Pinned and scanned dependencies; minimal images; non-root user.
- Encrypted database backups with tested restores.
- Standard security headers on the account web (strict CSP, HSTS, `frame-ancestors 'none'`).

## Paid services (draft)

| Service | Design | Privacy note |
| --- | --- | --- |
| Sync | `host.sync`: an app's KV syncs across the same user's devices. End-to-end encrypted with keys only the devices hold | The server stores ciphertext only |
| Remote push | An app's server sends to the relay; the relay delivers via FCM/WNS to the launcher, which wakes the app or shows the notification. End-to-end encrypted content (Web Push style) | The relay cannot read content |
| Managed database | Out of scope until the above are validated | — |
| Enterprise | Private registry, OIDC SSO, roles, distribution to employees, audit | Data processing agreement |

## Legal and privacy

- EU hosting, data minimisation, complete account deletion.
- Privacy policy and terms of use before opening accounts.
- Notice-and-action channel for content (required by the EU Digital Services Act for hosting services).

## Open questions

- Identity provider (own passkeys vs external OIDC).
- `id` namespace: first claimer, or DNS domain verification for reverse-domain ids.
- Pricing and free-tier limits.
