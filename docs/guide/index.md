---
title: Kipkit documentation
section: Start
order: 1
description: What Kipkit is, how to install the launcher and your first app, and the reference for the SDK, CLI and manifest.
---

# Kipkit documentation

**Kipkit** is a launcher for small web apps. You describe an app to your AI (or write it yourself), publish it with one command, and open it on your Android phone with a six-character code, a link or a QR. There is no app store, no review queue and no server you have to run.

A Kipkit app is an ordinary web app: plain HTML, React, Vue, Svelte, anything that builds to static files. The launcher installs it, runs it isolated in its own origin and, through an [SDK with permissions](develop/sdk.md), gives it what the web lacks: reminders that fire with the app closed, background checks, storage that is never evicted, and updates that only the original author can sign.

> Kipkit is in alpha and runs on Android today. Windows will follow.

## Where to start

- **I want to try an app.** [Install the launcher](install.md), then add one of the [sample apps](reference/examples.md) with its code.
- **I want to build an app.** Follow [Your first app](first-app.md): five minutes from `kipkit new` to the app on your phone.
- **I want my AI to build it.** Read [Build apps with AI](develop/with-ai.md) and add the [MCP server](develop/mcp.md).
- **I already have a website.** See [Migrate an existing website](develop/migrate.md).
- **I want to know what an app can do to my phone.** Read [Permissions](concepts/permissions.md) and the [security model](concepts/security.md).

## How it fits together

```text
Your AI (or you) builds the app
        │  kipkit publish
        ▼
Registry: static files on any host, or your own PC   ──►  code / link / QR
        │
        ▼
Kipkit launcher: review sheet → download → verify signature → icon in the app grid
```

1. The author builds the app and runs `kipkit pack`: a signed `.kip` file with the app and a [manifest](concepts/apps-and-manifest.md).
2. `kipkit publish` copies it into a [registry](concepts/registries.md), which is just a folder of static files that any web host can serve.
3. The user enters the [code, link or QR](concepts/codes-links-qr.md) in the launcher. The review sheet lists what the app asks for, and only then is it installed.

## What is generated and what is written

The pages under *Reference* are generated from the same files the launcher and the CLI are built against (the specs, `host.d.ts`, the manifest schema and the CLI's command list), so they cannot drift from the code. The other pages are written by hand and link to the reference for the exact limits.
