# Documentation map

Each fact lives in **one** document. Others link to it. This file says where everything goes and what must be updated when something changes.

## Documents

| Document | Contains | Type | Updated when |
| --- | --- | --- | --- |
| [`../MVP.md`](../MVP.md) | MVP scope, fixed decisions and ordered milestones M0–M8 | Living | When a milestone closes or MVP scope changes; retired after the MVP gate |
| [`STATUS.md`](STATUS.md) | Current phase, done, next task, blockers, open decisions | Living | At the end of **every** work session |
| [`../CHANGELOG.md`](../CHANGELOG.md) | User-visible changes per version | Living | On every change visible to users or app authors |
| [`00-vision.md`](00-vision.md) | Problem, value proposition, scope, non-goals, glossary | Stable | Only if product scope changes |
| [`01-architecture.md`](01-architecture.md) | Components, how they fit, main flows | Stable | When a component or flow is added or removed |
| [`02-security.md`](02-security.md) | Threat model, principles, controls, `SEC-*` catalog | Normative | When adding a capability, permission, network or auth surface |
| [`03-testing.md`](03-testing.md) | Test strategy, levels, tools, fixtures, E2E catalog | Normative | When tools change or a critical flow is added |
| [`04-documentation.md`](04-documentation.md) | How to document, templates, maintenance rules | Normative | Rarely |
| [`05-roadmap.md`](05-roadmap.md) | Phases, decision gates, scope per phase | Stable | When a phase closes or its scope changes |
| [`06-code-guidelines.md`](06-code-guidelines.md) | How code is written: comments, naming, structure, types, errors, commits | Normative | When a code convention changes |
| [`specs/package-format.md`](specs/package-format.md) | `.kip` format and manifest rules | Normative | Format change (+ schema + ADR) |
| [`specs/permissions.md`](specs/permissions.md) | Permission catalog and meaning | Normative | New permission or changed semantics |
| [`specs/sdk-api.md`](specs/sdk-api.md) | `host.*` API and bridge protocol | Normative | Any API change (+ `host.d.ts` + skill) |
| [`specs/registry-protocol.md`](specs/registry-protocol.md) | Registry protocol, codes, links | Normative | Endpoint or format change |
| [`specs/signing.md`](specs/signing.md) | Package signing, keys, rotation | Normative | Cryptographic change (+ ADR) |
| [`specs/auth.md`](specs/auth.md) | Accounts, tokens, scopes, CLI/MCP login flow | Normative | Auth change (+ ADR) |
| [`specs/launcher-android.md`](specs/launcher-android.md) | Android launcher design | Normative | Launcher change |
| [`specs/launcher-windows.md`](specs/launcher-windows.md) | Windows launcher design | Draft | Phase 3 |
| [`specs/cli.md`](specs/cli.md) | Commands, options, exit codes | Normative | New command or option |
| [`specs/mcp-server.md`](specs/mcp-server.md) | MCP tools (local and remote server), auth, security rules | Normative | New tool or auth change |
| [`specs/backend.md`](specs/backend.md) | Future hosted backend (registry, accounts, paid services) | Draft | When phase 4 starts |
| [`schemas/`](schemas/) | JSON Schemas for manifest and registry metadata | Normative | Together with the spec that defines them |
| [`adr/`](adr/) | Architecture decisions (immutable once accepted) | Historical | New decision → new ADR |
| [`../skills/kipkit-app-builder/SKILL.md`](../skills/kipkit-app-builder/SKILL.md) | How an AI should build and publish apps | Normative | SDK, CLI, MCP or format change |
| [`../skills/kipkit-migrate/SKILL.md`](../skills/kipkit-migrate/SKILL.md) | How an AI turns an existing website into a kipkit app | Normative | Format, CSP, network or SDK change |
| [`guide/`](guide/) | The public documentation site https://docs.kipkit.dev for app developers and curious users: getting started, concepts, SDK, CLI, MCP, AI, FAQ. Hand-written pages (`index.md`, `install.md`, `first-app.md`, `concepts/`, `build/`, `faq.md`, `changelog.md`) plus **generated** pages in `guide/reference/` (SDK, CLI, permissions, manifest, registry, MCP tools, sample apps) built from the specs, `packages/sdk/src/types.ts`, the manifest schema, the CLI source and `examples/`; never edit those, run `pnpm generate`. Built by `packages/docs-site` (`pnpm docs:build`, `pnpm docs:serve`) and deployed to GitHub Pages by `.github/workflows/docs.yml` | Living | With any user-visible change (see the table below) |
| [`../examples/`](../examples/) | The sample apps of the public registry (https://apps.kipkit.dev): Habit Streaks, Pill Reminders, Shared Expenses, Focus Timer, Rain Alert, and Last Card (a card game, not published yet). Each folder is exactly what `kipkit new` produces plus the app (SDK copy included, so republish only when the app changes); tests of their logic in `examples/tests/` | Living | When a sample app changes (bump its `version`, `kipkit publish --to public`, deploy `kipkit/registry`) |
| [`../brand/generate.ts`](../brand/generate.ts) | Logo geometry, palette and the generator of every logo file (master SVG, Android icons, brand colours) | Living | When the logo or brand colours change; run `pnpm brand`, then copy `brand/kipkit-icon.svg` to `assets/` in `kipkit/kipkit-website` |
| [`../README.md`](../README.md) | Public front page of the repository: what Kipkit is, folders, how to try it, where to report | Living | When positioning, folders or reporting channels change |
| [`../SECURITY.md`](../SECURITY.md) | How to report a vulnerability privately, response times, scope | Normative | When the reporting channel or supported versions change |
| [`../CONTRIBUTING.md`](../CONTRIBUTING.md) | How to report issues and when outside pull requests are accepted (CLA) | Living | When the CLA is published or the contribution flow changes |
| [`../.github/ISSUE_TEMPLATE/`](../.github/ISSUE_TEMPLATE/) | GitHub issue forms (bug, feature) and links to private security reports | Living | When components or reporting channels change |
| `kipkit/kipkit-website` (private repository) | The kipkit.dev website: every text in six languages (`src/i18n/`), the privacy policy (GDPR Art. 13) and the data controller (`src/legal.ts`). Its `README.md` says how to build and deploy it | Living | When a product claim, the launcher's data or network behaviour, the download or the logo changes |
| `README.md` in each package | What the package does, how to run and test it | Living | When commands or structure change |

## If you change X → update Y

| If you change… | Also update… |
| --- | --- |
| A manifest field | `schemas/manifest.schema.json`, `specs/package-format.md`, fixtures in `fixtures/packages/`, skill, CHANGELOG, ADR if it breaks compatibility |
| The SDK API (`host.*`) | `specs/sdk-api.md`, `packages/sdk/host.d.ts`, browser polyfill, skill, CHANGELOG |
| A permission | `specs/permissions.md`, `02-security.md` (threats and `SEC-*`), consent sheet, skill |
| A registry endpoint or format | `specs/registry-protocol.md`, `schemas/registry-app.schema.json`, `schemas/registry-catalog.schema.json`, CLI, launcher, fixtures in `fixtures/registry/`, CHANGELOG |
| Anything about signing or keys | `specs/signing.md`, `02-security.md`, ADR |
| Anything about auth or tokens | `specs/auth.md`, `specs/mcp-server.md`, `specs/cli.md`, `02-security.md`, ADR |
| A CLI command | `specs/cli.md`, skill (if an AI uses it), `CLAUDE.md` → Commands if it is a dev command |
| An MCP tool | `specs/mcp-server.md`, skill; the remote server regenerates its prompts and docs (`pnpm generate`) |
| A component or flow | `01-architecture.md` (diagram included) |
| Test tools or a critical flow | `03-testing.md` |
| A phase's scope | `05-roadmap.md`, `STATUS.md`, `MVP.md` while the MVP is open |
| What the remote MCP server (`mcp.kipkit.dev`) receives or keeps | Privacy policy in every file of `src/i18n/` in the private repository `kipkit/kipkit-website` |
| What the rooms server (`cards.kipkit.dev`) receives or keeps | Privacy policy in every file of `src/i18n/` in the private repository `kipkit/kipkit-website` |
| The rules of Last Card (`examples/cards/logic.js`, `table.js`) | Deploy `packages/cards-server` as well as publishing the app: both run them |
| What the launcher sends over the network or stores | Privacy policy in every file of `src/i18n/` in the private repository `kipkit/kipkit-website` |
| Website host, contact mailbox, cookies, analytics or any third-party script on kipkit.dev | Privacy policy in every file of `src/i18n/` in the private repository `kipkit/kipkit-website` (recipients, transfers outside the EU, retention) |
| Positioning in `00-vision.md` | Hero, page titles and descriptions in every file of `src/i18n/` in the private repository `kipkit/kipkit-website`, then `pnpm og` there |
| The Kipkit vs PWA table in `00-vision.md` | Comparison table in every file of `src/i18n/` in the private repository `kipkit/kipkit-website` |
| The SDK, CLI, permissions, manifest, registry or MCP tools | Run `pnpm generate`: the matching `guide/reference/` page is rebuilt from the spec or source and CI fails when it is stale. Then update the hand-written page that teaches it (`guide/develop/…`, `guide/concepts/…`, `guide/first-app.md`) |
| User-visible launcher behaviour (install flow, review sheet, settings, updates, channels, sign-in) | `guide/install.md`, `guide/concepts/updates.md`, `guide/concepts/permissions.md` or `guide/faq.md`, whichever teaches it |
| A sample app in `examples/`, or a new code in the public registry | `SAMPLE_CODES` in `packages/docs-site/scripts/generate.ts`, then `pnpm generate` |
| A new guide page or section | Front matter (`title`, `section`, `order`, `description`) in the page; sections are listed in `packages/docs-site/src/site.ts` |
| Where the guide is hosted (docs.kipkit.dev, GitHub Pages) | Privacy policy in every file of `src/i18n/` in the private repository `kipkit/kipkit-website` |
| Anything | `STATUS.md` when closing the session |

## Prior study

The original feasibility study (competition, app stores, risks) is a separate document and is not maintained: it is a snapshot from 2026-12-12. What is current lives here.
