---
title: Sign-in with other services
section: Build
order: 6
description: host.auth.open and the signIn helper for Google, GitHub, Microsoft and any OAuth or OpenID Connect provider.
---

# Sign-in with other services

`host.auth.open` opens a login page in the **system browser** and gives your app the address the browser was redirected to. It is provider-agnostic: the launcher never parses OAuth, never sees client secrets and never stores tokens. Needs the `auth` permission; check `host.has('auth')`.

Apps never show a login form that asks for a provider password. The browser is the only place a password is typed.

## The primitive

```js
const { callbackUrl, redirectUri } = await host.auth.open({
  url: 'https://auth.example.com/authorize?client_id=abc&redirect_uri={redirect_uri}&response_type=code&state=…',
  redirect: 'loopback',      // default; 'scheme' is the other option
  timeoutSeconds: 300,       // 30 to 600
});
```

- Every `{redirect_uri}` in `url` is replaced with the real redirect address before the browser opens.
- `loopback` redirects to `http://127.0.0.1:<random port>/`; `scheme` redirects to `dev.kipkit.launcher:/auth/callback`. Register whichever you use in the provider's console. Use the query response mode: a fragment never reaches the launcher.
- Rejects with `E_PERMISSION_DENIED` (no permission, or app not in the foreground), `E_INVALID_ARGUMENT` (not `https`, URL too long), `E_RATE_LIMITED` (another sign-in is running), `E_CANCELLED` (the user came back without finishing, it timed out, or the app was closed), `E_NOT_SUPPORTED`.
- You **must** check `state` and use PKCE yourself, because another program on the phone could use the loopback port. The helper does both.

## The helper: `signIn`

```js
import { signIn } from '@kipkit/sdk/oauth';          // no bundler: './kipkit-sdk/oauth.js'

const { tokens } = await signIn({
  issuer: 'https://accounts.google.com',             // OIDC discovery, or give authorizationEndpoint + tokenEndpoint
  clientId: CLIENT_ID,
  clientSecret: CLIENT_SECRET,                        // only for providers that demand it from public clients (Google desktop clients)
  scopes: ['openid', 'email', 'profile'],
});
```

It generates `state` and a PKCE verifier, builds the URL, calls `host.auth.open`, verifies `state`, turns a provider error into `OAuthError { error, description }` (`access_denied` means the user declined) and, when it knows a token endpoint, exchanges the code with `fetch`.

## Manifest

```json
{
  "permissions": ["auth"],
  "network": { "connect": ["accounts.google.com", "oauth2.googleapis.com", "www.googleapis.com"] }
}
```

List the issuer host, the token host and every API host you call with the token.

## Per provider

- **Google:** create an OAuth client of type "Desktop app" and use the loopback redirect. The "secret" of a desktop client is not confidential; pass it as `clientSecret`.
- **GitHub:** its token endpoint does not allow CORS, so the app cannot exchange the code. Call `signIn` without `tokenEndpoint` and send `code`, `codeVerifier` and `redirectUri` to your own backend.
- **Microsoft, Keycloak, Auth0, Okta and other OIDC servers:** register the loopback redirect (or the exact `scheme` redirect) and give `issuer`.

Store tokens with `host.secrets` once it is available, and keep them short-lived. The full API and error list is in the [SDK reference](../reference/sdk.md#sign-in).
