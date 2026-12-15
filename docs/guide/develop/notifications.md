---
title: Notifications
section: Build
order: 3
description: host.notify, host.schedule, host.cancel and host.scheduled: reminders that fire with the app closed.
---

# Notifications

Needs the `notifications` permission. On Android 13 and newer the launcher also asks the system notification permission once. Check support with `host.has('notify')` and `host.has('schedule')`.

## Show one now: `host.notify`

```js
await host.notify({ title: 'Backup done', body: '42 files', tag: 'backup' });
```

| Parameter | Type | Notes |
| --- | --- | --- |
| `title` | string | Required |
| `body` | string | Optional |
| `tag` | string | Optional; a new notification with the same tag replaces the old one |

Returns `Promise<void>`. Errors: `E_PERMISSION_DENIED`, `E_INVALID_ARGUMENT` (text too long), `E_RATE_LIMITED` (hourly budget used up).

## Schedule one: `host.schedule`

Reminders are **local**: the app schedules them on the phone and the system fires them even with the app closed. (To ask a server whether there is news, use a [background task](background-tasks.md).)

```js
const { exact } = await host.schedule({
  id: 'workout',                    // [a-z0-9-], up to 64 characters
  at: '2027-01-15T19:00:00',        // local ISO 8601 time, or epoch milliseconds
  title: 'Workout',
  body: 'Leg day',
  repeat: 'daily',                  // optional: 'daily' or 'weekly'
});
```

- **Returns** `{ exact: boolean }`. It is `false` when the system only allows a time window. Declare `notifications.exact` to ask for exact times; on newer Android the launcher sends the user to the exact-alarm setting, and if it is not granted an inexact window is used.
- Scheduling again with the **same `id` replaces** the previous reminder and is cheap, so sync your reminders whenever your data changes.
- `repeat` keeps the local wall-clock time across daylight saving changes.
- Errors: `E_PERMISSION_DENIED`, `E_INVALID_ARGUMENT` (bad id or time, text too long), `E_QUOTA_EXCEEDED` (too many scheduled).

## Cancel and list

```js
await host.cancel('workout');
const all = await host.scheduled();   // [{ id, at, repeat?, title, body? }], `at` = next time it fires
```

## Keeping reminders in sync

For apps with data (events, medication times), compute what should be scheduled, compare with `host.scheduled()` and apply only the difference. Do it when the data changes and on `resume`. Use a prefix for your own ids and only touch those. The [`kipkit-app-builder` skill](https://github.com/kipkit/kipkit/blob/main/skills/kipkit-app-builder/SKILL.md) has a ready-to-copy pattern, and the [sample apps](../reference/examples.md) Pill Reminders and Focus Timer use it.

Always give users an in-app switch to turn reminders off, besides the system setting. Limits (text length, how many reminders, notifications per hour) are in the [SDK reference](../reference/sdk.md#notifications).
