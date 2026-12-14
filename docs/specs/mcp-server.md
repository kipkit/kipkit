# MCP server

**Status:** Draft · **Version:** 1.2 · **Last updated:** 2026-12-14
**Depends on:** [`cli.md`](cli.md), [`auth.md`](auth.md), [`../02-security.md`](../02-security.md)

## Summary

A **local** MCP server over stdio (`kipkit mcp` or `npx @kipkit/mcp-server`) that exposes the CLI core to AI agents. It enables the loop "I ask for an app → the AI builds it → validates it → publishes it → it shows up on my phone" without the AI ever touching a credential.

## Tools

MVP: `kipkit_status`, `kipkit_validate`, `kipkit_pack`, `kipkit_publish` (implemented in `packages/mcp-server`). The rest are phase 2. Every tool returns its result as JSON text plus `structuredContent`; failures set `isError` and return `{ "error": { "code", "message", "hint"? } }`. Paths are relative to the first workspace root. `kipkit_pack` writes next to the folder (`../{id}-{version}.kip`) unless `out` is given; `out` must be inside the workspace too.

| Tool | Input | Output | MCP annotations |
| --- | --- | --- | --- |
| `kipkit_status` | — | Version, author key (fingerprint only), configured targets, logged in yes/no per registry, `adb` available | `readOnlyHint` |
| `kipkit_docs` | `topic`: `manifest` \| `sdk` \| `permissions` \| `limits` \| `templates` | Reference documentation excerpt | `readOnlyHint` |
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
