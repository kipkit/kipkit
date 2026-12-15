# Registry protocol

**Status:** Draft · **Protocol:** 1 · **Version:** 1.5 · **Last updated:** 2026-12-15
**Depends on:** [`package-format.md`](package-format.md), [`signing.md`](signing.md) · **Schemas:** [`../schemas/registry-app.schema.json`](../schemas/registry-app.schema.json), [`../schemas/registry-catalog.schema.json`](../schemas/registry-catalog.schema.json)

## Summary

A registry is a set of **static files** under an HTTPS base URL. Anything can serve it: a VPS, GitHub Pages, a NAS, `kipkit serve` on a PC or, in the future, the hosted backend. Reading public apps never requires authentication. Writing (publishing) in static mode means copying files; in hosted mode it is an authenticated API (see [`backend.md`](backend.md)).

## Base URL

`{base}` is an `https://` URL with an optional path and no trailing slash: `https://apps.salex.dev`, `https://nas.my-tailnet.ts.net/kipkit`.

## Resources

| Resource | Type | Content |
| --- | --- | --- |
| `{base}/kipkit-registry.json` | JSON ≤ 16 KiB | Registry description |
| `{base}/apps.json` | JSON ≤ 256 KiB, optional | Catalog: the apps the registry lists for browsing (`registry-catalog` schema) |
| `{base}/apps/{code}.json` | JSON ≤ 64 KiB | Metadata of the **latest** version of the app (`registry-app` schema) |
| `{base}/apps/{code}/icon.png` | PNG ≤ 512 KiB | Icon for the review sheet |
| `{base}/packages/{id}/{version}.kip` | ZIP ≤ 50 MiB | The package |
| `{base}/i/{code}` (and `{base}/i/{code}/index.html`) | HTML | Human install page |
| `{base}/web/{id}/` | Static, optional | Web version of the app (with polyfill) |

### `kipkit-registry.json`

```json
{
  "protocol": 1,
  "name": "Salex's registry",
  "mode": "static",
  "contact": "https://salex.dev"
}
```

`mode`: `static` or `hosted`. Hosted adds `"api": "https://…/api/v1"` (future).

### `apps/{code}.json`

See the schema for fields. It includes a **copy of the manifest**, the size, the SHA-256 of the `.kip` file, the signature and the package URL. The manifest copy lets the launcher show the review sheet (name, permissions, network) without downloading the package.

### `apps.json` (catalog)

```json
{
  "protocol": 1,
  "apps": [
    { "code": "WA9TH8", "id": "dev.salex.tiempo", "name": "Tiempo", "version": "0.1.0", "description": "El tiempo de hoy", "iconUrl": "apps/WA9TH8/icon.png" }
  ]
}
```

- Lists every app whose `apps/{code}.json` does not say `"listed": false`, sorted by name. An unlisted app still installs by code, link or QR: listing only controls browsing, it is not access control.
- The publisher rewrites it after every publish; `kipkit serve` also rewrites it when it starts, so older registries get one. A registry without it simply has no catalog.
- It is a convenience for browsing only: installing still reads `apps/{code}.json` and shows the review sheet. Clients MUST validate it against the schema and ignore it when invalid.

## Codes

- 6 random characters from Crockford Base32 (`0-9 A-Z` without `I L O U`).
- Case-insensitive. Displayed as `K7Q-2XM`; the hyphen is ignored when parsing. `I`, `L`, `O` and `U` are rejected, not mapped to digits.
- A code identifies an **app** within a registry, not a version: it is stable across versions.
- Assigned by the publisher (CLI in static mode, server in hosted mode) and MUST be unique within the registry.

## References accepted by the launcher

| Input | Interpretation |
| --- | --- |
| `https://apps.salex.dev/i/K7Q2XM` | Registry `https://apps.salex.dev`, code `K7Q2XM` |
| `kipkit://install?r=https%3A%2F%2Fapps.salex.dev&c=K7Q2XM` | Same (deep link) |
| `K7Q2XM@apps.salex.dev` or `K7Q-2XM@nas.tailnet.ts.net/kipkit` | Registry `https://{host}{/path}`, code |
| `K7Q2XM` without registry | **Only** the launcher's default registry. Never searched in other registries, so nobody can hijack a code |
| Local `.kip` file | Install without registry; the sheet says "Installed from file" and there are no automatic updates |

The review sheet MUST always show the source registry.

`CODE@host[/path]` always means `https://`. An `http://127.0.0.1:{port}` registry can only be reached through an `/i/{code}` link or a `kipkit://` deep link, and only in developer mode (`localhost` and LAN addresses are not accepted).

## Install (launcher side)

