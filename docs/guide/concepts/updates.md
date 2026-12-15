---
title: Updates and channels
section: Concepts
order: 7
description: How app updates and launcher updates work, and the stable and beta channels.
---

# Updates and channels

## App updates

The launcher checks the registry of each installed app when you open the launcher and when you open the app (at most once an hour per app), and once a day in the background.

- Only a **greater** version of the **same** app id is an update. A lower version is refused (`E_DOWNGRADE`).
- The new package must be signed by the same author key that was pinned at install, or carry a valid rotation.
- If the update asks for **no new permission and no new network site**, it installs silently, with the same download and signature checks as any install.
- If it adds a permission or a site, it **waits for your consent**. Until you accept, the old version keeps running.
- A failed check or update changes nothing and is retried later.

For authors this means: raise `version` in `manifest.json`, then `kipkit publish` again.

## Launcher updates

The launcher updates itself from [GitHub releases](https://github.com/kipkit/kipkit/releases). In **Settings** you see the installed version, choose a channel and tap **Check for updates**.

| Channel | You get | Where |
| --- | --- | --- |
| **Stable** (default) | Releases the owner has promoted after testing | [Latest release](https://github.com/kipkit/kipkit/releases/latest) |
| **Beta** | The newest release, including pre-releases that are still being tested | [All releases](https://github.com/kipkit/kipkit/releases) (those marked *Pre-release*) |

A stable launcher never takes a pre-release. A beta launcher takes the highest newer release of either kind. Switching channel deletes a downloaded update and checks again at once. An installed beta stays until a newer stable release exists.

The APK is signed with the same key for every release, so Android installs updates over the existing app and keeps your apps and their data.

See [Changelog](../changelog.md) for release notes.
