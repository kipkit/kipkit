# Security policy

Kipkit runs code from other people on your phone, so we treat security reports as the top priority.

## Report a vulnerability privately

Do not open a public issue. Use one of these channels:

- **GitHub:** the [Report a vulnerability](https://github.com/kipkit/kipkit/security/advisories/new) button in the Security tab (private to the maintainers).
- **Email:** contact@kipkit.dev with the subject `Security`.

Include what you found, the component (Android launcher, CLI, MCP server, SDK, registry, website), the version, steps to reproduce and, if you have one, a proof of concept. Please give us a reasonable time to fix it before making it public.

## What to expect

- We acknowledge the report within 7 days.
- We tell you whether we accept it and, if so, when we expect a fix.
- We credit you in the advisory and the changelog, unless you prefer not to be named.

## Supported versions

Kipkit is in alpha: only the latest release receives fixes.

## Scope

Anything that breaks the guarantees in [`docs/02-security.md`](docs/02-security.md) is in scope, for example an app reaching another app's data, network access outside the domains an app declares, an update accepted with another author's key, or the bridge reachable from an origin that is not the app's.

Apps published by other people are not part of Kipkit: report problems with an app to its author.
