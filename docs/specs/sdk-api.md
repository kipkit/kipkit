# `host.*` SDK and bridge protocol

**Status:** Draft · **Host API:** 1 · **Version:** 1.3 · **Last updated:** 2026-12-15
**Depends on:** [`permissions.md`](permissions.md), [`package-format.md`](package-format.md)

## Usage

```ts
import { host } from "@kipkit/sdk";

if (host.has("schedule")) {
  await host.schedule({ id: "workout", at: "2026-12-13T19:00:00", title: "Workout", body: "Leg day" });
}
```

- In the launcher, `@kipkit/sdk` talks to the native bridge.
- In a browser, it uses a **polyfill** that implements what it can with web APIs and returns `E_NOT_SUPPORTED` for the rest.
- Apps MUST check `host.has()` and keep working without the capability.
- MVP: the SDK implements `apiVersion`, `runtime`, `app`, `has`, `storage`, `notify`, `schedule`, `cancel`, `scheduled`, `on` and `auth`, and runs manifest `tasks` (below). The rest of this page is phase 2 (see [`../../MVP.md`](../../MVP.md)).
- Apps without a bundler get the SDK as plain ES modules in `kipkit-sdk/` (`kipkit new` copies them); `import { host } from './kipkit-sdk/index.js'`.
- Browser polyfill details: `host.app` is best effort (`id` = page hostname, `version` `0.0.0`, `name` = document title); storage keys are prefixed `kipkit:{app.id}:`.

## Capabilities

`host.has(cap)` returns `true` only if the runtime supports it **and** the required permission is currently granted.

| Capability | Permission | Launcher | Browser polyfill |
| --- | --- | --- | --- |
| `storage` | — | Yes | Yes (prefixed `localStorage`) |
| `notify` | `notifications` | Yes | Yes, if the user grants `Notification` |
| `schedule` | `notifications` | Yes | No |
| `schedule.exact` | `notifications.exact` | Yes, if the OS grants it | No |
| `background` | `background` | Yes | No |
| `secrets` | `secrets` | Yes | **No** (never in `localStorage`) |
| `files.open` | `files.read` | Yes | Yes (`<input type=file>`) |
| `files.save` | `files.write` | Yes | Yes (download) |
| `clipboard.write` | `clipboard.write` | Yes | Yes (`navigator.clipboard`) |
| `auth` | `auth` | Yes | No |

## API

All async functions return a `Promise` and reject with `HostError { code, message }`.

### Info

```ts
host.apiVersion: number                       // 1
host.runtime: "android" | "windows" | "browser"
host.has(cap: Capability): boolean
host.app: { id: string; version: string; name: string }
host.on(event: "resume" | "pause", cb: () => void): () => void   // returns an unsubscribe function
```

