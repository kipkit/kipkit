# Architecture Decision Records

Immutable records of why things are the way they are. To change a decision, write a new ADR that supersedes the old one and mark the old one `Superseded by NNNN`.

| ADR | Title | Status |
| --- | --- | --- |
| [0001](0001-zip-package-with-json-manifest.md) | ZIP package with a JSON manifest | Accepted |
| [0002](0002-one-origin-per-app.md) | One web origin per app | Accepted |
| [0003](0003-static-registry-first.md) | Static registry first, hosted backend later | Accepted |
| [0004](0004-author-signature-independent-of-account.md) | Author signature independent of the account | Accepted |
| [0005](0005-contract-and-security-tests-over-unit-tests.md) | Contract and security tests over unit tests | Accepted |
| [0006](0006-csp-allows-inline-forbids-eval.md) | CSP allows inline scripts and forbids eval | Accepted |
| [0007](0007-auth-device-flow-scoped-tokens.md) | Device flow and scoped tokens for CLI/MCP auth | Accepted |
| [0008](0008-regular-android-app-and-pc-as-registry.md) | Regular Android app, and the developer's PC as the MVP registry | Accepted |
| [0009](0009-own-strict-zip-reader-and-platform-crypto.md) | Own strict ZIP reader and platform crypto in every validator | Accepted |
| [0010](0010-project-name-kipkit.md) | Name the project Kipkit | Accepted |
| [0011](0011-generic-browser-sign-in.md) | Sign-in is one generic browser primitive, not per-provider code | Accepted |
| [0012](0012-app-backends-on-desktop-android-alpha-first.md) | App backends run on the desktop launcher; Android ships a frontend-only alpha first | Accepted |
| [0013](0013-launcher-self-update-with-channels.md) | The Android launcher updates itself from release channels | Accepted |
| [0014](0014-open-core-license-and-business-model.md) | Open core: Apache-2.0 in public, paid enterprise features and cloud | Accepted |
| [0015](0015-stable-and-beta-from-github-pre-release-flag.md) | Stable and beta channels from the GitHub pre-release flag (amends 0013) | Accepted |
| [0016](0016-background-tasks-quickjs-and-workmanager.md) | Background tasks: QuickJS in a WorkManager worker | Accepted |
| [0017](0017-remote-mcp-server-builds-never-publishes.md) | A free remote MCP server that helps build apps and never publishes | Accepted |
| [0018](0018-rooms-server-for-a-sample-app.md) | A small rooms server for the Last Card sample app | Accepted |

Template: [`0000-template.md`](0000-template.md).
