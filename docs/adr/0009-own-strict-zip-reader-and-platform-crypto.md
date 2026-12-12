# 0009. Own strict ZIP reader and platform crypto in every validator

**Status:** Accepted · **Date:** 2026-12-12

## Context

Every validator (TS, Kotlin, later C# and the backend) MUST return the **same first error** for the shared fixtures (`docs/03-testing.md`). The container rules ([`package-format.md`](../specs/package-format.md)) look at raw ZIP details: general purpose flags, compression method, external attributes, local vs central headers, sizes that must not be trusted. General-purpose ZIP libraries (`yauzl`, `java.util.zip.ZipFile`) normalise or hide those details and fail with their own errors, in their own order.

## Decision

- Each validator parses the ZIP central directory itself (a few hundred lines) and inflates with the platform's raw-deflate primitive (`node:zlib`, `java.util.zip.Inflater`) under a running output budget. The rules and their order are fixed in `package-format.md` → Validation order.
- Single disk only and no ZIP64: the 50 MiB / 5000 entry limits never need it.
- Crypto comes from the platform where it is vetted: `node:crypto` (OpenSSL) for SHA-256 and Ed25519 in TS; Tink for Ed25519 on Android (the JDK only has Ed25519 on API 33+), `MessageDigest` for SHA-256.
- The TS packages run directly from `.ts` sources with Node's type stripping (Node ≥ 24); there is no build step until a package is published to npm.

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| `yauzl` / `fflate` in TS, `ZipFile` in Kotlin | Different error mapping per library, hidden normalisation, harder to guarantee identical first errors |
| `@noble/ed25519` in TS | Fine, but an extra dependency where `node:crypto` already does it |
| Compile TS to `dist/` now | A build step and JSON-schema copying for no MVP benefit |

## Consequences

- The parser is security-critical code we own: every structural rule needs a fixture (`E_PKG_CORRUPT` cases included).
- New validators must port the reader, not wrap a library.
- Publishing the CLI to npm (after the MVP) will need a build step.
