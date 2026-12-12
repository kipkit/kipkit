# kipkit launcher (Android)

The Android app that installs and runs kipkit mini apps. Specification: [`../docs/specs/launcher-android.md`](../docs/specs/launcher-android.md).

## Modules

| Module | Content |
| --- | --- |
| `:core-package` | ZIP and manifest validation, safe extraction, digest and signature (pure Kotlin/JVM) |
| `:core-registry` | Reference parsing, registry client, metadata validation (pure Kotlin/JVM) |
| `:storage` | Room, Keystore, KV, secrets (Android library) |
| `:runtime` | WebView, resource server, CSP, bridge, navigation (Android library) |
| `:app` | Compose UI: app grid, installer, settings, developer mode (Android application) |

## Requirements

- JDK 17
- Android SDK, located through `local.properties` (`sdk.dir=...`, git-ignored) or the `ANDROID_HOME` environment variable

## Commands

```
./gradlew test
./gradlew assembleDebug
./gradlew ktlintCheck
```
