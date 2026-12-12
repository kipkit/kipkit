# 0007. Device flow and scoped tokens for CLI/MCP auth

**Status:** Accepted · **Date:** 2026-12-12

## Context

The CLI and an AI agent (via MCP) will publish to hosted registries in phase 4. The agent must never handle credentials, and a leaked token must be low-impact. The design must exist now so the CLI/MCP don't need a rewrite later.

## Decision

- CLI login uses the OAuth 2.0 Device Authorization Grant (RFC 8628): the user confirms in their own browser with passkey/OIDC.
- Access tokens last 15 minutes, are audience-bound to one registry (RFC 8707) and carry minimal scopes. Refresh tokens rotate with reuse detection.
- Tokens live only in the OS keychain. The MCP server reads them from there, never via parameters or environment.
- CI uses prefixed, hashed-at-rest, expiring Personal Access Tokens.
- Publishing requires both a valid token and a package signed with a key registered to the account.

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| API keys pasted into config files | Long-lived, end up in repos and AI context |
| Passing tokens through MCP tool parameters | Exposes secrets to the model and transcripts |
| Browser redirect to localhost callback | Works, but device flow also covers headless/SSH sessions |

## Consequences

- `kipkit login` must run in a terminal; the agent receives `E_AUTH_REQUIRED` and asks the user.
- Server needs device flow endpoints, token rotation storage and an audit log.
- Tests `SEC-AUTH-*` and `SEC-MCP-*` cover these rules.
