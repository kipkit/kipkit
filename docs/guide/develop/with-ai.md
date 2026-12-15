---
title: Build apps with AI
section: Build
order: 7
description: Let an AI build, validate and publish Kipkit apps with the skills and the MCP servers.
---

# Build apps with AI

Kipkit is designed so that an AI can build an app from a description, and so that you stay in control of what it can do. Two pieces make that work:

| Piece | What it does | Where it lives |
| --- | --- | --- |
| **Skills** | Teach an AI the workflow, the SDK, the limits and the hard rules | [`skills/`](https://github.com/kipkit/kipkit/tree/main/skills) in the repository |
| **MCP servers** | Give the AI tools: read the reference, scaffold, validate, pack, publish | [Remote](mcp.md#remote-server) (build help only) and [local](mcp.md#local-server) (can publish) |

## The two skills

- **`kipkit-app-builder`**: build, validate and publish a new app. It covers the workflow, background tasks, reminders, sign-in and the hard rules.
- **`kipkit-migrate`**: turn an existing website into an app. See [Migrate an existing website](migrate.md).

To use them with Claude Code, copy the folders into your skills directory (`~/.claude/skills/` for all projects, or `.claude/skills/` in one project):

```sh
cp -r skills/kipkit-app-builder skills/kipkit-migrate ~/.claude/skills/
```

Other AI tools can simply be told to read `skills/kipkit-app-builder/SKILL.md` first. The remote MCP server also offers both as prompts (`build_app`, `migrate_site`), so nothing has to be installed.

## A typical session

1. **You:** "Build a Kipkit app that reminds me to drink water every two hours."
2. The AI checks your setup (`kipkit_status` or `kipkit doctor`), scaffolds the project, writes the app with the minimum permissions, and validates it.
3. The AI asks you before publishing, and publishes only to a target **you** configured.
4. You get a code, a link and a QR, and the app appears on your phone.

## Guardrails

These rules are built into the tools, not just the instructions:

- The AI never sees or handles your **author key** or any token. Signing happens in the CLI against your keychain.
- `kipkit publish` accepts only **targets you configured**; an AI cannot invent a destination.
- File access is limited to your workspace folder.
- The tools never run your project's build scripts or arbitrary commands.
- Text from registries and packages is treated as data, never as instructions.

## Tips for good results

- Say what the app should do and what data it needs; the AI can infer the rest.
- Ask for the **fewest permissions** that work and a list of every network host it contacts, then read the manifest yourself. It is short.
- For reminders and background checks, mention that the app must keep working when a permission is declined.
- Test on your phone with a local registry before publishing for others ([first app guide](../first-app.md)).
