# 0013. The Android launcher updates itself from release channels

**Status:** Accepted · **Date:** 2026-12-14

## Context

The alpha is distributed as an APK outside any store, so nothing updates the launcher itself: every new version needs a manual download and install. The owner wants the launcher to fetch the latest version of its channel, install it and delete the downloaded file, and wants room for users to pick a channel later (stable, beta, alpha, nightly). Where the releases are hosted is not decided yet (it depends on the business model and on whether the source becomes public); GitHub Releases is the first source.

## Decision

- **Release feed:** the launcher reads the releases of one public GitHub repository (`GET /repos/{owner}/{repo}/releases`). The repository is a build setting (`kipkit.updateRepo`); when it is empty the updater is off. Only release builds have it; debug builds never self-update.
- **Channels:** a release's channel comes from its tag's pre-release label: none = `stable`, `beta.N` = `beta`, `alpha.N` = `alpha`, `nightly.N` = `nightly`. Channels are ordered `stable` > `beta` > `alpha` > `nightly`; a launcher on a channel accepts releases of that channel **or a more stable one**, and takes the highest version among them. Unknown labels are ignored. The channel is a launcher setting; this build defaults to `alpha` and has no picker yet.
- **Trust:** Android only installs an update signed with the installed app's key, which is the real guarantee. Before handing the APK to the installer the launcher also checks it itself: https only, the asset's size and SHA-256 digest from the feed, then package name, version and signing certificate read from the APK. A failed check deletes the file.
- **Install:** the APK is downloaded in the background to the cache and written into a `PackageInstaller` session; it is deleted when the install fails, or by the new version at its first start. The user installs from a banner on the home screen. On Android 12+, once Kipkit installed itself (installer of record), the update installs without a prompt when the user leaves the launcher with no app window open.
- **Signing:** release builds are signed with a release key kept outside the repository; its password lives in the OS keychain.
- **Stores:** a build for Google Play MUST have the updater off (Play forbids self-updates); the setting already allows that.

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| Static JSON feed on `kipkit.dev` | Needs the site and an upload step; can be added as a second source behind the same feed model |
| Private GitHub repository | Its releases need a token, and a token cannot ship inside the app |
| Always install silently on start | Installing kills the launcher; doing it while the user is using it loses their place |
| A Play-style in-app update library | Only works for Play installs |

## Consequences

- The phone that has the debug build must uninstall it once (installed mini apps are lost); release-signed builds update each other from then on.
- The release key must be backed up: losing it means users must reinstall.
- New permissions `REQUEST_INSTALL_PACKAGES` and `UPDATE_PACKAGES_WITHOUT_USER_ACTION`; the first update asks the user to allow Kipkit to install apps.
- New `SEC-UPD-*` tests in `02-security.md`; spec in `specs/launcher-android.md` → Launcher updates.
