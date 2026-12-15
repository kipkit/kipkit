---
title: SDK overview
section: Build
order: 1
description: Using the host object in a Kipkit app: import, capabilities, events, errors and the browser fallback.
---

# SDK overview

The SDK gives your app the abilities the web lacks. It is one object, `host`.

```js
import { host } from '@kipkit/sdk';             // with a bundler
// import { host } from './kipkit-sdk/index.js'; // without one: `kipkit new` copies the SDK into your folder

if (host.has('schedule')) {
  await host.schedule({ id: 'workout', at: '2027-01-15T19:00:00', title: 'Workout' });
}
```

In the launcher, `host` talks to the native bridge. In a normal browser, a **polyfill** does what the web can do and rejects the rest with `E_NOT_SUPPORTED`, so you can develop and test your app in any browser.

## Check before you call

`host.has(capability)` returns `true` only if the runtime supports it **and** the permission is currently granted. Always guard, and keep the app working without it.

| Capability | Needs permission | Page |
| --- | --- | --- |
| `storage` | none | [Storage and secrets](storage-and-secrets.md) |
| `notify`, `schedule` | `notifications` | [Notifications](notifications.md) |
| `schedule.exact` | `notifications.exact` | [Notifications](notifications.md) |
| `background` | `background` | [Background tasks](background-tasks.md) |
| `secrets` | `secrets` | [Storage and secrets](storage-and-secrets.md) |
| `files.open`, `files.save`, `clipboard.write` | `files.read`, `files.write`, `clipboard.write` | [Files and clipboard](files-and-clipboard.md) |
| `auth` | `auth` | [Sign-in](sign-in.md) |

> **What exists today.** The launcher implements `host.apiVersion`, `runtime`, `app`, `has`, `on`, `storage`, `notify`, `schedule`, `cancel`, `scheduled` and `auth`, plus background tasks. Secrets, files and clipboard are specified but not in the launcher yet: a package may declare them, and `host.has()` simply returns `false`. The [SDK reference](../reference/sdk.md) always shows the current state.

## Information

```js
host.apiVersion;   // 1
host.runtime;      // 'android' | 'windows' | 'browser'
host.app;          // { id, version, name }
```

In a browser, `host.app` is a best effort: `id` is the page host name, `version` is `0.0.0` and `name` is the page title.

## Lifecycle events

```js
const off = host.on('resume', () => refresh());   // the app came to the front
host.on('pause', () => saveDraft());              // it left the front
off();                                            // unsubscribe
```

In the launcher the host can only send events after the page's first bridge call, so the very first `resume` of a fresh page is not delivered. In a browser the events follow `document.visibilityState`. Tapping a notification opens the app and emits `resume`.

## Errors

Every async call rejects with a `HostError` that has a `code`:

```js
try {
  await host.storage.set('draft', text);
} catch (error) {
  if (error.code === 'E_QUOTA_EXCEEDED') showMessage('Storage is full');
  else throw error;
}
```

| Code | Meaning |
| --- | --- |
| `E_NOT_SUPPORTED` | The runtime lacks this capability |
| `E_PERMISSION_DENIED` | Not declared, not granted or revoked |
| `E_INVALID_ARGUMENT` | Parameters outside the limits |
| `E_QUOTA_EXCEEDED` | Storage or item quota exceeded |
| `E_RATE_LIMITED` | Too many calls in a short time |
| `E_CANCELLED` | The user cancelled a picker or dialog |
| `E_INTERNAL` | Host error |

## Types

`@kipkit/sdk` ships TypeScript types (`host.d.ts`). The complete list is at the end of the [SDK reference](../reference/sdk.md#typescript-types).