1. Normalise the reference → `{base}` and `{code}`.
2. `GET {base}/kipkit-registry.json`; validate; check `protocol` is supported.
3. `GET {base}/apps/{code}.json`; validate against the schema.
4. Show the review sheet from the manifest copy and the icon.
5. After confirmation: download `packageUrl` (relative to `{base}` or absolute `https`), aborting if it exceeds `size` or 50 MiB.
6. Check the file SHA-256 equals metadata `sha256` (`E_INTEGRITY`).
7. Validate the package (`package-format.md`), verify signature and TOFU (`signing.md`).
8. Check the package's `manifest.json` is **identical** (canonical JSON, RFC 8785) to the metadata copy (`E_METADATA_MISMATCH`). The sheet the user saw is exactly what gets installed.
9. Install atomically.

## Client error codes

| Code | When |
| --- | --- |
| `E_REF_INVALID` | Malformed reference, or a bare code with no default registry |
| `E_REGISTRY_INSECURE` | `http` registry outside developer mode, or a redirect or package URL that downgrades to `http` |
| `E_REGISTRY_UNREACHABLE` | Network error, timeout, unexpected status, more than 3 redirects |
| `E_REGISTRY_NOT_FOUND` | HTTP 404 for the registry file or the code |
| `E_REGISTRY_TOO_LARGE` | A JSON size cap exceeded, or a package larger than its declared `size` |
| `E_REGISTRY_INVALID` | Not JSON, fails the schema, or the metadata `code` differs from the one requested |
| `E_REGISTRY_PROTOCOL` | `protocol` other than 1 |
| `E_INTEGRITY` | Package SHA-256 differs from metadata |
| `E_METADATA_MISMATCH` | Package manifest differs from the metadata copy (RFC 8785 canonical JSON) |

Package rule failures keep their `package-format.md` codes. Timeouts apply per request (a redirect chain can take longer).

## Updates

- The launcher checks `apps/{code}.json` of each app installed from a registry when the app is opened and when the launcher home is shown, at most once per hour per app, and once a day in the background.
- Only a **greater** version of the **same** app `id` is an update (`E_DOWNGRADE`); a code that now points to another app is ignored.
- An update that declares no permission and no network host the installed version did not (revoked permissions count as declared) installs without asking, with the same download and verification as any install.
- If the new version adds permissions or network domains, it waits for consent through the review sheet; meanwhile the old one keeps running (SEC-PKG-14).
- The signing key MUST match the pinned one, unless a valid rotation is included (`signing.md`).
- A failed check or update changes nothing and is retried at the next check.

## Checking a registry

`kipkit registry check <folder>` ([`cli.md`](cli.md)) re-validates a static registry the way a publisher would, so a registry repository can run it in CI on every push: for each `apps/{code}.json` it checks the schema and that the file name is the code, then the package at `packageUrl` (a file of the registry): size and SHA-256 (`E_INTEGRITY`), the package rules and signature ([`package-format.md`](package-format.md), [`signing.md`](signing.md)), the [publish-time host check](package-format.md#publish-time-host-check) (`E_UNDECLARED_HOST` for a host the package loads; hosts it only mentions are warnings) and that its manifest and signature equal the metadata copy (`E_METADATA_MISMATCH`). Older versions under `packages/` that no metadata points at get the package rules and signature but not the host check, because they predate it and cannot change.

## HTTP requirements

- HTTPS with a valid certificate only. Single exception: `http://127.0.0.1:{port}` in the launcher's **developer mode** (for `adb reverse` over USB).
- At most 3 redirects, all to `https`.
- Timeouts: 10 s for JSON, 120 s for packages.
- Servers SHOULD send `ETag` and `Cache-Control: no-cache` for `apps/*.json`, and `Cache-Control: immutable` for `packages/*`.
- To reach a PC from the phone beyond USB: HTTPS with Tailscale certificates (`*.ts.net`) or an own domain.

## `/i/{code}` page

Static HTML generated by the CLI or the server. It MUST:

- Try to open `kipkit://install?…` (and, on the production domain, work as a verified App Link).
- Show name, icon, author, code and QR.
- Offer the web version if there is one and a link to get the launcher.
- Run no third-party scripts.

The CLI page builds the `kipkit://install` link and the icon URL in an inline script from its own URL (the registry base is whatever precedes `/i/`), so the same files work behind `adb reverse`, `tailscale serve` or any host. The QR is embedded only when the target has a public URL configured.

## Web version and isolation

In a browser there is no per-app origin if every web version is served from the same domain: they would share `localStorage`, IndexedDB and cookies.

- **Static mode:** only acceptable when all apps in the registry come from the same author. The CLI MUST warn when publishing with `--web`.
- **Hosted mode:** each web version is served on its own subdomain (`{label}.web.{domain}`), as in the launcher.
