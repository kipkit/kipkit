# Permissions

**Status:** Draft · **Version:** 1 · **Last updated:** 2026-12-12
**Depends on:** [`sdk-api.md`](sdk-api.md), [`../02-security.md`](../02-security.md)

## Model

- **Declared, not requested.** An app declares all its permissions in the manifest. There is no runtime escalation: what is not declared does not exist for the app.
- **Consent at install.** The review sheet shows each permission in plain language. The user accepts the whole set or cancels.
- **Revocable.** From each app's settings the user can revoke any permission. The matching API starts returning `E_PERMISSION_DENIED`; the app MUST keep working without it.
- **Re-consent.** An update that adds permissions or network domains is NOT applied until the user accepts them. Meanwhile the previous version keeps running.
- **Storage is always granted** with a quota (see `sdk-api.md`). It is not a permission.

## Catalog

| Permission | Grants | Review sheet text | Risk | Notes |
| --- | --- | --- | --- | --- |
| `notifications` | `host.notify`, `host.schedule`, `host.cancel` | "Send you notifications and reminders" | Low | On Android 13+ also needs the system `POST_NOTIFICATIONS` permission, which the launcher asks for once |
| `notifications.exact` | `host.schedule` tries exact times | "Remind you at an exact time" | Low | Requires `notifications`. On Android 14+ the launcher sends the user to the exact-alarm settings; if not granted, an inexact window is used |
| `background` | Run manifest `tasks` | "Run periodically in the background" | Medium | Time, memory and fetch limits per run, 5 failures in a row switch a task off (`sdk-api.md`); the install sheet shows it |
| `secrets` | `host.secrets` | "Store passwords or tokens encrypted on this device" | Medium | Encrypted with the OS secure store. Never synced |
| `files.read` | `host.files.open` (system picker) | "Open files you choose" | Medium | Only files picked by the user on each call |
| `files.write` | `host.files.save` (save dialog) | "Save files where you choose" | Medium | Always user-mediated |
| `clipboard.write` | `host.clipboard.write` | "Copy text to the clipboard" | Low | No clipboard read in v1 |
| `auth` | `host.auth.open` | "Sign you in to other services through your browser" | Medium | The login page opens in the system browser, never inside the app; the app only gets the address the browser returns to. See [`sdk-api.md`](sdk-api.md) → Sign-in |

## Network

Network is not in the list but a separate field, because its risk depends on **where** the app connects.

- **No connections by default.** Without `network.connect`, the app cannot `fetch`, use `XMLHttpRequest`, `WebSocket`, `EventSource` or load remote resources.
- **Patterns:** `api.example.com` (exact) or `*.example.com` (any subdomain, **not** the apex). No wildcards elsewhere. Optional port.
- **HTTPS and WSS only.** Cleartext HTTP is not allowed in v1.
- **Local network (`network.lan: true`):** allows hosts under `.local`, `.lan`, `.home.arpa` and `.ts.net` (Tailscale). No IP literals: CSP cannot express IP ranges. The sheet shows "Connect to devices on your local network" with a warning. HTTPS is still required.
- **Sheet text:** "Connect to: atlassian.net and its subdomains".
- **Enforcement:** see [`launcher-android.md`](launcher-android.md) → Network (CSP + request interception as a second barrier).

## Adding a permission

1. Row in the catalog with sheet text and risk.
2. Enum value in `schemas/manifest.schema.json`.
3. Threats and `SEC-*` tests in `02-security.md`.
4. API in `sdk-api.md` and `host.d.ts`.
5. Skill updated.
6. CHANGELOG `[format]` and `[sdk]`.
