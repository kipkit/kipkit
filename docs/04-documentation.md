# How this project is documented

**Status:** Normative · **Version:** 1

The goal: any AI or person can pick up the project cold by reading `STATUS.md`, the map (`README.md`) and one spec, without reading any chat history.

## Principles

1. **Single source of truth.** Each fact lives in one document. Others link to it with one sentence; they never copy. If you find a duplicated fact, keep the original and replace the copy with a link.
2. **Docs in the same change as the code.** A commit or PR that changes behaviour without touching the matching docs is incomplete.
3. **Write for someone arriving cold.** No "as discussed" or "the thing from before". Each document explains its subject with minimal context.
4. **Short and true beats long and stale.** Deleting obsolete text matters as much as writing new text.
5. **No stray files.** Every new document is registered in the map in [`README.md`](README.md) first.
6. **English everywhere.** Code, comments, docs, commit messages.

## Document types

| Type | Purpose | Edited | Location |
| --- | --- | --- | --- |
| **Spec** (normative) | What the system MUST do. Contract between components and with app authors | Yes, with version and CHANGELOG entry | `docs/specs/` |
| **Schema** | Exact, machine-validated format | Yes, together with its spec | `docs/schemas/` |
| **ADR** | Why something was decided and which alternatives were rejected | **No.** Immutable once accepted. If it changes, a new ADR supersedes it | `docs/adr/` |
| **Guide** | How to do something (tutorial, how-to) | Yes | `docs/guides/` (create when needed) |
| **Status** | Where we are and what comes next | Every session | `docs/STATUS.md` |
| **Changelog** | What changed for people using the system | Every visible change | `CHANGELOG.md` |
| **Package README** | What this package does, how to run and test it | When commands change | `packages/*/README.md`, `launcher-*/README.md` |

## Mandatory spec header

```markdown
# Title

**Status:** Draft | Normative | Obsolete · **Version:** N · **Last updated:** YYYY-MM-DD
**Depends on:** links to other specs
```

- **Draft:** may change freely.
- **Normative:** compatible changes bump the minor version; breaking changes require an ADR and a major version.
- **Obsolete:** kept with a link to what replaces it.

Use RFC 2119 keywords (MUST, MUST NOT, SHOULD, MAY) in capitals only for requirements.

## ADR template

See [`adr/0000-template.md`](adr/0000-template.md). Sequential 4-digit numbering, kebab-case name: `0008-short-title.md`.

Write an ADR when the decision:
- changes the package format, the protocol, the public API or the cryptography;
- adds a major dependency or external service;
- changes the security model;
- rejects an alternative that someone might propose again.

## How Claude keeps the docs up to date

When closing **every** task (or running `/close-task`):

1. Go through the "If you change X → update Y" table in [`README.md`](README.md) and apply the matching rows.
2. Add a CHANGELOG line under *Unreleased*, with the component prefix.
3. Update `STATUS.md`: move finished work to *Recently done* (max 10 lines; drop the oldest), tick or reorder *Next*, note new blockers and open decisions.
4. If you made a non-trivial decision, write the ADR.
5. If you found a document saying something false, fix it even if it wasn't part of the task, and mention it in the session summary.

When **starting** a session: read `STATUS.md`; if it contradicts the code, the code wins and `STATUS.md` is fixed first.

## Style

- Plain English, short sentences, active voice.
- Complete, runnable code examples; no `...` where the reader needs the detail.
- Diagrams in Mermaid inside the .md (GitHub renders them and they can't drift from an image file).
- Tables to compare; lists for steps; prose for reasoning.
- Dates as YYYY-MM-DD.
