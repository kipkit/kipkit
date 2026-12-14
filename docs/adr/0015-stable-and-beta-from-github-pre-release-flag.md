# 0015. Stable and beta channels from the GitHub pre-release flag

**Status:** Accepted · **Date:** 2026-12-15 · Amends [0013](0013-launcher-self-update-with-channels.md)

## Context

ADR 0013 took the channel from the version label (`-beta.N`, `-alpha.N`, `-nightly.N`) and had no channel picker. Testers need to choose beta from the launcher, promoting a beta to stable should not need a rebuild, and kipkit.dev must offer the newest stable APK without a deploy per release. The repository `kipkit/kipkit` is now public, so its releases need no token.

## Decision

- **Versions** are plain `x.y.z` (each part 0–99); `versionCode = x·10000 + y·100 + z`. Tags with a pre-release label are ignored.
- **Channels** are only `stable` and `beta`. A release marked *pre-release* on GitHub is beta, otherwise stable. Beta launchers take the highest of both; stable launchers never take a pre-release. Promoting = clearing the flag (`pnpm android-release promote x.y.z`), same APK.
- **Asset:** every release carries exactly one asset named `kipkit.apk`. kipkit.dev links to `github.com/kipkit/kipkit/releases/latest/download/kipkit.apk`, which GitHub resolves to the newest stable release.
- **Picker:** Settings shows the version, Stable/Beta and *Check for updates*. Switching channel drops a downloaded update of the old channel and checks at once; nothing is downgraded. The first start after an update shows *Kipkit was updated to X*.
- **Default** channel is stable; release builds update from `kipkit.updateRepo=kipkit/kipkit` (`gradle.properties`).

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| `releases.json` on kipkit.dev (agreed on 2026-12-14) | Every release would need a website deploy |
| Channel from the version label | Promoting needs a rebuild with another `versionName` |
| Keep alpha and nightly | No one uses them; two channels are easier to explain to testers |

## Consequences

- The existing `0.1.0-alpha.1` builds update to `0.1.0` (code 100 > 2).
- `SEC-UPD-04` now covers labelled tags, a missing `prerelease` field and an asset not named `kipkit.apk`.
