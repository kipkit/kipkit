# `kipkit` CLI

**Status:** Draft · **Version:** 1.4 · **Last updated:** 2026-12-15
**Depends on:** [`package-format.md`](package-format.md), [`signing.md`](signing.md), [`registry-protocol.md`](registry-protocol.md), [`auth.md`](auth.md)

## Principles

- **One core, two faces.** All logic lives in a library (`@kipkit/cli/core`, `packages/cli/src/core/`) used by both the CLI and the MCP server. The MCP reimplements nothing.
- **Output for humans and machines.** Readable text by default. With `--json`, a single stable object on stdout: `{ "ok": true, "data": … }` or `{ "ok": false, "error": { "code", "message", "hint" } }`. Logs go to stderr.
- **Does not run builds.** `kipkit` packages an already-built folder. Running `npm run build` is the author's (or their AI's) job.
- **No secrets on disk.** Keys and tokens only in the OS keychain.

## Commands

| Command | What it does | Phase |
| --- | --- | --- |
| `kipkit new <dir> [--template vanilla\|react\|vue\|svelte\|angular] [--id] [--name]` | Creates a project with manifest, icon and SDK. Fails if `<dir>` is not empty. Defaults: id `dev.local.{folder}`, name = folder, version `0.1.0`, permission `notifications`. MVP: `vanilla` only (no build step; SDK copied to `kipkit-sdk/`) | 0 |
| `kipkit validate <dir\|file.kip>` | Validates container, schema and semantic rules. For a folder, lists every error (including `E_UNDECLARED_HOST` for each undeclared host the files load; hosts that are only mentioned are printed as `Warning:` lines on stderr and returned in `warnings` with `--json`, and do not fail, [publish-time host check](package-format.md#publish-time-host-check)); for a `.kip`, reports the first one in the order of `package-format.md` → Validation order | 0 |
| `kipkit pack <dir> [-o out.kip] [--key <fingerprint>]` | Validates (including the host check, so a folder that loads an undeclared host is refused; mentions are warnings), packs deterministically and signs. Prints id, version, size, SHA-256 and fingerprint. Dotfiles and dot-directories are left out; symlinks are refused (`E_PKG_BAD_ENTRY`). Default output: `{id}-{version}.kip` in the current directory | 0 |
| `kipkit keys new\|list\|export <file>\|import <file>\|rotate` | Author key management (see `signing.md`). `list` shows fingerprints only. The passphrase is asked without echo, or read as one line from stdin when it is piped. `rotate` is phase 2 | 0 |
| `kipkit dev <dir> [--port 5173] [--device]` | Serves the folder on `127.0.0.1` with the SDK polyfill, **the same CSP as the launcher** and a panel that emulates permissions. With `--device`, runs `adb reverse` and opens the app in the launcher's developer mode | 0 / 1 |
| `kipkit registry init <folder> --name <name>` | Creates an empty static registry (`kipkit-registry.json`). Fails if one exists | 0 |
| `kipkit registry check <folder> [--hosts error\|warn]` | Re-validates every package of a registry folder (the `public/` folder of a registry repository): container, schema, signature, the host check, and that each `apps/{code}.json` matches its package ([`registry-protocol.md`](registry-protocol.md#checking-a-registry)). Exits 1 on any problem; hosts that are only mentioned are always printed as warnings; with `--hosts warn`, loaded undeclared hosts become warnings too and do not fail. Used by the registries' CI | 0 |
| `kipkit publish <dir\|file.kip> --to <target> [--key <fingerprint>] [--unlisted\|--listed] [--web]` | Packs if needed, assigns a code the first time, writes package, icon, `/i/{code}` page and, last, metadata, then rewrites the `apps.json` catalog. `--unlisted` keeps the app out of the catalog (it still installs by code, link or QR); the choice is kept for later versions until `--listed`. Refuses a package that fails the host check, a version not greater than the published one (`E_DOWNGRADE`) and a different author key (`E_KEY_MISMATCH`). Prints code, and link + QR when the target has a public URL. `--web` is phase 2 | 0 |
| `kipkit serve <registry-folder> \| --target <name> [--port 8787]` | Serves a registry on `127.0.0.1` only (GET/HEAD, no directory listing, no paths outside the folder, `no-cache` + `ETag` for JSON, `immutable` for packages) with a QR for the phone. To reach it from the phone: `adb reverse` or `tailscale serve` (HTTPS) | 0 |
| `kipkit open <reference>` | Opens a reference in the launcher on the `adb`-connected device | 1 |
| `kipkit targets add <name> <folder> [--url <https-base>]\|list\|remove <name>` | Manages allowed publish targets (below). `--url` is the base the phone uses (e.g. `https://pc.tailnet.ts.net`); it enables links and QR on publish | 0 |
| `kipkit login [--registry <url>] [--scope …]` / `logout` / `whoami` | Device flow against a hosted registry (`auth.md`) | 4 |
| `kipkit mcp` | Starts the MCP server over stdio (`mcp-server.md`) | 1 |
| `kipkit doctor` | Checks Node, author key (config + keychain), targets, `adb` (also in the Android SDK folder) and `tailscale`. Always exits 0; `--json` returns every check | 0 |

## Publish targets

A target is a short name the user configures once:

| Type | Example | How it publishes |
| --- | --- | --- |
| Folder | `kipkit targets add local ./my-registry` | Writes files into the folder (then served by `kipkit serve`, GitHub Pages, a NAS…) |
| SSH | `kipkit targets add nas ssh://salex@nas/srv/kipkit` | Uses the system `scp`/`rsync` with the user's SSH agent. `kipkit` never handles SSH keys |
| Hosted | `kipkit targets add prod https://apps.kipkit.example` | Authenticated API (phase 4) |

`kipkit publish --to` **only** accepts configured target names. An AI cannot make up a target and send the package to a third party.

Configuration: `config.json` in `%APPDATA%\kipkit` (Windows), `~/Library/Application Support/kipkit` (macOS) or `$XDG_CONFIG_HOME/kipkit` (Linux); `KIPKIT_CONFIG_DIR` overrides the folder. It holds targets, default registry, preferred template and the **public** half of author keys (public key, fingerprint, default key). It never contains secrets.

## Exit codes

| Code | Meaning |
| --- | --- |
| 0 | Success |
| 1 | Validation failed (package, manifest, signature) |
| 2 | Wrong usage (arguments) |
| 3 | Authentication or authorization |
| 4 | Network or registry unreachable |
| 5 | Internal error |

`--json` error codes are the same `E_*` codes as the specs (`E_PKG_*`, `E_MANIFEST_INVALID`, `E_SIG_*`…), plus `E_UNDECLARED_HOST` (warnings use `W_UNDECLARED_HOST` and never appear as an error), `E_INTEGRITY`, `E_METADATA_MISMATCH`, `E_TARGET_UNKNOWN`, `E_AUTH_REQUIRED`, `E_NO_AUTHOR_KEY`, `E_INVALID_ARGUMENT` (wrong usage, missing path) and `E_INTERNAL`. A folder with several problems returns the first as `code` and all of them in `error.details`.
