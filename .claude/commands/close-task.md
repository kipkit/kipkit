---
description: Check the Definition of Done and update the documentation when closing a task
---

You are closing the current task. Do the following in order and skip nothing:

1. Run the checks from `CLAUDE.md` → Commands that exist (lint, types, tests). If anything fails, fix it before continuing.
2. List the changed files (`git status` / `git diff --stat`).
3. For each change, check the "If you change X → update Y" table in `docs/README.md` and update the matching documents. Say which ones you touched.
   - **User guide:** if the change is visible to app developers or users (SDK, CLI, permissions, manifest, registry, MCP, launcher behaviour), run `pnpm generate` (rebuilds `docs/guide/reference/`) and update the hand-written page in `docs/guide/` that teaches it. Check with `pnpm docs:build` (fails on broken links).
4. If the change adds or modifies a security control, check that its `SEC-*` test exists in `docs/02-security.md` and in the code.
5. If you made an architecture, format, security or dependency decision, create the ADR from `docs/adr/0000-template.md`.
6. Add the `CHANGELOG.md` entry under *Unreleased* with the component prefix.
7. Update `docs/STATUS.md`: *Recently done*, *Next*, *Blockers*, *Open decisions*.
8. Check that no secrets, debug `console.log` or TODOs without an issue remain.
9. Summarise in at most 5 lines: what was done, which docs were updated, and what the next task is.

$ARGUMENTS
