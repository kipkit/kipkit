---
title: Registries
section: Concepts
order: 5
description: A registry is a folder of static files. What is in it and how to host one for free.
---

# Registries

A **registry** is where your published apps live. It is nothing more than a set of **static files** under an HTTPS address. Anything that serves files can be a registry: a VPS, a NAS, GitHub Pages, Cloudflare Pages, or `kipkit serve` on your own PC. There is no account and no server code.

## What is inside

| File | What it is |
| --- | --- |
| `kipkit-registry.json` | The registry's name and protocol version |
| `apps/{code}.json` | Metadata of the latest version of one app, including a copy of its manifest |
| `apps/{code}/icon.png` | The icon for the review sheet |
| `packages/{id}/{version}.kip` | The signed packages |
| `i/{code}/` | A small install page with a QR for humans |
| `apps.json` | Optional catalog, so the launcher can list the apps for browsing |

`kipkit registry init` creates the folder and `kipkit publish` fills it. Exact formats and limits are in the [registry reference](../reference/registry.md).

## Targets: where `publish` may write

`kipkit publish --to <name>` only accepts a **target** you configured yourself with `kipkit targets add`. That is a deliberate safety rule: an AI that drives the CLI cannot invent a destination and send your package to a stranger.

```sh
kipkit registry init my-registry --name "My apps"
kipkit targets add public my-registry --url https://apps.example.com
kipkit publish my-app --to public
```

`--url` is the public HTTPS address of the folder. With it, `publish` prints a link and a QR you can share.

## Hosting one for free

You only have to put the folder on the web. After each `kipkit publish`, deploy the folder again.

| Where | How |
| --- | --- |
| **Your PC** | `kipkit serve --target public`. Reach it from the phone over USB (`adb reverse`, Developer mode) or over HTTPS with `tailscale serve`. Good for development and for friends on your tailnet. |
| **GitHub Pages** | Keep the registry folder in a repository (the `docs/` folder or a `gh-pages` branch), enable Pages, and use `https://<you>.github.io/<repo>` as the target URL. Commit and push after publishing. |
| **Cloudflare Pages** | Create a Pages project for the folder and deploy it with `wrangler pages deploy my-registry`. Use the `*.pages.dev` address, or your own domain, as the target URL. |
| **Any static host** | Netlify, a VPS with nginx, a NAS: anything that serves files over HTTPS. Send `ETag` and `Cache-Control: no-cache` for `apps/*.json` if you can, so updates show up quickly. |

The launcher needs a valid HTTPS certificate. The one exception is `http://127.0.0.1` in Developer mode.

## The default registry

A bare code (`089-MMK`) is only ever looked up in the launcher's **default registry**, which is `apps.kipkit.dev` on release builds. A code is never searched across other registries, so nobody can hijack a code by registering it elsewhere. You can change the default registry in Settings, or write the registry in the reference: `K7Q2XM@apps.example.com`.

## Unlisted apps

`kipkit publish --unlisted` keeps an app out of `apps.json`. It still installs with its code, link or QR. Listing only controls browsing; it is not access control, so do not put secrets in an "unlisted" app.
