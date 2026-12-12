# 0005. Contract and security tests over unit tests

**Status:** Accepted · **Date:** 2026-12-12

## Context

The same rules (package validation, signing, registry parsing) are implemented in TypeScript, Kotlin and later C#. Small time budget; much code will be AI-written, and AIs tend to generate many low-value unit tests.

## Decision

Testing priority is: static checks → shared contract fixtures → `SEC-*` security tests → a short E2E catalog. Unit tests only for pure logic with real branching. See [`03-testing.md`](../03-testing.md).

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| Classic test pyramid with coverage targets | Rewards trivial tests; doesn't guarantee implementations agree |
| E2E-heavy | Slow and flaky; poor at pinpointing format bugs |

## Consequences

- Fixtures become the executable spec: a new rule starts as a fixture.
- Implementations in different languages cannot drift silently.
- Reviewers can reject tests that don't answer "which bug would this catch?".
