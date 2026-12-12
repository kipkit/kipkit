# Authentication and authorization

**Status:** Draft · **Version:** 1 · **Last updated:** 2026-12-12
**Depends on:** [`backend.md`](backend.md), [`signing.md`](signing.md) · **ADR:** [`0007`](../adr/0007-auth-device-flow-scoped-tokens.md)

## Scope by phase

| Mode | Phase | Authentication |
| --- | --- | --- |
| Static registry | 0–3 | **None in the protocol.** Publishing is writing files; transport security is the user's (their folder, their SSH, their git). Integrity comes from the author signature |
| Hosted backend | 4 | Accounts, scoped tokens, everything in this document |

The CLI and MCP server MUST already be built with the credential layer described here (secure store, no tokens in parameters), so hosted mode is an addition, not a rewrite.

## Principles

1. **Two separate identities:** the **account** authorizes publishing to a registry; the **author key** proves authorship of the package. The server requires both. A stolen token is not enough to publish a version launchers will accept.
2. **No own passwords if possible:** passkeys (WebAuthn) or an OIDC provider (GitHub, Google). If passwords ever exist: Argon2id and attempt limits.
3. **Short-lived, scoped, audience-bound tokens.** No all-powerful tokens that never expire.
4. **Secrets never pass through the AI.** Not in tool parameters, responses or logs.

## Accounts (hosted mode)

- Sign-up and web login with passkey or OIDC. Open decision in `STATUS.md`.
- Web session: cookie `HttpOnly; Secure; SameSite=Lax`, 12 h, renewable; CSRF protection on state-changing requests.
- Mandatory step-up re-authentication to: create management tokens, register or revoke author keys, delete apps, delete the account.
- Email notices when a token is created, a key is registered, or a login happens from a new device.

## CLI and MCP login: Device Authorization Grant (RFC 8628)

```mermaid
sequenceDiagram
  participant T as Terminal (kipkit login)
  participant S as Backend
  participant B as User's browser
  T->>S: POST /oauth/device_authorization (client_id=kipkit-cli, scope, resource)
  S-->>T: device_code, user_code (ABCD-EFGH), verification_uri
  T-->>B: shows code and opens the URL
  B->>S: user logs in (passkey/OIDC) and confirms code and scopes
  T->>S: POST /oauth/token (polling with device_code)
  S-->>T: access_token (15 min) + refresh_token (rotating)
  T->>T: stores both in the OS keychain
```

- Public client (no client secret).
- `resource` = registry API URL (RFC 8707): the token is only valid for that registry.
- **Rotating refresh tokens with reuse detection:** reusing a consumed refresh token revokes the whole family and alerts the user.
- Storage: OS keychain, service `kipkit`, account = registry URL. NEVER in `~/.config` or plain text.
- `kipkit logout` revokes server-side (`/oauth/revoke`) and deletes from the keychain.

## Scopes

| Scope | Allows | In default login |
| --- | --- | --- |
| `account:read` | Read own account | Yes |
| `apps:publish` | Publish new versions of own apps, claim new ids | Yes |
| `apps:read` | Read private (enterprise) registries | Only if the registry is private |
| `apps:manage` | Yank, delete, transfer apps | No: `kipkit login --scope apps:manage` + step-up |
| `keys:manage` | Register and revoke author keys | No: same as above |

## CI tokens (Personal Access Tokens)

- Format: `kipkit_pat_` + 32 random bytes in Base62. The prefix lets secret scanners detect them.
- Shown **once**. The server stores only their SHA-256.
- Explicit scopes and mandatory expiry (max 1 year).
- Used through the `KIPKIT_TOKEN` variable **in CI only**. The MCP server ignores it.

## Publish authorization (server)

To accept `POST /api/v1/apps/{id}/versions`:

1. Valid, unexpired token with `apps:publish` and the right audience.
2. The account owns the `id` (claimed it first) or is a member with publish role in the owning organization.
3. The package passes **all** of `package-format.md` validation on the server (the CLI is never trusted).
4. The signature is valid and the key is registered to the account (`keys:manage`). If the app exists, the key matches the previous version's or a valid rotation is included.
5. The version is greater than the latest published.
6. Rate limit per account and per app.
7. Entry in the audit log (who, what, from where, hash).

## Remote MCP server (future)

If a hosted MCP is offered, it will follow the MCP authorization specification (OAuth 2.1 with PKCE and tokens bound to the MCP server's audience). The phase 1 local MCP does not need it: it uses the keychain credentials created by `kipkit login`.

## Threats covered

See `SEC-AUTH-*` in [`../02-security.md`](../02-security.md).
