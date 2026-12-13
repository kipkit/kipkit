# @kipkit/sdk

The `host.*` API for mini apps: types (`src/types.ts`), native bridge client (`src/bridge.ts`) and browser polyfill (`src/polyfill.ts`). `src/index.ts` picks the bridge when the launcher injected it, the polyfill otherwise.

Spec: [`docs/specs/sdk-api.md`](../../docs/specs/sdk-api.md). Apps without a bundler get these files as plain ES modules through `kipkit new`.

Sign-in helper for any OAuth 2.0 / OIDC provider: `src/oauth.ts` (`@kipkit/sdk/oauth`, shipped as `kipkit-sdk/oauth.js`), built on `host.auth` (`src/auth.ts` holds the argument checks).

Tests: `pnpm test` from the root (bridge message handling, sign-in flow, storage limits; the browser run is in `packages/cli/test/new-project.test.ts`).
