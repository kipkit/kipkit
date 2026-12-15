# 0017. A free remote MCP server that helps build apps and never publishes

**Status:** Accepted · **Date:** 2026-12-15

## Context

The local MCP server (`packages/mcp-server`) needs an install, a clone of the repository and a terminal. Most people start in Claude.ai or ChatGPT, where an AI can only reach a URL. We want "add one URL and your AI knows how to build Kipkit apps" at `https://mcp.kipkit.dev`. Constraints: nothing that needs a payment method (Cloudflare Workers Free: 100k requests a day, 10 ms CPU per request), and the security model of [`../02-security.md`](../02-security.md) and [ADR 0004](0004-author-signature-independent-of-account.md): the author's signing key never leaves the author's machine.

## Decision

- **Remote = build help only.** Three read-only tools (`kipkit_docs`, `kipkit_scaffold`, `kipkit_validate`), prompts `build_app` and `migrate_site` generated from the two skills, and resources (SDK types, manifest schema, spec excerpts). It does not pack, sign or publish, and it has no accounts. Publishing stays on the author's machine (CLI or local MCP) or into the author's own registry. The server `instructions` say so, so the AI tells the user how to publish.
- **Stateless Cloudflare Worker** on the custom domain `mcp.kipkit.dev`, Streamable HTTP at `/mcp` (JSON responses, a fresh server and transport per request), no Durable Objects, KV, R2 or D1. Request bodies are capped at 1 MiB, and the server makes no outbound request.
- **One source of truth.** Prompts, docs and resources are generated at build time from `skills/`, `docs/` and `packages/sdk` into a committed file (`pnpm generate`, checked by `pnpm check`); the scaffold reuses the CLI's scaffold core (`@kipkit/cli/scaffold`) and the validator reuses `@kipkit/manifest`. The manifest package's schema validators are now precompiled (ajv standalone) because Workers forbid `new Function`, which ajv uses to compile schemas.
- **An open public registry is not part of this.** It would need accounts and moderation: a future Kipkit Cloud ([ADR 0014](0014-open-core-license-and-business-model.md)).

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| Remote server that also publishes to `apps.kipkit.dev` | Needs accounts, abuse handling and moderation; and signing needs the author's private key, which must not travel |
| Remote server that signs with a key sent by the AI | Violates "never accept tokens or keys as tool parameters" and puts a private key in a chat transcript |
| Stateful sessions with Durable Objects | Not needed: every tool is pure; Durable Objects add cost and a failure mode |
| Cloudflare `agents` `createMcpHandler` | The MCP SDK's web-standard transport is enough and is already a pinned dependency of the local server |
| Compile schemas at start-up with ajv | Throws in Workers (`EvalError`); standalone precompiled validators also start faster |

## Consequences

- New package `packages/mcp-remote`; `docs/specs/mcp-server.md` gains a normative "Remote server" section; `SEC-MCP-R01..08` in `02-security.md`.
- `@kipkit/manifest` generates `src/generated/validators.ts` (`pnpm generate`) and no longer compiles schemas at run time.
- The privacy policy of the website mentions the MCP server (it processes what the AI sends to the tools and stores nothing).
- A future "Kipkit Cloud" publish tool would need accounts, a new ADR and its own `SEC-*` tests.
