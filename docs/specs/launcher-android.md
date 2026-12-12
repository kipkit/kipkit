# Android launcher

**Status:** Draft · **Version:** 1.1 · **Last updated:** 2026-12-12
**Depends on:** all specs in `docs/specs/`, [`../02-security.md`](../02-security.md)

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
| Task JS engine | QuickJS (Android wrapper; final pick via ADR in phase 2) | Small, ES2023, no DOM |
| QR | Embedded ZXing | No Google Play Services dependency (F-Droid compatible) |

If `WebViewFeature.WEB_MESSAGE_LISTENER` is not supported, the launcher MUST NOT run apps and MUST ask the user to update WebView.

## Gradle modules

| Module | Content | JVM-testable |
| --- | --- | --- |
| `:core-package` | ZIP and manifest validation, safe extraction, digest and signature | Yes (contract + `SEC-PKG-*`, `SEC-SIG-*`) |
| `:core-registry` | Reference parsing, registry client, metadata validation | Yes (contract + fake HTTP server) |
| `:storage` | Room, Keystore, KV, secrets | Partly (Robolectric only where it pays off) |
| `:runtime` | WebView, resource server, CSP, bridge, navigation | No: E2E |
| `:scheduler` | Notifications, WorkManager, QuickJS | Partly |
| `:app` | Compose UI: app grid, installer, settings, developer mode | No: E2E |

Rule-heavy logic (validation, signing, parsing, permissions, CSP generation) MUST live in modules without Android dependencies so it can be tested fast against the shared fixtures.

## Data

Main Room tables:

- `apps`: `id`, `label`, `name`, `version`, `entry`, `icon`, `registryBase`, `code`, `pinnedKey`, `installedAt`, `updatedAt`, `source` (`registry`/`file`), `autoUpdate`.
- `grants`: `appId`, `permission`, `granted`.
- `network_rules`: `appId`, `pattern`, `lan`. One row per declared host (`lan = false`); with `network.lan`, four rows `*.local`, `*.ts.net`, `*.lan`, `*.home.arpa` with `lan = true`.
- `kv`: `appId`, `key`, `value`, `bytes`.
- `secrets`: `appId`, `name`, `ciphertext`, `iv`.
- `schedules`: `appId`, `id`, `at`, `repeat`, `title`, `body`.
- `tasks`: `appId`, `taskId`, `every`, `at`, `lastRun`, `failures`, `enabled`.
- `registries`: `base`, `name`, `isDefault`, `addedAt`.
- `pending_updates`: `appId`, `version`, `addedPermissions`, `path`.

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
| `DownloadListener` | Route to `host.files.save` with `files.write`; otherwise ignore |

The bridge is registered with `WebViewCompat.addWebMessageListener(webView, "__kipkit", setOf(origin), listener)` **before** `loadUrl`. Never `addJavascriptInterface`. `__kipkitInit` (see [`sdk-api.md`](sdk-api.md) → Bridge protocol) is injected with `WebViewCompat.addDocumentStartJavaScript(webView, script, setOf(origin))`; if `WebViewFeature.DOCUMENT_START_SCRIPT` is missing, the launcher MUST NOT run apps, as with `WEB_MESSAGE_LISTENER`.

Each app runs in its own `androidx.webkit` profile (`kipkit-{label}`) when the device supports `MULTI_PROFILE` and `DELETE_BROWSING_DATA`. This is required, not an optimisation: on WebView 13x+ `WebStorage.deleteOrigin` does not remove `localStorage` (found by SEC-STO-03). Cookies are disabled for every app (`*.kipkit.invalid` would otherwise let apps share cookies through the parent domain).

- **Clear data:** `WebStorageCompat.deleteBrowsingData` on the app's profile (web storage, IndexedDB, caches, cookies), plus its rows in `kv`, `secrets` and `schedules`. The package stays installed. Without profile support the launcher falls back to `WebStorage.deleteAllData()`, which also wipes the other apps' web data, and says so.
- **Uninstall:** clear data, then delete the app's rows and `filesDir/apps/{label}/`.

## Installation

States: `resolving → reviewing → downloading → verifying → installing → installed`, or `failed(code)` from any state.

| State | UI |
| --- | --- |
| `resolving` | Card with a loading skeleton |
| `reviewing` | Sheet: icon, name, author and fingerprint, source registry, version, size, permissions and network in plain language. *Install* / *Cancel* |
| `downloading` | The icon appears in the app grid with a progress ring that fills |
| `verifying` / `installing` | Short indeterminate ring |
| `installed` | The icon settles with a scale animation and becomes active |
| `failed` | Plain-language message + expandable technical code |

Rules the implementation fixes:

- The package's signing key MUST equal the key in the registry metadata, because the sheet showed that fingerprint (`E_METADATA_MISMATCH`).
- TOFU pinning, downgrade and rotation follow [`signing.md`](signing.md) → Verification.
- Disk or database failures while installing fail with `E_INSTALL_FAILED` and leave nothing behind (SEC-PKG-13). Updates write the new version directory, then the database, then delete the old directory; any failure rolls back.
- At startup the launcher removes `cacheDir/install-*` and app directories with no database row before accepting installs.
- `allowBackup="false"`: the database and the files could otherwise be restored out of sync. Cleartext is allowed only to `127.0.0.1` (network security config) and only in developer mode.

Inputs: paste field in the app grid, QR scanner, `kipkit://install` links, App Links on the production domain (phase 3), text shared to the launcher (`ACTION_SEND`), and opening `.kip` files through the system picker.

## Notifications and tasks

- One `NotificationChannel` per app: the user can mute an app from system settings.
- `host.schedule`: `AlarmManager.setWindow` (inexact) by default; `setExactAndAllowWhileIdle` only when `notifications.exact` is granted by the OS. Persisted in `schedules` and re-registered on `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED`. Repeats are rescheduled when they fire.
- Tasks: one `PeriodicWorkRequest` per task (minimum 15 min). With daily `at`: `OneTimeWorkRequest` with a computed delay, re-enqueued after each run. Network constraint if `requiresNetwork`.
- Execution: fresh QuickJS context per run, `ctx` API from `sdk-api.md`, `fetch` implemented with OkHttp applying the same network rules (HTTPS only, allowed hosts, 5 MiB, 15 s).

## Developer mode

Enabled from settings, with a warning. It allows:

- `http://127.0.0.1:{port}` registries (for `adb reverse` + `kipkit serve`).
- WebView remote debugging (`chrome://inspect`).
- Console and SDK call viewer per app.
- Reload button and fast reinstall from `kipkit dev --device`.

## Per-app settings

Permissions (grant/revoke), notifications (link to the channel), storage (usage and clear data), automatic updates, info (registry, code, author fingerprint, version), uninstall.

## Google Play compliance

- Only JS/HTML/CSS/WASM inside WebView; never downloaded native code.
- Origin-scoped bridge and sensitive features behind visible consent.
- The sheet and animation make clear the app is installed **inside** the launcher, not as an Android app.
- Privacy policy: in static mode the launcher sends no data to our servers.
