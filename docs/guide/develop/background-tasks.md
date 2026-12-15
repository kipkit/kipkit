---
title: Background tasks
section: Build
order: 4
description: Run a small script every 15 minutes or more, with the app closed, to check a server and notify.
---

# Background tasks

A background task lets your app do something periodically with the app closed, typically **"ask my server whether there is news, and notify"**. It needs the `background` permission, and the `notifications` permission if it notifies. Check with `host.has('background')`.

## Declare it

In `manifest.json`:

```json
{
  "permissions": ["background", "notifications"],
  "network": { "connect": ["api.example.com"] },
  "tasks": [
    { "id": "check-news", "script": "tasks/check.js", "every": "30m", "requiresNetwork": true }
  ]
}
```

| Field | Meaning |
| --- | --- |
| `id` | `[a-z0-9-]`, unique in the app |
| `script` | One JavaScript file in the package |
| `every` | `15m` or more: minutes (`m`), hours (`h`) or days (`d`) |
| `at` | `HH:MM` local time of the first run; only with `every` in days |
| `requiresNetwork` | Run only when online |

At most five tasks per app.

## Write it

A task is **one self-contained ES module** with a default function. Bundle your imports into the file. It runs in a small JavaScript engine **without DOM, `window`, timers or global `fetch`**. Everything it can reach is `ctx`:

```js
// tasks/check.js
export default async function run(ctx) {
  const token = await ctx.storage.get('token');         // saved by the app with host.storage
  if (!token) return;                                    // nothing to do is not an error

  const res = await ctx.fetch('https://api.example.com/news?since=' + (ctx.lastRun ?? 0), {
    headers: { Authorization: 'Bearer ' + token },
  });
  if (!res.ok) throw new Error('server said ' + res.status);   // counts as a failed run

  const { count } = await res.json();
  if (count > 0) await ctx.notify({ title: 'News', body: count + ' new', tag: 'news' });
}
```

| `ctx` member | Meaning |
| --- | --- |
| `storage` | Same store as `host.storage` |
| `notify({ title, body?, tag? })` | Same as `host.notify`; shares the hourly budget with the app |
| `fetch(url, init?)` | HTTPS to the hosts in `network.connect` only; resolves with `{ ok, status, headers, text(), json() }` |
| `now`, `lastRun`, `taskId` | When this run started, when the last one did, and the task id |

TypeScript: `import type { TaskContext } from '@kipkit/sdk'`.

## What to expect

- Android repeats the task about every `every` and **may delay it**, especially in Doze and with battery savers. Say "about every 15 to 30 minutes", never promise exact times.
- Each run has a time limit, a memory limit and a cap on `fetch` calls. A script error, a timeout or a broken limit is a failed run.
- **Five failed runs in a row switch the task off** and show a notification; updating the app turns it on again. So make the script tolerate an offline or empty server: return, do not throw, when there is nothing to do.
- The launcher checks on every run that the app is installed, holds `background` and the task is enabled.
- Tasks read the same `host.storage` as your app, so the app must save what the task needs (tokens, last seen ids) there. They cannot read IndexedDB or OPFS.

The numbers and every rule are in the [SDK reference](../reference/sdk.md#background-tasks). The Rain Alert [sample app](../reference/examples.md#rain-alert) is a complete example.
