# 0012. App backends run on the desktop launcher; Android ships a frontend-only alpha first

**Status:** Accepted · **Date:** 2026-12-14

## Context

Real tools built by developers and company staff with AI (a Jira dashboard with a Python backend, a Node tool that replays a client's configuration scripts against a fake SQLite) are frontend + backend + database. Packaging only the frontend does not migrate them. Running Python or Node backends inside an Android app is possible only in reduced forms (WebAssembly, Pyodide), with real cost in size and start time. These tools are used on a computer, and the more complex a tool is, the less anyone wants it on a phone.

## Decision

- **App backends (an app part that runs Node, Python or other server code next to the frontend) belong to the desktop launcher.** The desktop launcher targets **Windows and Linux**. **macOS is out of scope** for now (store and signing constraints).
- **Android stays frontend-only** (static files, WebAssembly, the SDK) and ships first as a public **alpha**: what exists today plus visual identity, release signing and the items in `docs/STATUS.md`.
- Remote push and background tasks on Android are designed later, after the alpha, and MUST reuse whatever app-part model the desktop backend defines rather than add a separate one.

## Alternatives considered

| Alternative | Why not |
| --- | --- |
| Backends on Android first (JS runtime + Pyodide) | Large effort for the case users need least on a phone; delays the alpha |
| Hosted backends (Kipkit cloud) now | Needs accounts, billing and operations (phase 4); does not help local company tools |
| Frontend only everywhere | Leaves out the tools that make the product worth using at work |

## Consequences

- `docs/05-roadmap.md`: phase 3 becomes the desktop launcher (Windows + Linux) with app backends.
- `docs/specs/launcher-windows.md`: its C# + WinUI 3 choice is reopened, because the desktop launcher must also run on Linux; decide the stack in a new ADR before phase 3 starts.
- The manifest and package format will need a backend part; it is designed with the desktop launcher, and Android MUST refuse or ignore it with a clear "needs Kipkit for desktop" message.
- Marketing and the landing page present Android as the phone companion for light tools, and desktop as the home of full tools.
