---
title: Storage and secrets
section: Build
order: 2
description: host.storage for app data and host.secrets for tokens: parameters, results, errors and examples.
---

# Storage and secrets

## `host.storage`

A key-value store shared by your app and its [background tasks](background-tasks.md). It needs **no permission** and is never evicted by the browser, unlike `localStorage` in a normal tab.

| Call | Returns | Notes |
| --- | --- | --- |
| `host.storage.get(key)` | `Promise<T \| undefined>` | `undefined` when the key does not exist |
| `host.storage.set(key, value)` | `Promise<void>` | `value` must be JSON-serializable |
| `host.storage.delete(key)` | `Promise<void>` | Deleting a missing key is fine |
| `host.storage.keys(prefix?)` | `Promise<string[]>` | Optionally only keys starting with `prefix` |

Errors: `E_INVALID_ARGUMENT` (key or value over the limits), `E_QUOTA_EXCEEDED` (the app's total quota). The limits are in the [SDK reference](../reference/sdk.md#key-value-storage).

```js
await host.storage.set('settings', { theme: 'dark', remindAt: '09:00' });
const settings = (await host.storage.get('settings')) ?? { theme: 'light' };
const drafts = await host.storage.keys('draft:');
```

Use `host.storage` for small state and for anything a background task must read. For large data or queries you may use your own origin's IndexedDB or OPFS, but tasks **cannot** read those. In a browser the polyfill stores keys in `localStorage` with a `kipkit:{app id}:` prefix.

## `host.secrets`

Encrypted storage for values the user enters in your app, like a Jira or GitHub token. It is encrypted with the operating system's secure store (Android Keystore), never synced and never leaves the device.

| Call | Returns |
| --- | --- |
| `host.secrets.get(name)` | `Promise<string \| undefined>` |
| `host.secrets.set(name, value)` | `Promise<void>` |
| `host.secrets.delete(name)` | `Promise<void>` |

Needs the `secrets` permission (capability `secrets`). Errors: `E_PERMISSION_DENIED`, `E_NOT_SUPPORTED` (always in a browser: secrets are **never** written to `localStorage`), `E_INVALID_ARGUMENT`, `E_QUOTA_EXCEEDED`.

```js
if (host.has('secrets')) {
  await host.secrets.set('jira-token', tokenFromForm);
} else {
  showMessage('This device cannot store the token securely, so it will not be kept.');
}
```

> **Not in the launcher yet.** `host.secrets` is specified but `host.has('secrets')` is `false` today. Until it ships, keep short-lived tokens in `host.storage` (readable by your app only) and tell users that. Never hard-code a token in the package.
