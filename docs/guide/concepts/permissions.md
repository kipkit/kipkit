---
title: Permissions
section: Concepts
order: 2
description: How Kipkit permissions work: declared in the manifest, consented at install, revocable at any time.
---

# Permissions

Permissions are how an app gets abilities beyond a normal web page. They follow four rules:

- **Declared, not requested.** An app lists every permission in its manifest. There is no way to ask for more while running: what is not declared does not exist for the app.
- **Consent at install.** The app page shows each permission in plain language and the sites the app connects to. The user accepts the whole set or cancels.
- **Revocable (planned).** The design lets the user switch any permission off; the matching API then rejects with `E_PERMISSION_DENIED`. The launcher does not have per-permission switches yet, so today the user's choice is to install or not, and to uninstall. Write your app as if a permission can be missing anyway.
- **Re-consent on change.** An update that adds a permission or a network site does **not** install until the user accepts it. Until then, the previous version keeps running.

Storage needs no permission: every app has a quota of its own.

## The catalog

| Permission | What it unlocks | Risk |
| --- | --- | --- |
| `notifications` | Show and schedule notifications | Low |
| `notifications.exact` | Ask for exact reminder times | Low |
| `background` | Run [background tasks](../develop/background-tasks.md) | Medium |
| `secrets` | Encrypted storage for tokens and passwords | Medium |
| `files.read` | Open files the user picks | Medium |
| `files.write` | Save files where the user chooses | Medium |
| `clipboard.write` | Copy text to the clipboard | Low |
| `auth` | [Sign in](../develop/sign-in.md) to other services through the system browser | Medium |

The exact wording shown on the app page, and notes for each permission, are in the generated [permissions reference](../reference/permissions.md#catalog).

## Design for "no"

A user can decline anything (and will be able to revoke it later), and your app may also run in a plain browser. Always check the capability, and keep the app useful without it:

```js
import { host } from './kipkit-sdk/index.js';

if (host.has('schedule')) {
  await host.schedule({ id: 'daily', at: '2027-01-01T09:00:00', title: 'Check in', repeat: 'daily' });
} else {
  showHint('Turn on notifications in the launcher to get reminders.');
}
```

`host.has()` is `true` only when the runtime supports the capability **and** the permission is currently granted.

## Ask for the minimum

The app page is your app's first impression. Declare only what the app truly uses; every extra permission is a reason for a user to say no. The same goes for network sites: [list only the hosts you call](network.md).
