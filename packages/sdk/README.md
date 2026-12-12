# @kipkit/sdk

The `host.*` API for mini apps: types (`src/types.ts`), native bridge client (`src/bridge.ts`) and browser polyfill (`src/polyfill.ts`). `src/index.ts` picks the bridge when the launcher injected it, the polyfill otherwise.

Spec: [`docs/specs/sdk-api.md`](../../docs/specs/sdk-api.md). Apps without a bundler get these files as plain ES modules through `kipkit new`.

Tests: `pnpm test` from the root (bridge message handling, storage limits; the browser run is in `packages/cli/test/new-project.test.ts`).
