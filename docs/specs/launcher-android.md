# Android launcher

**Status:** Draft · **Version:** 1.13 · **Last updated:** 2026-12-15
**Depends on:** all specs in `docs/specs/`, [`../02-security.md`](../02-security.md)

> **Review sheet** in other documents means the install review step: today it is the app's own full screen page in its *Install?* state ([App page](#app-page)), not a pop-up. Every security check that was tied to the sheet (fingerprint, registry, permissions and addresses shown before anything is downloaded) lives on that page.

> The launcher is a **regular Android app** (normal icon in the phone's app drawer). It does not replace the system home screen. "App grid" below means the grid of installed mini apps **inside** the launcher. See [ADR 0008](../adr/0008-regular-android-app-and-pc-as-registry.md).

## Stack

| Piece | Choice | Why |
| --- | --- | --- |
| Language and UI | Kotlin + Jetpack Compose | Native, no extra layers |
| `minSdk` / `targetSdk` | 26 / latest required by Play | 26 covers almost all devices and allows modern APIs |
| Web | System WebView + `androidx.webkit` | `WebViewAssetLoader`, `addWebMessageListener` |
| Database | Room (SQLite) | App state, permissions, KV, schedules |
| HTTP | OkHttp | Metadata and package downloads, task `fetch` |
| Crypto | Tink (Ed25519 verify, AES-GCM) + Android Keystore | Package signatures and secret encryption |
| Background | WorkManager + AlarmManager | Tasks and scheduled notifications |
| Task JS engine | QuickJS through `quickjs-kt` ([ADR 0016](../adr/0016-background-tasks-quickjs-and-workmanager.md)) | Small, ES2023, no DOM |
| QR | Embedded ZXing | No Google Play Services dependency (F-Droid compatible) |

If `WebViewFeature.WEB_MESSAGE_LISTENER` is not supported, the launcher MUST NOT run apps and MUST ask the user to update WebView.

## Gradle modules

| Module | Content | JVM-testable |
| --- | --- | --- |
| `:core-package` | ZIP and manifest validation, safe extraction, digest and signature | Yes (contract + `SEC-PKG-*`, `SEC-SIG-*`) |
| `:core-registry` | Reference parsing, registry client, metadata validation | Yes (contract + fake HTTP server) |
| `:storage` | Room, Keystore, KV, secrets | Partly (Robolectric only where it pays off) |
| `:runtime` | WebView, resource server, CSP, bridge, navigation | No: E2E |
| `:scheduler` | QuickJS task engine, task `fetch`, schedule maths (WorkManager lives in `:app`) | Yes (QuickJS JVM build) |
| `:app` | Compose UI: app grid, app page, store, installer, settings, developer mode | Pure parts only (permission text, share link, store filter, theme contrast) |

Rule-heavy logic (validation, signing, parsing, permissions, CSP generation) MUST live in modules without Android dependencies so it can be tested fast against the shared fixtures.

## Data

Main Room tables:

- `apps`: `id`, `label`, `name`, `version`, `entry`, `icon`, `registryBase`, `code`, `pinnedKey`, `installedAt`, `updatedAt`, `source` (`registry`/`file`), `autoUpdate`.
- `grants`: `appId`, `permission`, `granted`.
- `network_rules`: `appId`, `pattern`, `lan`. One row per declared host (`lan = false`); with `network.lan`, four rows `*.local`, `*.ts.net`, `*.lan`, `*.home.arpa` with `lan = true`.
- `kv`: `appId`, `key`, `value`, `bytes`.
- `secrets`: `appId`, `name`, `ciphertext`, `iv`.
- `schedules`: `appId`, `id`, `at`, `repeat`, `title`, `body`.
- `tasks`: `appId`, `taskId`, `script`, `every`, `at`, `requiresNetwork`, `lastRun`, `failures`, `enabled` (database version 3, automatic migration).
- `registries`: `base`, `name`, `isDefault`, `addedAt`.
- `pending_updates`: `appId`, `version`, `addedPermissions`, `path`.
- `library`: `appId`, `name`, `registryBase`, `code`, `removedAt` (database version 2, automatic migration from 1).

Files: `filesDir/apps/{label}/{version}/`. Extraction goes to `cacheDir/install-{uuid}/` and is moved with an atomic `rename` when complete.

Secrets: AES-256-GCM with a non-exportable Android Keystore key; `appId + "\n" + name` as AAD so a secret cannot be moved to another app.

## Per-app origin

- Label: `a` + the first 25 lowercase Base32 chars of SHA-256 of the app `id`.
- Origin: `https://{label}.kipkit.invalid`. The `.invalid` TLD is reserved (RFC 2606): it never collides with a real host or the local network, and `https` makes it a secure context.
- `WebViewAssetLoader` on that domain with a custom `PathHandler` serving from the app directory.

## Resource server

For each request to the app origin:

1. Normalise the path; reject `..`, odd encodings and any path under `_kipkit/` except `/_kipkit/files/{token}` (files picked through `host.files.open`).
2. If the file exists, serve it with its MIME type. If not and the path has no extension, serve `entry` (SPA fallback). Otherwise 404.
3. Add headers:
   - `Content-Security-Policy` generated from the manifest (below).
   - `X-Content-Type-Options: nosniff`
   - `Referrer-Policy: no-referrer`
   - `Cross-Origin-Opener-Policy: same-origin`

### CSP

```
default-src 'self';
script-src 'self' 'unsafe-inline' 'wasm-unsafe-eval';
style-src 'self' 'unsafe-inline';
img-src 'self' data: blob: {network sources};
font-src 'self' data:;
media-src 'self' blob: {network sources};
connect-src 'self' {network sources};
worker-src 'self' blob:;
frame-src 'none'; object-src 'none'; base-uri 'self'; form-action 'self'
```

`{network sources}` = for each `network.connect` pattern, `https://{pattern}` and `wss://{pattern}`; with `network.lan`, also `https://*.local https://*.ts.net https://*.lan https://*.home.arpa` and their `wss://` forms. No `eval` (`unsafe-eval` is never granted). The rationale for `'unsafe-inline'` is in [ADR 0006](../adr/0006-csp-allows-inline-forbids-eval.md).

## Network

- **Barrier 1 — CSP:** decides what the app may request (covers `fetch`, XHR, WebSocket, images, fonts).
- **Barrier 2 — interception:** `shouldInterceptRequest` blocks any request to a host that is neither the app origin nor allowed, in case a CSP bug lets it through.
- **Service workers:** blocked in v1 (the `ServiceWorkerClient` returns 404 for their scripts). The app already works offline because it is installed.
- **WebRTC removed:** a document-start script (`NetworkLockdown.kt`, injected with `addDocumentStartJavaScript` for every origin, so also `srcdoc`, `blob:` and sandboxed frames) deletes every `RTC*`/`webkitRTC*` constructor. CSP `connect-src` does not govern ICE: a page could send STUN packets (UDP) to any server (SEC-RT-28).
- **Speculative loading off:** `WebSettingsCompat.setSpeculativeLoadingStatus(DISABLED)` and, where supported, attribution reporting disabled, so prefetch and prerender open nothing on their own (SEC-RT-27). Resource hints (`prefetch`, `prerender`, `modulepreload`, `preload`, `manifest`, `icon`) and speculation rules are blocked by the two barriers.
- **Known limits:** `<link rel=preconnect>`/`dns-prefetch` and WebRTC in the initial window of a script-created frame cannot be stopped from the WebView API; see [`../02-security.md`](../02-security.md#network-egress-known-limits).
- **Navigation:** only within the origin. External `https` links ask for confirmation and open in the system browser. `intent:`, `javascript:`, `file:`, `content:` and similar are blocked.

## WebView settings

| Setting | Value |
| --- | --- |
| `javaScriptEnabled` | `true` |
| `domStorageEnabled` | `true` |
| `allowFileAccess`, `allowContentAccess` | `false` |
| `allowFileAccessFromFileURLs`, `allowUniversalAccessFromFileURLs` | `false` |
| `mixedContentMode` | `MIXED_CONTENT_NEVER_ALLOW` |
| `setGeolocationEnabled` | `false` |
| `safeBrowsingEnabled` | `true` |
| `setSupportMultipleWindows`, `javaScriptCanOpenWindowsAutomatically` | `false` |
| `mediaPlaybackRequiresUserGesture` | `true` |
| `WebView.setWebContentsDebuggingEnabled` | Developer mode only |
| `onPermissionRequest` (camera, microphone) | Deny in v1 |
| `onShowFileChooser` (`<input type=file>`) | Allow only with `files.read` |
| `onJsAlert`, `onJsConfirm`, `onJsPrompt` | Not handled in v1: the WebView default dismisses them, so `confirm()` and `prompt()` return `false` / `null`. Apps ask in their own UI (the sample apps use a "tap again to confirm" button) |
| `DownloadListener` | Route to `host.files.save` with `files.write`; otherwise ignore |

The bridge is registered with `WebViewCompat.addWebMessageListener(webView, "__kipkit", setOf(origin), listener)` **before** `loadUrl`. Never `addJavascriptInterface`. `__kipkitInit` (see [`sdk-api.md`](sdk-api.md) → Bridge protocol) is injected with `WebViewCompat.addDocumentStartJavaScript(webView, script, setOf(origin))`; if `WebViewFeature.DOCUMENT_START_SCRIPT` is missing, the launcher MUST NOT run apps, as with `WEB_MESSAGE_LISTENER`.

Each app runs in its own `androidx.webkit` profile (`kipkit-{label}`) when the device supports `MULTI_PROFILE` and `DELETE_BROWSING_DATA`. This is required, not an optimisation: on WebView 13x+ `WebStorage.deleteOrigin` does not remove `localStorage` (found by SEC-STO-03). Cookies are disabled for every app (`*.kipkit.invalid` would otherwise let apps share cookies through the parent domain).

- **Clear data:** `WebStorageCompat.deleteBrowsingData` on the app's profile (web storage, IndexedDB, caches, cookies), plus its rows in `kv`, `secrets` and `schedules`. The package stays installed. Without profile support the launcher falls back to `WebStorage.deleteAllData()`, which also wipes the other apps' web data, and says so.
- **Uninstall:** clear data, then delete the app's rows and `filesDir/apps/{label}/`.

## Installation

States: `resolving → reviewing → downloading → verifying → installing → installed`, or `failed(code)` from any state.

| State | UI |
| --- | --- |
| `resolving` | Full screen skeleton of the app page ("Looking it up…"), back cancels the lookup |
| `reviewing` | The app's page in its confirmation state: **"Install {name}?"** (or *Update {name} to {version}?*), then what it does, *What it can do* (one plain line with an icon per permission), *Connects to* (the exact `network.connect` patterns, or "Doesn't connect to the internet", then "Kipkit blocks any other address."), where it comes from (registry host, author key fingerprint, "Installed inside Kipkit, not as an Android app."). Bottom bar *Not now* / *Install*. Back also cancels. A link to an app that is already installed (same or older version) opens that app's page instead |
| `downloading` / `verifying` / `installing` | The same page with its bar replaced by "Installing…". A linear progress bar appears **only if** this takes longer than 300 ms (installs normally finish in a blink); *Cancel* shows while downloading |
| `installed` | The page closes and Home shows the new tile with a short "installed" moment (≤ 360 ms: the tile settles from 78 % to 100 % while a yellow check badge fades) and a snackbar *{name} is ready · Open* |
| `failed` | Plain-language dialog + expandable technical code |

With the system *remove animations* setting the tile simply appears, with no scale or badge. An update that needed consent is installed from the same page; the tile of an updated app has no moment.

Rules the implementation fixes:

- **Cancel:** *Cancel* on the page stops the download. Cancel is honoured during download and verification; placing files is not cancellable and completes or rolls back. Either way nothing is left behind.
- The package's signing key MUST equal the key in the registry metadata, because the sheet showed that fingerprint (`E_METADATA_MISMATCH`).
- TOFU pinning, downgrade and rotation follow [`signing.md`](signing.md) → Verification.
- Disk or database failures while installing fail with `E_INSTALL_FAILED` and leave nothing behind (SEC-PKG-13). Updates write the new version directory, then the database, then delete the old directory; any failure rolls back.
- At startup the launcher removes `cacheDir/install-*` and app directories with no database row before accepting installs.
- **Updates** ([`registry-protocol.md`](registry-protocol.md#updates)): the check runs when the home screen starts and when an app window opens. An update with nothing new to consent to installs silently, with no page and no tile moment. If a window of the app is open, its old version directory stays until the next startup sweep, so the open page keeps working and the next open runs the new version. An update that needs consent shows a dot on the tile and an *Update to {version}* item in its menu, which resolves the code again and opens the app page in its *Update?* state; nothing is downloaded before consent.
- **Known limits (v1):** no daily background check yet (it comes with background tasks); the `autoUpdate` column is not read, so every registry app updates (the per-app switch comes with the app settings screen); `pending_updates` is unused because consent re-downloads.
- `allowBackup="false"`: the database and the files could otherwise be restored out of sync. Cleartext is allowed only to `127.0.0.1` (network security config) and only in developer mode.

Inputs: the *Add with a code* sheet, QR scanner, `kipkit://install` links, install links of the public registries ([Links](#links)), text shared to the launcher (`ACTION_SEND`), and opening `.kip` files through the system picker.

## Notifications and tasks

- One `NotificationChannel` per app (id `app:{appId}`, named after the app): the user can mute an app from system settings. Deleted on uninstall.
- **Notification content:** the app's `title` and `body` as plain text; the launcher's monochrome small icon, the app's icon as large icon and the **app name as sub-text**, so a notification cannot pass itself off as another app (anti-phishing). Tapping opens the app in the launcher (immutable `PendingIntent` to `MiniAppActivity`), which emits `resume`. `notify` with a `tag` replaces the previous notification with the same tag; a scheduled notification replaces the previous one with the same schedule `id`.
- **Android permission:** on Android 13+ `POST_NOTIFICATIONS` is asked once, right after installing an app that declares `notifications`, and again from a running app's first `notify`/`schedule` call if it was never asked. While the OS permission is off, `notify` and `schedule` reject with `E_PERMISSION_DENIED` ("notifications are off for Kipkit in Android settings") and `__kipkitInit` omits `notify`/`schedule`.
- **`host.schedule`:** `at` without an offset is local time in the device's zone when called; with an offset or as epoch ms it is that instant. A one-off `at` more than 60 s in the past or more than 366 days ahead → `E_INVALID_ARGUMENT`; a repeating `at` in the past moves to its next occurrence. Repeats keep the local wall-clock time across DST (`daily`: +1 day, `weekly`: +7 days in the device zone).
- **Alarms:** `AlarmManager.setAndAllowWhileIdle` (inexact, still fires in Doze; Android may delay it by several minutes) by default. `setExactAndAllowWhileIdle` only when the app holds `notifications.exact` **and** `AlarmManager.canScheduleExactAlarms()` is true; the result reports `exact`. Rows live in `schedules`; alarms are re-registered on `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED` and at launcher start.
- **When an alarm fires** the launcher re-checks that the app is installed, still holds `notifications`, and the row still exists; otherwise nothing is shown. Repeats are rescheduled; one-off rows are deleted. A schedule missed while the phone was off fires once at re-registration if it is less than 24 h late, otherwise it is skipped (repeats move on to the next occurrence).
- **Known limits (v1):** `schedules.at` stores the next occurrence, so a repeat whose local time falls in a DST gap moves to the first valid time and stays there; a time-zone or manual clock change re-registers alarms only at the next boot, update or launcher start; tapping a notification of an app that is already open opens a second window; Android 14+ users are not yet sent to the exact-alarm settings.
- **Quotas:** 64 schedules per app (replacing an existing `id` does not count; `E_QUOTA_EXCEEDED`, SEC-STO-02); `notify` 20 per rolling hour per app (`E_RATE_LIMITED`, SEC-BG-04), counted in memory per launcher process.
- **Clear data** and **uninstall** cancel the app's alarms and remove its shown notifications; uninstall also deletes its channel. Revoking `notifications` cancels its alarms (rows kept, so re-granting restores them).

## Background tasks

Normative behaviour of the scripts is in [`sdk-api.md`](sdk-api.md#background-tasks); this is how the launcher does it ([ADR 0016](../adr/0016-background-tasks-quickjs-and-workmanager.md)).

- **Rows:** `tasks` (database version 3, automatic migration) holds each manifest task with `lastRun`, `failures` and `enabled`. An install or update rewrites the app's rows (an update turns a disabled task on again). Rows go with the app.
- **Scheduling:** `TaskScheduling` keeps WorkManager in step with the rows: one unique `PeriodicWorkRequest` per enabled task of an app that holds `background` (`every`, at least 15 minutes; `at` = first run delayed to that time of day, then every `every` days), with a network constraint when `requiresNetwork`. Work whose plan did not change is left alone, so its timing survives launcher restarts; work of removed or disabled tasks is cancelled. It runs after an install or update and at launcher start.
- **A run** (`TaskWorker` → `BackgroundTasks`, one at a time): re-reads the row, the app and its grants; stops and cancels if the app is gone, lacks `background` or the task is off. Reads the script from the app directory (inside it, at most 512 KiB), runs it in a fresh QuickJS context with `ctx`, then records the attempt: success resets `failures`; the 5th failure in a row sets `enabled = false`, shows *Background task stopped* (a notification from the launcher, with the app name as sub-text) and cancels the work. The worker always reports success to WorkManager; failures are counted here, not by WorkManager's retry.
- **`ctx.storage` and `ctx.notify`** go through `TaskHostCalls` in `:runtime`, the same parsers, limits, quota and rate limit as the window's bridge, with `background` required on every call and no permission prompt. **`ctx.fetch`** is OkHttp with the app's `network_rules` (declared hosts plus the local suffixes with `network.lan`), HTTPS only, no cookies, redirects followed by hand and checked at every hop, 15 s per call, 5 MiB per response, 20 calls per run.
- **Limits:** 30 s wall time (the engine's interrupt plus a 2 s backstop for scripts waiting on the host) and 32 MiB of JavaScript memory.
- **Uninstall** cancels the app's work (`SEC-BG-06`); clear data keeps tasks registered (it empties what the tasks stored). Revoking `background` makes the next run cancel the work (`TaskScheduling.sync` also does it at once, once the per-app settings screen exists).
- **Known limits (v1):** no `ctx.secrets`; Doze and battery savers delay runs; a daily `at` drifts by up to an hour across clock changes until the launcher restarts; no per-app switch for tasks yet; the daily background update check of apps ([registry protocol](registry-protocol.md#updates)) is not implemented.

## First run

The first time the launcher opens (the `onboarding_seen` preference is not set), it shows a full-screen introduction instead of the empty home screen, in plain words, in the phone's language: what Kipkit is (small apps, offline, only the access you allow), how to add an app (a code, a link or a QR code, with *Enter a code* and *Scan QR*), and the **sample apps**: the catalog of the default registry ([registry protocol](registry-protocol.md#appsjson-catalog)), each with *Install* (the app page asks "Install?" as usual) or *Open* when it is already installed. Release builds point at the public registry, so the samples are the ones on https://apps.kipkit.dev; with no default registry the screen says so, and a failed load offers *Try again*. *Get started*, the back button, scanning a QR code or finishing any install sets the preference, so it shows once. *Show the introduction* in Settings opens it again. Launchers updated from an earlier version show it once too.

## Developer mode

Enabled from settings, with a warning. It allows:

- `http://127.0.0.1:{port}` registries (for `adb reverse` + `kipkit serve`).
- WebView remote debugging (`chrome://inspect`).
- Console and SDK call viewer per app.
- Reload button and fast reinstall from `kipkit dev --device`.

## Running app window

- Edge-to-edge window; the WebView is padded by the system bar, display cutout and keyboard insets, so web content never draws under the bars.
- The area behind the bars takes the app's colour: `<meta name="theme-color">`, else the computed background of `body`, then `html`, else the system theme colour (`#121212` dark, `#FFFFFF` light), which is also used before the page loads. Only `#rgb`, `#rrggbb`, `rgb()` and `rgba()` are parsed (page input is untrusted); bar icons follow the colour's luminance.
- Clearing data or uninstalling an app first closes its open windows (`MiniAppActivity.close`), so the wipe never races a live WebView.

## Sign-in

Implements `host.auth.open` ([`sdk-api.md`](sdk-api.md) → Sign-in, [ADR 0011](../adr/0011-generic-browser-sign-in.md)).

- Opens the URL with Custom Tabs (`androidx.browser`) when a browser supports them, otherwise `ACTION_VIEW` to the default browser. Never in a WebView. Before opening, the host checks the scheme is `https`, there is no user info, and the length limits.
- One session at a time in the whole launcher, owned by the calling app; it ends on callback, timeout, the user returning without a callback (after a short grace period, so a callback that arrives with the resume still wins), or the app being closed, cleared or uninstalled.
- **Loopback:** a server bound to `127.0.0.1` only, on a random free port, alive only during the session. It accepts exactly one `GET /` with its query (request line and headers ≤ 8 KiB, rebuilt callback URL ≤ 8 KiB); other paths get 404 and malformed or oversized requests 400, **without** ending the wait (a stray request cannot kill the sign-in). For the valid callback it replies with a static page that offers to return to the app (link to `dev.kipkit.launcher:/auth/return`), then closes. The host brings the app back to the front when it can.
- **Scheme:** an exported activity with the `dev.kipkit.launcher` scheme accepts `/auth/callback` (delivered to the pending session; ignored with no session or over 8 KiB, so the session runs to its timeout) and `/auth/return` (only brings the app to the front). It holds no UI and finishes at once.
- The host never logs callback URLs (they carry codes).

## Home-screen shortcuts

*Add to home screen* (per-app menu, and after a first install) pins a shortcut with `ShortcutManagerCompat.requestPinShortcut`, id `app:{appId}`, using the app's icon as an adaptive icon. It is hidden when the home launcher cannot pin. The shortcut opens a non-exported trampoline activity that checks the app is still installed and opens it **inside the launcher** (never as a separate Android app or PWA); otherwise it shows "This app is no longer installed". Uninstall disables the shortcut.

## Library ("Find apps")

*Find apps* (home bottom bar) is a small store over the registry catalogs. It says "apps", never "registry".

- **Search** by name or description (every word must match), **filters** *All* / *Not installed* / *Installed*, and a **sort** menu (A to Z, Z to A). The registry metadata has no category and no publication date in the catalog, so there are no categories and no "newest" ordering; nothing is invented.
- **New for you:** a horizontal row of up to 6 apps the user does not have yet (registry order), shown only on the unfiltered list and only when the catalog has at least 5 apps.
- **All apps:** one row per app (icon, name, one-line description, *Install* or *Open*); apps listed by several registries show once, with the source host shown when more than one registry loaded. Tapping a not-installed app (anywhere on the row or card) resolves its link and opens its app page in the *Install?* state; tapping an installed app opens its page.
- **Installed before:** apps removed from this phone that came from a registry keep their name, registry, code and a copy of the icon in `library` (icon in `filesDir/library/{appId}`); nothing the app stored survives (SEC-STO-03). *Install* opens the app page as the link `{registryBase}/i/{code}` would; *Forget* deletes the row and icon. Installing the app again by any route removes it from the library. Apps installed from a `.kip` file are not kept: there is nowhere to install them from.
- **Sources:** the default registry first, then each registry an installed or removed app came from, using the same transport rules as installing (https, or `http://127.0.0.1` in developer mode). A registry without a catalog says its apps come with a code, a link or a QR code; a failed load says so with *Try again*; an invalid or oversized catalog is not shown (SEC-REG-09).
- **Default registry of release builds:** the build setting `kipkit.defaultRegistry` (Gradle property, `BuildConfig.DEFAULT_REGISTRY`) names a registry that the launcher saves as the default registry **once**, the first time it runs with none saved (release builds set `https://apps.kipkit.dev`, the public registry; debug builds leave it empty and have no default). After that the user's choice wins: a registry saved in Settings replaces it and clearing it stays cleared. Bare codes and the first source of the Library use the default registry. In Settings it is called *Where to find apps*.

The catalog is for browsing only: every install still reads `apps/{code}.json` and goes through the app page's *Install?* state.

## App page

Every app has its own full screen page, installed or not. It is built from one model (`AppPageModel`): from the registry metadata when the app is not installed (or an update is offered), and from what the phone stored for an installed app, enriched best-effort with the registry's description, author and size (a failed lookup just leaves those lines out).

- **Header:** icon, name, "by {author}", version and size.
- **What it does:** the manifest `description`, when there is one.
- **What it can do:** one line per declared permission, in plain words with an icon ([`permissions.md`](permissions.md#catalog) lists the texts); unknown permissions show their own name so nothing is hidden; none shows "It needs nothing special."
- **Connects to:** the exact `network.connect` patterns as declared (wildcards get "Any subdomain of {domain}"), "Devices on your home network" with `network.lan`, or "Doesn't connect to the internet"; always followed by "Kipkit blocks any other address." (or "…every address."). For an installed app the list is what the phone stored (`network_rules`), so it is what is enforced.
- **Where it comes from:** before installing (and when an update is offered) the registry host, the author key fingerprint (small print, labelled *Author key*) and that it runs inside Kipkit stay on the page: the author and the fingerprint must be seen before anything is installed ([`../02-security.md`](../02-security.md)). Once the app is installed they fold into a small *Details* section, collapsed by default.
- **Buttons (bottom bar):** not installed: *Not now* / *Install* (*Update*); installed: *Open* and *Share*. Installed apps also list *Add to home screen* (when the home launcher can pin), *Clear saved data* and *Uninstall* (both ask first; uninstall returns to the previous screen).
- **Share:** `Intent.ACTION_SEND`, `text/plain`, `Intent.createChooser`, text = app name plus the install link `https://{registry host}/i/{CODE}` (the share icon of the top bar in the *Install?* state, the *Share* button for installed apps, *Share* in the tile menu). Hidden when there is no public link: apps installed from a file, `http` registries and loopback hosts.
- **Reached from:** Find apps (installed apps), the Home tile menu (*About this app*), install links, codes and QR codes.
- Per-permission revocation does not exist yet; it arrives with [per-app settings](#per-app-settings) and will live on this page.

## Home

A wordmark and a *Settings* gear on top, the grid of apps (tap to open, press and hold for the menu: *Open*, *About this app*, *Share*, *Update to…*, *Add to home screen*, *Clear saved data*, *Uninstall*), a hint line under the grid, and a bottom bar with *Find apps* and *Add with a code* (a bottom sheet with a code or link field, *Paste*, *Scan QR*). With no apps the screen shows the tile mark and "Your apps will be here". Launcher updates appear as a card on top.

## Look and feel

- **Brand colours, no dynamic colour.** Tokens live in `ui/Theme.kt` (`KipkitColors`, `Space`, `Corners`, a type scale in `sp`). Light mode has a **white** background, cards in the brand paper tint, text in the brand ink (`#10154A`) and muted (`#474C78`), primary brand blue `#2E3CFF`. Dark mode uses a blue-grey between slate and midnight (`#121A2C`, surfaces `#1A2339` and `#243050`), light text `#EEF0FF`, muted `#A7AEDA` and the blue lightened to `#8D98FF` (dark text on it). The yellow `#FFC93C` is a spark, never text: the "Install?" marker, the installed badge and the tile mark.
- **Contrast:** every text pair of both palettes is checked for WCAG AA (4.5:1) in `ThemeContrastTest`.
- **Mode:** follows the phone; *Settings → Look* offers *Same as the phone* / *Light* / *Dark* (stored in `kipkit_ui` preferences). System bar icons follow the mode.
- **Touch and text:** every tap target is at least 48 dp; text is in `sp` and screens scroll, so large font sizes work (checked at 1.5×).
- **Language:** the launcher follows the phone's language, in six languages ([Languages](#languages)); the texts are plain short sentences without technical words.
- **QR scanner:** the camera fills the screen, dimmed around a square frame with yellow corners; the title and a close button sit on top and a hint at the bottom. Without the camera permission it is a normal page (tile mark, a sentence, *Allow camera*).
- **The one flourish:** the tile mark (a block of tiles with one pulled out and a yellow spark), as in the app icon.

## Languages

- **Supported:** English (default), Spanish (Spain, informal *tú*), Portuguese (neutral between Portugal and Brazil), French (*vous*), German (*du*) and Italian (*tu*): the languages of the website. The launcher follows the phone. On Android 13+ Kipkit also appears in the system's *App languages* list (`res/xml/locales_config.xml`, `android:localeConfig`) and *Settings → Language* opens that screen (`Settings.ACTION_APP_LOCALE_SETTINGS`); below Android 13 the row is hidden and the phone's language applies. Any other language falls back to English.
- **Where the texts are:** every user-facing sentence is a string resource (`res/values/strings.xml`, translations in `values-es`, `-pt`, `-fr`, `-de`, `-it`). Sentences are whole, with `%1$s` placeholders and never built by concatenation; counts use `plurals`. Code without a `Context` (the view model, install checks, catalogs) returns a `UiText` (`Res`, `Plural` or `Raw`) and the screen resolves it, so logic is tested on resource ids and arguments and a language change shows at once. Text built outside the UI (the *Background task stopped* notice) goes through `Context.getString` when it is shown.
- **Not translated:** the brand name, text that comes from an app or a registry (names, descriptions, catalog entries, an app's own notifications), technical details (`E_*` codes, hosts, author key fingerprints) and the system's own dialogs.
- **Meaning is normative:** the permission lines ([`permissions.md`](permissions.md#catalog)), "Kipkit blocks any other address.", the install question and its detail, the failure for an update signed by another author (`E_KEY_MISMATCH`) and the confirmations that delete data must say the same in every language: a translation never softens or drops a warning. Every language has the same keys: `lintDebug` fails on `MissingTranslation` and `ExtraTranslation`.

## Links

- `kipkit://install?...` keeps working.
- **App Links:** `https://apps.kipkit.dev/i/{CODE}` and `https://beta.kipkit.dev/i/{CODE}` (`autoVerify="true"`, `https`, `pathPrefix="/i/"`) open Kipkit directly when it is installed. Verification needs `/.well-known/assetlinks.json` on both hosts with package `dev.kipkit.launcher` and the **release** signing certificate's SHA-256 (served as `application/json` by each registry's `_headers`). Debug builds use another key and are not verified: test them with `adb shell pm set-app-links-user-selection --user 0 --package dev.kipkit.launcher true apps.kipkit.dev` or `adb shell am start -n dev.kipkit.launcher/.MainActivity -a android.intent.action.VIEW -d <link>`. Rotating the release key means updating both `assetlinks.json` files first.
- A link opens the app page whatever screen is open (also when Kipkit is already running). A link to a registry the user has not used before behaves as a link to any registry: the page shows the host it comes from, and installing records the registry. Other registries' links still open the browser (their install page offers the `kipkit://` link).

## Per-app settings

Permissions (grant/revoke), notifications (link to the channel), storage (usage and clear data), automatic updates, info (registry, code, author fingerprint, version), uninstall.

## Launcher updates

The launcher updates itself from a release feed ([ADR 0013](../adr/0013-launcher-self-update-with-channels.md), channels per [ADR 0015](../adr/0015-stable-and-beta-from-github-pre-release-flag.md)). This is separate from mini app updates ([Installation](#installation)).

- **Feed:** `GET https://api.github.com/repos/{repo}/releases?per_page=30`, where `{repo}` is the build setting `kipkit.updateRepo` (Gradle property, release builds only). Empty `{repo}` → the updater is off and shows nothing. The response is capped at 1 MiB; drafts are skipped.
- **Release shape:** tag `v{x.y.z}` (no pre-release label); a `prerelease` boolean; exactly one asset whose name ends in `.apk`, named `kipkit.apk`, at most 200 MiB, with a `digest` of the form `sha256:{hex}`. Anything else is skipped.
- **Channels:** `prerelease: true` → `beta`, `false` → `stable`. A beta launcher takes the highest newer release of either; a stable one never takes a pre-release. The channel is a launcher setting, stable by default (an unknown stored value such as an old `alpha` reads as stable). **Settings** shows the version, a Stable/Beta choice and *Check for updates* (ignores the interval and reports: up to date, ready, or why it failed). Switching channel deletes a downloaded update and checks at once; an installed beta stays until a newer stable release exists.
- **After an update:** the first start with a newer `versionName` than the last run shows *Kipkit was updated to {version}* on the home screen until dismissed.
- **When:** when the home screen starts, at most every 6 hours, and only when no update is already downloaded.
- **Download:** https only, every redirect included; at most the asset's declared size; SHA-256 must equal the `digest`. The file goes to `cacheDir/launcher-update/` and is deleted on any failure.
- **Checks before install:** the APK's package name is `dev.kipkit.launcher`, its `versionName` equals the tag version, its `versionCode` is higher than the installed one, and its signing certificates equal the installed app's when Android exposes them for an APK file (Android rejects another key at install time in any case). Otherwise the file is deleted and the release is skipped until the next check.
- **Install:** the home screen shows *Kipkit {version} is ready · Install*. Tapping it writes the APK into a `PackageInstaller` session and commits; Android shows its confirmation (the first time it also asks to allow Kipkit to install apps). On Android 12+, when Kipkit is its own installer of record, the session asks for no user action and is also committed when the user leaves the home screen with no app window (even a background one) open; if Android still wants confirmation there, the session is abandoned and the banner stays.
- **Deleting the file:** a failed install deletes the APK and shows *Kipkit was not updated: {reason}*; a cancelled one keeps it and the banner. After a successful install Android restarts the launcher, and the new version deletes the file at startup, together with partial downloads and any APK that is not newer or fails the checks.
- **Signing:** release builds are signed with the release key (outside the repository, password in the OS keychain); see `pnpm android-release`.

## Google Play compliance

- Only JS/HTML/CSS/WASM inside WebView; never downloaded native code.
- Origin-scoped bridge and sensitive features behind visible consent.
- The sheet and animation make clear the app is installed **inside** the launcher, not as an Android app.
- Privacy policy: in static mode the launcher sends no data to our servers.
- A Play build MUST set `kipkit.updateRepo` empty: Play forbids apps that update themselves.
