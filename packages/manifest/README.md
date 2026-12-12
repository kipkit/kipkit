# @kipkit/manifest

Shared validator for `.kip` packages: manifest schema and semantic rules, ZIP container rules, digest and Ed25519 signature verification. Used by the CLI, the MCP server and the fixture builder.

Spec: [`docs/specs/package-format.md`](../../docs/specs/package-format.md), [`docs/specs/signing.md`](../../docs/specs/signing.md). Schemas are loaded from [`docs/schemas/`](../../docs/schemas/), never copied.

Tests run from the repository root: `pnpm test`.
