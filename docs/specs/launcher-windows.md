# Windows launcher

**Status:** Draft · **Version:** 0 · **Last updated:** 2026-12-12
**Depends on:** [`launcher-android.md`](launcher-android.md) (reference behaviour)

> Phase 3. **Reopened by [ADR 0012](../adr/0012-app-backends-on-desktop-android-alpha-first.md):** the desktop launcher must run on Windows and Linux and host app backends, so the C# + WinUI choice below is no longer settled. This draft only fixes how Android decisions translate. Observable behaviour MUST match Android; any difference is documented here.

| Aspect | Android | Windows |
| --- | --- | --- |
| Language and UI | Kotlin + Compose | C# + WinUI 3 (or WPF if WinUI causes trouble) |
| Web engine | System WebView | WebView2 Evergreen (ships with Windows 11; deployed to almost all Windows 10) |
| Resource server | `WebViewAssetLoader` | `WebResourceRequested` on `https://{label}.kipkit.invalid/*` (not folder mapping, because CSP headers must be added) |
| Bridge | Origin-scoped `addWebMessageListener` | `chrome.webview.postMessage` + `WebMessageReceived`, checking `Source` on every message |
| Extra isolation | Per-app profile if available | Per-app WebView2 profile |
| Secrets | Android Keystore | DPAPI (`ProtectedData`, user scope) or `PasswordVault` |
| Notifications | Channel per app | `AppNotificationManager` (Windows App SDK) |
| Tasks | WorkManager + QuickJS | Tray process + Task Scheduler as backup; QuickJS or ClearScript (decide via ADR) |
| Links | `kipkit://`, App Links | Registered `kipkit:` protocol; `.kip` file association |
| Distribution | Play, APK, F-Droid | MSIX / winget / signed installer |

Before moving to Normative: pick the task JS engine, verify CSP behaviour via `WebResourceRequested` in WebView2, and define start-with-session behaviour.
