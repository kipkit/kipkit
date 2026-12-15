---
title: Migrate an existing website
section: Build
order: 8
description: Turn a website, web app or PWA into a Kipkit app: what migrates as is and what has to change.
---

# Migrate an existing website

A Kipkit app is a site's **static build output** plus a `manifest.json` and an icon. Migrating means: get a static build, make it run under the launcher's rules, declare the minimum, validate and publish. You can do it by hand with this page, or ask an AI to use the [`kipkit-migrate` skill](https://github.com/kipkit/kipkit/blob/main/skills/kipkit-migrate/SKILL.md) (the [remote MCP server](mcp.md) offers it as the `migrate_site` prompt).

Only migrate code you own or have the right to use.

## Will it migrate?

| Your site | Verdict |
| --- | --- |
| HTML/CSS/JS folder, a single file, React, Vue, Svelte, Angular, Astro, Eleventy, Hugo | Migrates directly |
| Next.js, Nuxt, SvelteKit, Remix in **static export** mode | Migrates once you switch to static export; server-only features move to an external API |
| A front end that calls its own API | The front end migrates; the API stays where it is and is reached over HTTPS |
| Server-rendered only (PHP, WordPress, templates with cookie sessions) | Not as is. Rebuild the UI as a static app that calls the server as an API |

## Steps

1. **Build** with the project's own script (`npm run build`). The app folder is the **output** (`dist/`, `build/`, `out/`), never the source tree. Absolute paths and history-mode routers work.
2. **Fix what the launcher does not allow:**

   | Found in the code | What to do |
   | --- | --- |
   | Scripts, CSS or fonts from a CDN | Install or download them into the build. They are blocked even from a declared host |
   | `eval`, `new Function`, libraries that need them | Switch to a precompiled build |
   | `<iframe>` embeds | Replace with a link or an image |
   | Service worker or PWA plugin | Remove it; the app is already offline |
   | Cookie sessions | Use token auth, with the token kept in the app |
   | Google/GitHub/Microsoft login popups | Use [`host.auth` and `signIn`](sign-in.md) |
   | Analytics and trackers | Remove them, or declare their hosts so users see them |
   | Web Push, periodic background sync | Replace with [notifications](notifications.md) and [background tasks](background-tasks.md) |

3. **Declare network hosts.** Every API the app calls goes in `network.connect`. A backend you control must allow CORS for your app's origin (or `*` for public APIs without cookies).
4. **Write the manifest and icon.** Pick a stable reverse-domain `id` and never change it. The icon is a square PNG, at least 192×192. Declare only the permissions the code truly uses.
5. **Add native features only where something was lost.** Guard each with `host.has()` so the same build still works in a browser.
6. **Validate, test, publish:** `kipkit validate dist`, open the build in a browser with every capability absent, then `kipkit publish dist --to <target>`.

The skill has the full table, including per-provider sign-in steps.
