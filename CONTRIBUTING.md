# Contributing to Kipkit

Thanks for your interest. Kipkit is in alpha and maintained by one person, so the most useful help right now is **issues**: bugs, unclear docs, and ideas backed by a real use case.

## Issues

- **Bug:** [open a bug report](https://github.com/kipkit/kipkit/issues/new?template=bug_report.yml). Say what you did, what you expected and what happened, with versions.
- **Idea:** [suggest a feature](https://github.com/kipkit/kipkit/issues/new?template=feature_request.yml). Start from the problem you want to solve.
- **Security problem:** never in a public issue; see [`SECURITY.md`](SECURITY.md).

Search existing issues first; a 👍 on an existing one helps us prioritise.

## Pull requests

Code contributions from outside the project will need a Contributor License Agreement ([ADR 0014](docs/adr/0014-open-core-license-and-business-model.md)). Until it is published we cannot merge outside pull requests; please open an issue instead, and we will tell you when the CLA is ready.

## Working on the code

Read [`docs/README.md`](docs/README.md) for the documentation map and [`docs/06-code-guidelines.md`](docs/06-code-guidelines.md) before writing code. Specs in `docs/specs/` are normative: code follows them. The commands are listed in [`CLAUDE.md`](CLAUDE.md#commands).

```sh
corepack enable pnpm
pnpm install
pnpm check   # types, lint, format
pnpm test    # contract and security tests
```

## License

Kipkit is licensed under [Apache-2.0](LICENSE).
