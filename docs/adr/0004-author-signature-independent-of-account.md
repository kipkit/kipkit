# 0004. Author signature independent of the account

**Status:** Accepted · **Date:** 2026-12-12

## Context

Static registries have no accounts, and even a hosted registry could be compromised. Users must not receive a malicious update of an app they already trust.

## Decision

Every package is signed with the author's Ed25519 key. The launcher pins the key per app id on first install (TOFU) and only accepts later versions signed by the same key or carrying a valid rotation signed by it. The signed message includes app id and version. In hosted mode the server additionally requires the key to be registered to the publishing account.

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| Trust the registry (HTTPS only) | A compromised registry could push malware to every user |
| Central PKI / certificates | Needs a central authority and a server; contradicts ADR 0003 |
| Sigstore-style keyless signing | Depends on online identity providers and transparency logs; revisit for the hosted phase |

## Consequences

- Losing the private key without a backup means users must reinstall after a warning.
- Keys live only in the OS keychain; backups are encrypted exports.
- Tests `SEC-SIG-*` are mandatory in every implementation.
