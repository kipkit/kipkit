# 0014. Open core: Apache-2.0 in public, paid enterprise features and cloud

**Status:** Accepted · **Date:** 2026-12-14

## Context

The owner wants Kipkit to pay off in at least one of three ways: reputation that brings job offers, revenue, or a deal with or sale to a larger company (an AI lab, for example). The repository must be public for launcher self-updates from GitHub Releases ([ADR 0013](0013-launcher-self-update-with-channels.md)), so the license had to be chosen.

What the market showed in 2026:

- AI labs buy open-source developer tools with wide adoption, often before much revenue (OpenAI: Astral, Promptfoo and Pierre Computer, with their projects kept open).
- Consumer "make a mini app with AI" products are crowded and well funded (Meta Pocket, Gizmo, Wabi, Taskade Genesis). Kipkit's opening is developers and company teams that build internal tools with any AI and need a private, cross-device home for them ([ADR 0012](0012-app-backends-on-desktop-android-alpha-first.md)).
- Fair-source licenses (FSL, BSL) are growing, but they protect against competitors reselling the product, not against companies using it internally. Restrictive licenses also slow adoption and contributions from companies.

## Decision

- **Public code is Apache-2.0:** launchers (Android, desktop), SDK, CLI, MCP server, skills, package format and the self-hostable registry. Anyone may use it, companies included.
- **Paid, under a commercial license, kept in a separate `ee/` folder when it exists:** what company IT requires before rolling a tool out. That means enterprise single sign-on (the company's identity provider enforced for its members), audit log, admin console, app approval and policies.
- **Paid as a service, code not published:** Kipkit Cloud. That covers the hosted registry, remote push relay, backup and sync, and the in-app AI app builder with included credits.
- **Free forever:** personal accounts and sign-in (including "Sign in with Google" or another OIDC provider), private apps, self-hosting at home or in a company, and the `host.auth` sign-in that apps use. Enterprise SSO is added on top for organizations and never replaces or gates personal sign-in.
- **Contributor License Agreement from the first outside contribution**, so the project can sell commercial licenses or change the license of future versions.
- **Trademark:** register "Kipkit" once there is traction; the license does not protect the name.

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| PolyForm Small Business or Noncommercial for launchers and server | Charges where this market does not pay (internal use of the base), slows adoption, and loses the "open source" label that drives reputation and acquisitions |
| FSL / BSL | Guards against resellers, a risk only once Kipkit is large; Apache + CLA allows relicensing future versions then |
| AGPL for the server | Scares company adoption; the hosted cloud code stays private anyway |
| Everything closed | Obscurity is a bigger risk than copying for an unknown project |

## Consequences

- `LICENSE` (Apache-2.0) at the repository root; packages declare `"license": "Apache-2.0"`.
- A company may self-host the free version without paying. That is intended: it builds references, and the paid features are what it needs at scale.
- `00-vision.md` gains a business model section; `STATUS.md` drops the license decision and adds CLA, trademark and the employment contract check.
- Success is measured after the alpha launch: apps published by other people, weekly active users, companies asking about internal use. Company interest starts the teams and enterprise work.
