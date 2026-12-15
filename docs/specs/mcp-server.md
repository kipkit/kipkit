# MCP server

**Status:** Draft · **Version:** 1.5 · **Last updated:** 2026-12-15
**Depends on:** [`cli.md`](cli.md), [`auth.md`](auth.md), [`../02-security.md`](../02-security.md)

## Summary

There are two servers. The **local** one (below) and the [**remote** one](#remote-server) at `https://mcp.kipkit.dev/mcp`, which only helps build apps.

The local MCP server runs over stdio (`kipkit mcp` or `npx @kipkit/mcp-server`) that exposes the CLI core to AI agents. It enables the loop "I ask for an app → the AI builds it → validates it → publishes it → it shows up on my phone" without the AI ever touching a credential.

## Tools

MVP: `kipkit_status`, `kipkit_validate`, `kipkit_pack`, `kipkit_publish` (implemented in `packages/mcp-server`). The rest are phase 2. Every tool returns its result as JSON text plus `structuredContent`; failures set `isError` and return `{ "error": { "code", "message", "hint"? } }`. Paths are relative to the first workspace root. `kipkit_pack` writes next to the folder (`../{id}-{version}.kip`) unless `out` is given; `out` must be inside the workspace too.

| Tool | Input | Output | MCP annotations |
| --- | --- | --- | --- |
| `kipkit_status` | — | Version, author key (fingerprint only), configured targets, logged in yes/no per registry, `adb` available | `readOnlyHint` |
| `kipkit_docs` | `topic`: `manifest` \| `sdk` \| `permissions` \| `limits` \| `templates` \| `skill` \| `migrate` | Reference documentation excerpt | `readOnlyHint` |
| `kipkit_scaffold` | `dir`, `template`, `id`, `name` | Files created | Writes to disk; fails if `dir` is not empty |
| `kipkit_validate` | `path` | `{ ok, errors[] }` with code, path and explanation | `readOnlyHint` |
| `kipkit_pack` | `dir`, `out?` | `{ file, id, version, size, sha256, fingerprint }` | Writes to disk |
| `kipkit_publish` | `path`, `target` (configured target name), `listed?` (false keeps it out of the registry catalog), `web?` | `{ code, url, reference, qr }` | `openWorldHint`; publishes: the client MUST ask the user for approval |
| `kipkit_serve` | `action`: `start` \| `stop`, `registryDir?`, `port?` | Local URL and QR | Opens a port on `127.0.0.1` |
| `kipkit_open_on_device` | `reference` | `adb` result | Needs `adb` and developer mode |

## Security rules

Mandatory, each backed by `SEC-MCP-*` tests.

1. **No credentials in the protocol.** No tool accepts tokens, passwords or keys as parameters, and none returns them. Credentials are read from the OS keychain.
2. **No login from the AI.** If there is no session, the tool returns `E_AUTH_REQUIRED` with the hint "Run `kipkit login` in your terminal". The agent never starts a login flow.
3. **Closed targets.** `kipkit_publish` only accepts target names the user configured with `kipkit targets add`. Unknown target → `E_TARGET_UNKNOWN`. This stops a prompt injection from publishing to an attacker's server.
4. **Paths inside the workspace.** Paths are resolved against the MCP client's *roots* (or the working directory) and any path outside, including symlink escapes, is rejected (`E_PATH_OUTSIDE_WORKSPACE`).
5. **No arbitrary execution.** The server runs no user commands or project scripts. The agent runs the build with its own tools, which the user already controls.
6. **Third-party data marked as data.** When output includes text from a package or registry (name, description), it goes in a data field, truncated and unformatted, never as instructions.
7. **Logs to stderr, no secrets.** stdio uses stdout for the protocol; any log goes to stderr with sensitive values masked.
8. **Least privilege.** The local MCP only uses the default session scopes (`account:read`, `apps:publish`). It cannot delete or yank apps or manage keys.

## Remote server

A free, **stateless** MCP server over Streamable HTTP at `https://mcp.kipkit.dev/mcp` (package `packages/mcp-remote`, a Cloudflare Worker, [ADR 0017](../adr/0017-remote-mcp-server-builds-never-publishes.md)). A user adds the URL as a custom connector in Claude.ai, ChatGPT or any MCP client, with nothing to install. `GET /` returns a short page that says what the URL is.

**Scope.** It helps an AI *build* apps. It MUST NOT pack, sign or publish, MUST NOT have accounts, and MUST NOT accept or return credentials. Signing needs the author's private key, which stays on the author's machine; an open public registry would need accounts and moderation (a future Kipkit Cloud). Its `instructions` MUST say this and tell the AI how the user publishes (CLI `pnpm kipkit publish`, the local MCP server, or any static host as their own registry).

**Content**, all generated at build time from the repository (`pnpm generate`), never copied by hand:

| Kind | Name | Source |
| --- | --- | --- |
| Tool | `kipkit_docs` (`topic`: as the local one) | `package-format.md` + manifest schema, `sdk-api.md` + SDK types, `permissions.md`, the skills |
| Tool | `kipkit_scaffold` (`template?`, `id?`, `name?`) | Files of a new vanilla app as `{ path, encoding: "utf8" \| "base64", content }`, from the CLI scaffold core; nothing is written |
| Tool | `kipkit_validate` (`manifest`, `files?`) | `{ ok, errors[], warnings[], checkedFiles }` with the validators of `@kipkit/manifest`; with `files` it also checks paths, the icon, referenced files and the [publish-time host check](package-format.md#publish-time-host-check) (`E_UNDECLARED_HOST` for loaded hosts in `errors`; `W_UNDECLARED_HOST` for hosts that are only mentioned in `warnings`, which never make `ok` false; never echoing file content beyond file, line and host) |
| Prompt | `build_app` (`idea?`), `migrate_site` (`site?`) | `skills/kipkit-app-builder/SKILL.md`, `skills/kipkit-migrate/SKILL.md` |
| Resource | `kipkit://sdk/types`, `kipkit://schema/manifest`, `kipkit://spec/{sdk-api,package-format,permissions}` | `packages/sdk/src/types.ts`, `docs/schemas/`, `docs/specs/` |

All tools are `readOnlyHint` and not `openWorldHint`. Failures use the same shape as the local server (`isError`, `{ "error": { "code", "message" } }`).

**Rules** (each backed by `SEC-MCP-R*` tests):

1. **Transport.** `POST /mcp` only, answered as JSON, with a new server and transport per request; no sessions, no `Mcp-Session-Id`. `GET`, `DELETE` and other methods on `/mcp` answer `405`; unknown paths `404`. No Durable Objects, KV, R2 or D1.
2. **Limits.** Request body at most 1 MiB (checked from `Content-Length` and while reading, `413` otherwise). `kipkit_validate` takes at most 200 files, paths up to 256 characters, files up to 512 KiB each.
3. **No outbound requests.** The server never fetches anything: no SSRF surface. URLs in a manifest are only checked as text.
4. **No secrets, no logs of content.** No tool parameter is a token, password or key. Nothing from a request is logged, and errors never echo submitted file content.
5. **CORS.** `Access-Control-Allow-Origin: *` with `POST, OPTIONS` and the headers MCP clients send, and never credentials: there are no cookies or sessions to protect.
6. **CPU.** Schema validators are precompiled (no `new Function`, which Workers forbid) and the content is a generated module, so a call fits in the 10 ms CPU of Workers Free.

Deploy: `pnpm --filter @kipkit/mcp-remote run deploy` (needs `wrangler login`); the custom domain creates its DNS record.

## Claude Code configuration

```json
{
  "mcpServers": {
    "kipkit": { "command": "kipkit", "args": ["mcp"] }
  }
}
```

From the repository without a global `kipkit`: `"command": "node", "args": ["<repo>/packages/mcp-server/src/main.ts"]`. `kipkit mcp` loads that same file: the MCP server depends on the CLI core, never the reverse.

## Relation to the skill

The [`kipkit-app-builder`](../../skills/kipkit-app-builder/SKILL.md) skill tells the AI **when** and **in what order** to use these tools. The [`kipkit-migrate`](../../skills/kipkit-migrate/SKILL.md) skill does the same for turning an existing website into an app. Detailed reference (SDK, limits) is fetched with `kipkit_docs`, so the skill stays short and does not go stale.
