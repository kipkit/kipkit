---
title: MCP servers
section: Build
order: 9
description: Add the Kipkit MCP server to Claude.ai, ChatGPT or any MCP client, and run the local server that can publish.
---

# MCP servers

The [Model Context Protocol](https://modelcontextprotocol.io) lets an AI call tools. Kipkit has two servers.

| | Remote | Local |
| --- | --- | --- |
| Address | `https://mcp.kipkit.dev/mcp` | `kipkit mcp` (stdio) |
| Install | Nothing: add the URL | The Kipkit repository and Node.js |
| Can do | Read the reference, scaffold files, validate a manifest | The same, plus pack, sign, publish and serve |
| Cannot do | Pack, sign or publish. It has no accounts and keeps nothing | Anything outside your workspace or targets |
| Account | None | None |

## Remote server

The URL is free and public: **`https://mcp.kipkit.dev/mcp`**. It answers each request on its own, with no sessions, no accounts, no logs of what you send, and no outbound requests. It helps an AI *build* a Kipkit app; you publish with the CLI or the local server, because signing needs your private key, which stays on your machine.

### Add it to Claude.ai

1. Open **Settings → Connectors** (on a Team or Enterprise plan an owner adds connectors for the organization).
2. Choose **Add custom connector**.
3. Name it `Kipkit` and paste `https://mcp.kipkit.dev/mcp`. No sign-in is needed.
4. In a chat, enable the connector from the tools menu, then ask: "Build me a Kipkit app that…".

### Add it to ChatGPT

1. Open **Settings → Connectors** and, if needed, turn on developer mode under advanced settings (custom MCP connectors are limited to some plans).
2. Create a connector, give it the name `Kipkit` and the URL `https://mcp.kipkit.dev/mcp`, with no authentication.
3. Select the connector in a new chat.

Menus change from time to time; look for "custom connector" or "MCP server" in your app's settings.

### Add it to Claude Code and other clients

```sh
claude mcp add --transport http kipkit https://mcp.kipkit.dev/mcp
```

Any client that supports Streamable HTTP MCP servers works with the same URL.

### What it offers

- **Tools:** `kipkit_docs` (the manifest, SDK, permissions, limits and skills), `kipkit_scaffold` (the files of a new app, nothing written to disk) and `kipkit_validate` (check a manifest and files).
- **Prompts:** `build_app` and `migrate_site`, which carry the two skills.
- **Resources:** the SDK types, the manifest schema and the specs.

Everything is generated from the repository on every change, so it stays current. Details: [MCP tools reference](../reference/mcp-tools.md).

## Local server

The local server runs on your computer, so it can use your author key (in your keychain) and your configured targets. It never receives tokens or keys through the protocol.

```json
{
  "mcpServers": {
    "kipkit": { "command": "kipkit", "args": ["mcp"] }
  }
}
```

From a clone of the repository without a global `kipkit`:

```json
{
  "mcpServers": {
    "kipkit": { "command": "node", "args": ["<repo>/packages/mcp-server/src/main.ts"] }
  }
}
```

Tools today: `kipkit_status`, `kipkit_validate`, `kipkit_pack` and `kipkit_publish`. Your MCP client should ask you to approve `kipkit_publish` each time. It publishes only to targets you added with `kipkit targets add`.

See [Build apps with AI](with-ai.md) for the whole workflow.
