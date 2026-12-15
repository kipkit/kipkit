---
title: FAQ
section: More
order: 1
description: Short answers: platforms, cost, privacy, why an app does not install, offline use and publishing.
---

# FAQ

## Which devices are supported?

Android 8.0 or newer today. A Windows launcher is planned. Apps are web apps, so they also run in a normal browser through the SDK polyfill, with fewer abilities.

## Does it cost anything?

No. The launcher, the CLI and the MCP server are free and open source (Apache-2.0), and a registry can be hosted for free. See [Registries](concepts/registries.md).

## Where do I get the launcher?

Download the APK from [GitHub releases](https://github.com/kipkit/kipkit/releases/latest/download/kipkit.apk); see [Install the launcher](install.md).

## Do apps work offline?

Yes. An installed app is stored on the phone and loads from there. Anything that needs the network works only when you are online and only for hosts the app declared.

## What can an app see?

Only its own storage and what it declared in the manifest, which you approve at install. It cannot read other apps, your files (except ones you pick through a system picker, when that ships) or your accounts. See [Permissions](concepts/permissions.md) and the [security model](concepts/security.md).

## An app asks for a permission I do not like.

Decline the install on the app page. Per-permission switches in the app's settings are planned but not in the launcher yet, so for now the choice is to install or not. Well-made apps keep working when a permission is missing. If an update adds a permission, it waits for your approval and the old version keeps running.

## Why does the install fail?

The message shows a code. Common ones:

| Code | Meaning |
| --- | --- |
| `E_REGISTRY_NOT_FOUND` | The code does not exist in that registry. Check the code and the registry host |
| `E_REGISTRY_UNREACHABLE` | No network, or the registry is down |
| `E_REGISTRY_INSECURE` | The registry is not HTTPS (only `http://127.0.0.1` works, in Developer mode) |
| `E_KEY_MISMATCH` | The update is signed by a different key than the installed app |
| `E_DOWNGRADE` | The version is not greater than the installed one |
| `E_INTEGRITY` | The downloaded file does not match the registry's hash |

All codes: [registry reference](reference/registry.md#client-error-codes) and [manifest reference](reference/manifest.md#zip-container-rules).

## My `kipkit publish` says the version is not greater.

Raise `version` in `manifest.json`. Every release must be strictly greater than the previous one.

## Can I use React, Vue or Svelte?

Yes. Build to static files and run `kipkit validate` and `kipkit publish` on the output folder. `kipkit new` currently creates the plain (`vanilla`) template.

## Can an app run code in the background?

Yes, with the `background` permission and a task script, about every 15 minutes at best and at the system's discretion. See [Background tasks](develop/background-tasks.md).

## Where is my data?

On your phone. Storage is per app, never synced, and removed when you uninstall. The launcher itself has no account system. For what the launcher and the remote MCP server receive, see the privacy policy on [kipkit.dev](https://kipkit.dev).

## How do I report a bug or a vulnerability?

Bugs and ideas: [GitHub issues](https://github.com/kipkit/kipkit/issues/new/choose). Vulnerabilities: privately, see [SECURITY.md](https://github.com/kipkit/kipkit/blob/main/SECURITY.md).
