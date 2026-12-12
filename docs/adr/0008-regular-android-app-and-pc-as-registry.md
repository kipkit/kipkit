# 0008. Regular Android app, and the developer's PC as the MVP registry

**Status:** Accepted · **Date:** 2026-12-12

## Context

The MVP must prove the full loop quickly with no hosting budget. Replacing the Android home screen would add launcher-specific complexity (default-home role, widgets, app drawer) unrelated to the core value, and it is harder to get through Google Play.

## Decision

- On Android, the launcher is a **regular app** with its own in-app grid of mini apps. It does not replace the system home screen.
- For the MVP, the registry is a static folder on the developer's PC served by `kipkit serve` on `127.0.0.1`. The phone reaches it through `adb reverse` (development, developer mode only) or `tailscale serve` (HTTPS on `*.ts.net`) for daily use.

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| Home-screen replacement | Extra scope, unrelated to the core value; can be revisited later |
| Cleartext HTTP on the LAN | Breaks the HTTPS-only rule; Tailscale gives HTTPS without opening ports |
| Rented server or GitHub Pages | Not needed to validate the MVP; the protocol already supports them later |

## Consequences

- No accounts or backend work before the MVP gate.
- The PC must be on and reachable for installs; installed apps keep working offline.
- `kipkit doctor` checks for `tailscale` and `adb` to help set this up.
