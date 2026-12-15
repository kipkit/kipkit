---
title: Network allowlist
section: Concepts
order: 3
description: Apps cannot reach the network unless the manifest lists the site. How network.connect works.
---

# Network allowlist

**An app has no network access by default.** Without `network.connect`, it cannot `fetch`, open a WebSocket or an `EventSource`, or load remote resources. The app page shows what the app asks for as a **Connects to** list, for example "Any subdomain of atlassian.net", followed by "Kipkit blocks any other address". Everything not on the list is blocked.

```json
{
  "network": { "connect": ["api.example.com", "*.cdn.example.com"] }
}
```

## Patterns

- `api.example.com` matches that exact host.
- `*.example.com` matches any subdomain, but **not** `example.com` itself. List both if you need both.
- No other wildcards. An optional port is allowed: `api.example.com:8443`.
- **HTTPS and WSS only.** Plain HTTP is not allowed.
- `network.lan: true` additionally allows hosts under `.local`, `.lan`, `.home.arpa` and `.ts.net` (Tailscale). It is shown with a warning. IP addresses are not allowed.

## How it is enforced

Two independent barriers:

1. A **Content Security Policy** generated from your manifest decides what the page may request.
2. The launcher **intercepts every request** and blocks any host that is neither your app nor on the list, in case the first barrier has a gap.

Links to other sites ask for confirmation and open in the system browser. Service workers are blocked.

## Things to know

- **Scripts, styles and fonts are never loaded from the network**, even from a listed host. Bundle them. `network.connect` covers data requests, images and media.
- Background tasks use the same list: `ctx.fetch` reaches only the hosts you declared.
- The sign-in helper needs the token endpoint host and the issuer host in the list. See [Sign-in](../develop/sign-in.md).
- Adding a host in an update triggers a new consent step, like a new permission.

The full rules are in the [permissions reference](../reference/permissions.md#network).
