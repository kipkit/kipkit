<p align="center"><img src="brand/kipkit-icon.svg" alt="Kipkit logo" width="112"></p>

# Kipkit

**The new way to make simple apps with AI.** Describe the app to your AI, publish it with one command, and open it on your phone with a six-character code, a link or a QR. No app store, no review queue, no server to run.

Kipkit apps are ordinary web apps (plain HTML, React, Vue, Svelte, anything that builds to static files). The Kipkit launcher installs them, runs each one isolated in its own origin and, through an SDK with permissions, gives them what the web lacks: scheduled reminders even with the app closed, storage that is never evicted, and signed updates that only come from the same author.

Website: **[kipkit.dev](https://kipkit.dev)**

```
Your AI builds the app (React, Vue, plain HTML…)
        │  kipkit publish
        ▼
Registry (any static host, or your PC)  ──►  code / link / QR
        │
        ▼
Kipkit launcher: permission sheet → download → verify signature → icon in the app grid
```

## What is here

| Folder | What |
| --- | --- |
| `launcher-android/` | The Android launcher (Kotlin) |
| `packages/cli/` | `kipkit` CLI: create, validate, pack, sign, publish, serve |
| `packages/mcp-server/` | MCP server so any AI agent can build and publish apps |
| `packages/sdk/` | `host.*` SDK for apps, with a browser fallback |
| `packages/manifest/` | Shared schemas and validator |
| `skills/` | Skills that teach an AI to build or migrate Kipkit apps |
| `docs/` | Specs, security model, decisions (start at [`docs/README.md`](docs/README.md)) |

## Status

Alpha. Android today; Windows will follow. See [`docs/STATUS.md`](docs/STATUS.md) for what is done and what comes next.

## Try it from source

Node from `.nvmrc` and pnpm:

```sh
corepack enable pnpm
pnpm install
pnpm kipkit new my-app      # create an app
pnpm kipkit serve <folder>  # serve a registry from your PC
```

The full command list is in [`CLAUDE.md`](CLAUDE.md#commands) and [`docs/specs/cli.md`](docs/specs/cli.md).

## Report a problem

- Bugs and ideas: [GitHub issues](https://github.com/kipkit/kipkit/issues/new/choose).
- Security vulnerabilities: privately, see [`SECURITY.md`](SECURITY.md).
- How to contribute: [`CONTRIBUTING.md`](CONTRIBUTING.md).

## For AI agents

Read [`CLAUDE.md`](CLAUDE.md) (or [`AGENTS.md`](AGENTS.md)).

## License

[Apache-2.0](LICENSE). See [ADR 0014](docs/adr/0014-open-core-license-and-business-model.md) for the business model.
