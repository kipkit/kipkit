# 0016. Background tasks: QuickJS in a WorkManager worker

**Status:** Accepted · **Date:** 2026-12-15

## Context

`docs/specs/sdk-api.md` already specified background tasks (manifest `tasks`, `background` permission, a script with a reduced `ctx`), but left the JavaScript engine open ("final pick via ADR in phase 2"). The owner's first use case is a work app that should ask its own server every 15 to 30 minutes whether there is something new and show a local notification, with no Kipkit server in between (STATUS, "Background tasks first").

## Decision

- **Engine:** QuickJS through the `io.github.dokar3:quickjs-kt` wrapper (Kotlin coroutines, memory limit, evaluation timeout and interrupt, ES modules, JVM and Android builds). Pinned to 1.0.15, the last release that compiles against `compileSdk` 36 (later ones need 37, like OkHttp 5.5); the unit tests use its JVM build, so the sandbox rules are tested on the PC, not only on a phone.
- **Scheduling:** one unique `PeriodicWorkRequest` (WorkManager) per task; Android raises anything under 15 minutes to 15 and may defer runs in Doze. A task with `at` is a periodic request of `every` days whose first run is delayed to that time of day. WorkManager's own retry and backoff are not used: a run always reports success to WorkManager, and the launcher counts failures itself (5 in a row switch the task off and tell the user).
- **One door:** the script's only ways out are `ctx.storage`, `ctx.notify` and `ctx.fetch`. Storage and notify go through the same validators and limits as the app window's bridge (`TaskHostCalls` in `:runtime`); `ctx.fetch` is OkHttp with the app's `network_rules`, HTTPS only, redirects followed by hand (each hop checked again), 5 MiB per response, 20 fetches per run. No DOM, timers, `import` of other files, secrets or files.
- **Limits per run:** 30 s wall time, 32 MiB memory. Runs of all apps go one at a time.
- **Rechecked at every run:** the app is installed, holds `background`, and the task is enabled; the launcher's own database is the source of truth, never the queued work.
- **Notifications** from a task never trigger the system permission prompt and share the app's 20-per-hour budget.

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| Run the task in a hidden WebView | A full browser engine per run: slow to start, heavy on battery, and it would have DOM and network paths outside the allowlist |
| Rhino / Duktape | Old language level and unmaintained; QuickJS is small and has ES2023 |
| FCM push instead of polling | Needs a relay and a Google dependency; planned separately (STATUS), polling is enough for notices that can wait |
| `ctx.secrets` now | `host.secrets` does not exist yet; tasks get it when it does |

## Consequences

- New module `:scheduler` (engine, fetch policy, schedule maths; JVM-tested) and a `tasks` table (Room v3, automatic migration).
- Updates re-register tasks; uninstall cancels them (`SEC-BG-06`).
- A task sees a daily `at` shift by up to an hour across a clock change until the launcher next starts.