In the launcher the events come from the app window coming to the front or leaving it (the host can only send them after the page's first bridge call, so the very first `resume` of a fresh page is not delivered); in a browser they follow `document.visibilityState`.

### Key-value storage

Shared between the app and its background tasks. For large data or queries the app MAY use its origin's IndexedDB/OPFS, but tasks **cannot** read those.

```ts
host.storage.get<T = unknown>(key: string): Promise<T | undefined>
host.storage.set(key: string, value: JsonValue): Promise<void>
host.storage.delete(key: string): Promise<void>
host.storage.keys(prefix?: string): Promise<string[]>
```

Limits: key ≤ 256 bytes; serialized value ≤ 256 KiB; total ≤ 10 MiB per app (`E_QUOTA_EXCEEDED`).

### Secrets

Encrypted with the OS secure store (Android Keystore, DPAPI/Credential Manager). Meant for tokens the user enters in the app (e.g. their Jira token). Never synced and never leave the device.

```ts
host.secrets.get(name: string): Promise<string | undefined>
host.secrets.set(name: string, value: string): Promise<void>
host.secrets.delete(name: string): Promise<void>
```

Limits: value ≤ 8 KiB; at most 50 secrets per app.

### Notifications

```ts
host.notify(n: { title: string; body?: string; tag?: string }): Promise<void>

host.schedule(s: {
  id: string;                         // [a-z0-9-]{1,64}; reusing an id replaces the previous one
  at: string | number;                // ISO 8601 local time or epoch ms
  title: string;
  body?: string;
  repeat?: "daily" | "weekly";
}): Promise<{ exact: boolean }>       // exact=false when the OS only allows an inexact window

host.cancel(id: string): Promise<void>
host.scheduled(): Promise<Array<{ id: string; at: number; repeat?: string; title: string; body?: string }>>  // at = next time it fires
```

Calling `schedule` again with the same `id` replaces it and is cheap, so apps can re-sync their reminders whenever their data changes. `repeat` keeps the local wall-clock time of the first occurrence across DST changes, whether `at` was given as local time, with an offset or as epoch ms.

Limits: `title` ≤ 80 chars, `body` ≤ 240; at most 64 scheduled per app; `notify` at most 20 per hour per app (`E_RATE_LIMITED`). Tapping a notification opens the app and emits `resume`.

### Files

Always mediated by a system picker. The app never sees paths.

```ts
host.files.open(o?: { accept?: string[]; multiple?: boolean }): Promise<Array<{ name: string; type: string; size: number; url: string }>>
host.files.save(o: { name: string; type: string; data: Blob | ArrayBuffer | string }): Promise<{ saved: boolean }>
```

`open` returns a single-use `url` on the app's origin (`/_kipkit/files/{token}`) that the app reads with `fetch`. It expires after 5 minutes or the first read. At most 50 MiB per file.

### Clipboard

```ts
host.clipboard.write(text: string): Promise<void>   // ≤ 64 KiB
```

### Sign-in

One provider-agnostic primitive ([ADR 0011](../adr/0011-generic-browser-sign-in.md)): open a URL in the **system browser** and get back the URL it was redirected to. The host never parses OAuth parameters, never sees client secrets and never stores tokens.

```ts
host.auth.open(o: {
  url: string;                          // https only, ≤ 8 KiB
  redirect?: "loopback" | "scheme" | "https";   // default "loopback"
  timeoutSeconds?: number;              // 30..600, default 300
}): Promise<{ callbackUrl: string; redirectUri: string }>
```

- `redirectUri` by kind: `loopback` → `http://127.0.0.1:{port}/` (random free port per call; the root path, which is the form Google documents and other providers accept); `scheme` → `dev.kipkit.launcher:/auth/callback`; `https` → reserved for an App Link on the production domain and rejected with `E_NOT_SUPPORTED` until then.
- The host replaces every `{redirect_uri}` in `url` (also in its percent-encoded form `%7Bredirect_uri%7D`, any hex case) with the percent-encoded `redirectUri` before opening it.
- `callbackUrl` is the full URL the browser landed on (≤ 8 KiB). With `loopback` the fragment never reaches the host: use `response_mode=query` (the default for the code flow).
- Rejections: `E_PERMISSION_DENIED` (no `auth`, or the app is not in the foreground), `E_INVALID_ARGUMENT` (not `https`, user info in the URL, too long, bad timeout), `E_RATE_LIMITED` (another sign-in is in progress anywhere in the launcher), `E_CANCELLED` (the user came back without finishing, the timeout passed, or the app was closed, cleared or uninstalled), `E_NOT_SUPPORTED` (`https` kind, or no browser on the device).
- Apps MUST check `state` (and use PKCE) themselves: another program on the device can reach the loopback port or fire the scheme (RFC 8252 §8). The helper below does it.

**Helper** (optional, runs in the app, works with any OAuth 2.0 / OIDC provider): `import { signIn } from '@kipkit/sdk/oauth'` (no bundler: `./kipkit-sdk/oauth.js`).

```ts
signIn(o: {
  authorizationEndpoint?: string;       // or issuer
  issuer?: string;                      // OIDC discovery: {issuer}/.well-known/openid-configuration
  tokenEndpoint?: string;               // if given (or discovered), the helper exchanges the code
  clientId: string;
  clientSecret?: string;                // only for providers that demand it from public clients (Google desktop clients); it is not secret
  scopes?: string[];
  redirect?: "loopback" | "scheme";
  params?: Record<string, string>;      // extra authorize parameters (prompt, login_hint, audience…)
}): Promise<{ code: string; codeVerifier: string; redirectUri: string; tokens?: Record<string, unknown> }>
```

It generates `state` and a PKCE S256 verifier, builds the authorize URL, calls `host.auth.open`, checks `state`, turns a provider `error` into `OAuthError { error, description }`, and, with a token endpoint, posts the code with `fetch` (the token host and the issuer must be in `network.connect`, and the endpoint must allow CORS; GitHub's does not, so GitHub apps exchange the code on their own backend). Tokens are returned to the app, which stores them (`host.secrets` when available).

Helper rules:

- `state` and the PKCE verifier are 32 random bytes each, base64url. `state` is checked **before** the provider `error`, so a forged error callback is also rejected.
- `params` cannot override `response_type`, `client_id`, `redirect_uri`, `scope`, `state`, `code_challenge` or `code_challenge_method`.
- Discovery runs only when `issuer` is given and an endpoint is missing; the document's `issuer` MUST equal the requested one (trailing slash ignored) and every endpoint MUST be `https`.
- The token request sends `Accept: application/json`.
- Errors: bad configuration (no endpoint or issuer, non-`https` endpoint, reserved key in `params`) → `HostError` `E_INVALID_ARGUMENT`; errors from `host.auth.open` pass through; `OAuthError.error` is the provider's code (`access_denied`, `invalid_grant`…) or one of the helper's own: `state_mismatch` (missing or different `state`) and `invalid_response` (no code, bad discovery document, non-JSON or failed token response without an OAuth error).

## Background tasks

A task script is **one self-contained ES module** (bundle imports; `import` of other files fails) exporting a default function. It runs in QuickJS, **without DOM, `window`, timers or global `fetch`**: everything it can reach is `ctx`.

```js
// tasks/check.js
export default async function run(ctx) {
  const res = await ctx.fetch("https://api.acme.example/news?since=" + (ctx.lastRun ?? 0), {
    headers: { Authorization: "Bearer " + (await ctx.storage.get("token")) },
  });
  if (!res.ok) throw new Error("server said " + res.status); // counts as a failed run
  const { count } = await res.json();
  if (count > 0) await ctx.notify({ title: "Acme", body: count + " new items", tag: "news" });
}
```

`ctx` contains:

| Member | Meaning |
| --- | --- |
| `storage` | `get`, `set`, `delete`, `keys`: the same store as `host.storage`, with the same limits (IndexedDB and OPFS are not reachable) |
| `notify({ title, body?, tag? })` | Same as `host.notify`; needs `notifications` granted and the system switch on; never shows a permission prompt; shares the 20-per-hour budget with the app (`E_RATE_LIMITED`) |
| `fetch(url, { method?, headers?, body? })` | HTTPS to the hosts of `network.connect` only (`E_PERMISSION_DENIED` otherwise). Redirects are followed up to 3 times and every hop must be allowed. Methods `GET`, `HEAD`, `POST`, `PUT`, `PATCH`, `DELETE`; body a string ≤ 256 KiB. Resolves with `{ ok, status, headers (lower-case names), text(), json() }`; response ≤ 5 MiB (`E_QUOTA_EXCEEDED`); a network failure rejects with `E_INTERNAL`. Non-2xx statuses resolve, they do not throw |
| `now` | Epoch ms when the run started |
| `lastRun` | Epoch ms of the previous attempt, `undefined` on the first |
| `taskId` | The manifest `id` |

`ctx.secrets` arrives with `host.secrets`; until then it does not exist. Host errors thrown inside a task carry `code` (`HostError`).

**When it runs.** Android repeats the task every `every` (minimum 15 minutes) and may delay runs, most of all in Doze and with battery savers: expect "about every 15 to 30 minutes", not exact times. With `requiresNetwork` it runs only when online. `at` (with `every` in days) delays the first run to that local time of day; the launcher does not follow clock changes until it next starts. The launcher checks on every run that the app is still installed, holds `background` and the task is enabled.

**Limits per run:** 30 s wall time, 32 MiB memory, 20 `fetch` calls, one task at a time on the phone. A script error, a timeout or a failed limit is a failed run; **5 failed runs in a row switch the task off** and show a notification; updating the app turns it on again. Types: `TaskContext` and `TaskFunction` in `@kipkit/sdk`. `host.has("background")` tells the app whether its tasks may run.

## Bridge protocol

Text JSON messages through the object injected by `addWebMessageListener` (Android) or `chrome.webview` (Windows). The SDK wraps it; apps never use it directly.

```json
// request (app → host)
{ "v": 1, "id": "c1f0…", "m": "schedule", "p": { "id": "workout", "at": 1765652400000, "title": "Workout" } }
// success
{ "v": 1, "id": "c1f0…", "ok": true, "r": { "exact": false } }
// error
{ "v": 1, "id": "c1f0…", "ok": false, "e": { "code": "E_PERMISSION_DENIED", "message": "notifications not granted" } }
// event (host → app)
{ "v": 1, "ev": "resume" }
```

Bootstrap: before the page runs, the host defines two globals for the app's origin only:

- `__kipkit`: the channel object from `addWebMessageListener` (`postMessage(string)`, `onmessage`).
- `__kipkitInit`: `{ apiVersion, runtime, app: { id, version, name }, capabilities: Capability[] }`, injected with a document-start script restricted to the same origin. `capabilities` already reflects support **and** current grants, so `host.has()` is synchronous.

The SDK uses the bridge when both exist and the browser polyfill otherwise. It ignores replies that are not well formed (wrong `v`, missing `id`, unknown error code) and replies to unknown ids.

Host rules:

- MUST check the sender origin on every message and drop anything else.
- MUST validate `p` against a per-method schema before acting.
- MUST reject messages over 1 MiB.
- MUST NOT trust anything in the request to decide permissions: permissions are read from the host's own app registry.

## Error codes

| Code | Meaning |
| --- | --- |
| `E_NOT_SUPPORTED` | The runtime lacks this capability |
| `E_PERMISSION_DENIED` | Permission not declared, not granted or revoked |
| `E_INVALID_ARGUMENT` | Parameters outside the schema or limits |
| `E_QUOTA_EXCEEDED` | Storage or item quota exceeded |
| `E_RATE_LIMITED` | Too many calls in a short time |
| `E_CANCELLED` | The user cancelled a picker or dialog |
| `E_INTERNAL` | Host error; the message MUST NOT leak internals |

## Versioning

`apiVersion` increases when methods or capabilities are added. Breaking changes need an ADR and a new SDK major version. The manifest declares `minHostApi`.
