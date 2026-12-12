# @kipkit/cli

The `kipkit` command: create, validate, pack, sign, publish and serve mini apps. All logic lives in `src/core/` (exported as `@kipkit/cli/core`) so the MCP server reuses it; `src/cli/` only parses arguments and prints.

Spec: [`docs/specs/cli.md`](../../docs/specs/cli.md).

- Run from the repository: `pnpm kipkit --help`.
- Tests: `pnpm test` from the root. They use an in-memory keychain and a temporary config folder; nothing touches your real keychain.
