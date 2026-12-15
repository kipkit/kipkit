---
title: Security model
section: Concepts
order: 8
description: What the launcher protects you from and what app authors must keep in mind.
---

# Security model for developers

The launcher assumes **every app, package and registry is untrusted** and is built so that a malicious one cannot reach your phone, your other apps or your accounts. This is the short version; the full threat model and the numbered `SEC-*` test catalog are in [`docs/02-security.md`](https://github.com/kipkit/kipkit/blob/main/docs/02-security.md).

## What the launcher enforces

| Area | Rule |
| --- | --- |
| **Isolation** | Each app runs in its own origin (`https://<label>.kipkit.invalid`) with its own storage and no cookies shared with any other app. |
| **Bridge** | Apps talk to the launcher through a message channel limited to the app's own origin. There is no `addJavascriptInterface`. Each call is validated and checked against the grants stored by the launcher, never against what the page claims. |
| **Network** | Denied by default. Only the hosts in `network.connect`, over HTTPS. See [Network allowlist](network.md). |
| **Permissions** | Declared, shown at install, revocable. See [Permissions](permissions.md). |
| **Packages** | Strict ZIP rules (no zip bombs, no path tricks, no symlinks), verified signature, atomic install. |
| **Updates** | Same author key and a greater version, or rejected. New permissions need consent. See [Signing](signing.md). |
| **Sign-in** | Login pages open in the system browser, never inside an app, so an app never sees a provider password. See [Sign-in](../develop/sign-in.md). |
| **Code** | No `eval`, no service workers, external scripts and styles never load. |

## What you must do as an author

- **Declare the minimum** permissions and hosts.
- **Never hard-code** API keys or tokens. A token the user needs for a service is entered in the app and kept with `host.secrets` when available. Anything shipped in the package can be read by anyone who installs it.
- **Treat network data as untrusted**, as on any website: escape it before putting it into the page.
- **Keep your author key safe** and backed up.
- **Do not collect passwords.** Use the system-browser sign-in flow.
- **Assume the user can say no** to any permission.

## For your AI

Tools that act for you follow the same rules. They never receive tokens or keys, can publish only to targets you configured, can touch only files inside your workspace, and the remote MCP server cannot sign or publish at all. See [MCP servers](../develop/mcp.md).

## Reporting a vulnerability

Report it privately; see [SECURITY.md](https://github.com/kipkit/kipkit/blob/main/SECURITY.md).
