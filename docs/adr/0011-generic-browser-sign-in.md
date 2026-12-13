# 0011. Sign-in is one generic browser primitive, not per-provider code

**Status:** Accepted · **Date:** 2026-12-13

## Context

Apps that sign in with Google, GitHub, Microsoft, a company SSO (Okta, Auth0, Keycloak, Entra ID) or any other OAuth 2.0 / OpenID Connect provider cannot run in the launcher today:

- popups are blocked (`setSupportMultipleWindows(false)`), iframes are blocked (`frame-src 'none'`), and navigation outside the origin goes to the system browser with no way back to the app;
- even if all of that were allowed, Google refuses OAuth inside embedded WebViews (`disallowed_useragent`), and RFC 8252 (OAuth 2.0 for Native Apps) says native apps MUST use an external user agent, never an embedded one.

This blocks migrating many existing web apps (for example Firebase apps with "Sign in with Google"). The owner requires that no provider is privileged: any company's login must work the same way.

## Decision

The launcher offers **one provider-agnostic primitive**, `host.auth.open`, modelled on Apple's `ASWebAuthenticationSession`: open an `https` URL in the **system browser** (Custom Tabs on Android, default browser on Windows) and return to the same app the callback URL the browser lands on. The launcher never parses OAuth parameters, never sees client secrets and never stores tokens.

- Callback kinds (RFC 8252 §7): `loopback` (`http://127.0.0.1:{port}/`, default, works with Google desktop clients, GitHub, Microsoft, Keycloak and most OIDC servers), `scheme` (`dev.kipkit.launcher:/auth/callback`, private-use scheme for providers that prefer it), and `https` (an App Link on the production domain, reserved until that domain serves `assetlinks.json`).
- The app puts `{redirect_uri}` in the URL; the launcher substitutes the real one and returns it with the result, so the app can use it in the token request.
- Protocol logic (state, PKCE, building the URL, parsing the callback, the token request, OIDC discovery) lives in an optional SDK helper (`@kipkit/sdk/oauth`) running inside the app. Apps can use any other flow (magic links, SAML through their own backend) with the same primitive.
- New permission `auth`, shown at install. One sign-in at a time per launcher, with a timeout; the callback goes only to the app that started it.

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| Per-provider code in the launcher (`host.auth.google()`, Credential Manager) | Privileges some companies, needs launcher releases for each new provider, and Google ties Android sign-in to the calling app's package and signing key, which belong to the launcher, not to the app author |
| Allow popups or OAuth inside the app's WebView | Forbidden by Google and RFC 8252; an embedded login page lets the app read the user's password |
| Device-code flow only (RFC 8628) | Clumsy UX, limited scopes on Google, and many token endpoints lack CORS so it needs a backend anyway; still documented as a workaround |
| The launcher exchanges the code and stores tokens | Needs provider knowledge and client secrets in the launcher; the token request is ordinary `fetch` from the app to a host in `network.connect` |

## Consequences

- Any OAuth/OIDC provider that accepts a loopback or private-use-scheme redirect works without launcher changes.
- `sdk-api.md` (Sign-in), `permissions.md` (`auth`), `manifest.schema.json`, `launcher-android.md` (Sign-in), `02-security.md` (threats, SEC-RT-19..25), the SDK, the skills and both validators change.
- Token endpoints without CORS (for example GitHub's) still need the app's own backend. A launcher-mediated token request is a possible later addition, not part of this decision.
- The `https` callback needs the production domain to serve `/.well-known/assetlinks.json` (landing page work).
- Interception is possible in theory (another app on the device can register the same scheme or race the loopback port); PKCE and the app's `state` check are the mitigation, as RFC 8252 §8 prescribes.
