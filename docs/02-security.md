# Security

**Status:** Normative · **Version:** 1.1 · **Last updated:** 2026-12-15

The launcher runs third-party code, often AI-generated, with access to native capabilities. Security is part of the architecture from day one. A single public incident (an app that steals data) can end trust in the project.

## Principles

1. **Deny by default.** Network, permissions, navigation, paths: what is not declared and granted does not exist.
2. **Defence in depth.** Every critical control has a second barrier (CSP + interception; schema + semantic rules; token + signature).
3. **Never trust input.** Packages, registry metadata, bridge messages and network responses are validated against a schema before use, in **every** component (CLI, launcher, backend).
4. **Authorship is proven by the signature, not the server.** See [`specs/signing.md`](specs/signing.md).
5. **Secrets never pass through the AI or sit on disk in clear text.**
6. **Every control has a `SEC-*` test.** A control without a test does not exist.

## Assets

| Asset | Where it lives |
| --- | --- |
| Each app's data (KV, IndexedDB, files) | User's device |
| Each app's secrets (third-party tokens) | Device Keystore / encrypted store |
| Author private keys | Author's OS keychain |
| Account tokens (future) | Author's OS keychain |
| User's trust in what they install | Review sheet + signature + TOFU |

## Threat actors

| Actor | Capability |
| --- | --- |
| Malicious author | Publishes an app with hostile code |
| Network attacker or compromised registry | Serves tampered metadata or packages |
| Content from an allowed domain | An API the app may reach returns hostile data |
| Another app in the launcher | Tries to read others' data or use their permissions |
| Prompt injection against the AI | Text in a web page, issue or package tries to make the agent publish, exfiltrate or use credentials |
| Token theft (future) | Someone obtains an account token |

## Trust boundaries

```mermaid
flowchart LR
  A["Package / registry\n(untrusted)"] -->|validation + signature| B["Installer"]
  C["App code\n(untrusted)"] -->|origin-scoped bridge + permissions| D["Host"]
  E["External network\n(untrusted)"] -->|CSP + interception| C
  F["Text the AI reads\n(untrusted)"] -->|closed targets, no credentials| G["MCP / CLI"]
```

## Threats and controls

| Threat | Controls | Tests |
| --- | --- | --- |
| Malicious zip: `../` paths, symlinks, compression bombs | Container rules ([`package-format.md`](specs/package-format.md)), atomic extraction | `SEC-PKG-*` |
| Spoofed package or update | Transport SHA-256, Ed25519 signature, TOFU, anti-downgrade, manifest identical to the reviewed one | `SEC-SIG-*`, `SEC-REG-*` |
| An app reads another app's data | Per-app origin, per-app KV and secrets, AAD in encryption | `SEC-RT-03`, `SEC-STO-01` |
| An app uses the bridge without permission or from another origin | Origin-scoped bridge, per-message origin check, permissions from the host registry | `SEC-RT-01..02`, `SEC-RT-13..16` |
| Data exfiltration | Network denied by default, CSP, interception, no service workers, WebRTC removed, speculative loading off, external navigation behind confirmation; [known limits](#network-egress-known-limits) | `SEC-RT-04..12`, `SEC-RT-26..29` |
| An app names a host it did not declare | Publish-time scan of every text file; registries re-check what they hold. A deterrent: the runtime above is the barrier; only load positions block, other mentions warn | `SEC-PKG-15`, `SEC-CLI-04` |
| Resource abuse (spam, battery) | Quotas and rate limits, task limits | `SEC-STO-02`, `SEC-BG-*` |
| An app steals another app's sign-in, or a login page is shown inside an app | Login only in the system browser; one session owned by the calling app; loopback on `127.0.0.1` for one request; `state` + PKCE in the app (RFC 8252 §8) | `SEC-RT-19..25` |
| Tampered launcher update | https feed and download, asset size and SHA-256 from the feed, package name, version and signing certificate checked before install; Android rejects another key | `SEC-UPD-*` |
| Phishing inside an app | Sheet with author, fingerprint and registry; app name always visible in the launcher | Manual UI review (release checklist) |
| Prompt injection against the agent | No credentials in MCP, closed targets, scoped paths, no arbitrary execution | `SEC-MCP-*`, `SEC-CLI-02` |
| Author key theft | Keychain only; encrypted export | `SEC-CLI-01` |
| Token theft (future) | Short audience-bound tokens, rotation with reuse detection, minimal scopes, signature required on top of the token | `SEC-AUTH-*` |

## Security decisions with trade-offs

- **CSP allows inline scripts and forbids `eval`.** Many AI-generated apps are a single HTML file with inline scripts. Here CSP mainly **controls network egress**, which stays closed. See [ADR 0006](adr/0006-csp-allows-inline-forbids-eval.md).
- **TOFU instead of a central authority.** Without a server there is no PKI. Cost: the first install trusts what the user sees. Mitigation: the sheet shows fingerprint and registry.
- **Classical signatures now, post-quantum where data is stored.** Ed25519 stays until a hybrid is needed (no record-now-break-later risk for signatures); validators fail closed on unknown algorithms. End-to-end encrypted data on a server uses hybrid ML-KEM from day one. See [`signing.md`](specs/signing.md) → Post-quantum migration and [`backend.md`](specs/backend.md).
- **No service workers in v1.** Some PWA templates lose compatibility in exchange for closing a network path that is hard to control.

## `SEC-*` test catalog

Each row is a mandatory test. The test name in code MUST start with its ID (`SEC-PKG-01: …`). Components: **T** = TS validator (CLI/MCP/backend), **A** = Android launcher, **W** = Windows launcher (phase 3), **B** = backend (phase 4).

### Package (`SEC-PKG`) — contract tests with fixtures

| ID | Case | Expected | Where |
| --- | --- | --- | --- |
| SEC-PKG-01 | Entry path `../evil.js` | `E_PKG_BAD_PATH`, nothing written outside the temp dir | T A B |
| SEC-PKG-02 | Absolute path `/etc/x` | `E_PKG_BAD_PATH` | T A B |
| SEC-PKG-03 | Path with `\` or `:` | `E_PKG_BAD_PATH` | T A B |
| SEC-PKG-04 | Symlink entry | `E_PKG_BAD_ENTRY` | T A B |
| SEC-PKG-05 | File with ratio > 100:1 | `E_PKG_ZIP_BOMB` | T A B |
| SEC-PKG-06 | Header claims small size but it inflates beyond 100 MiB | Cut during extraction, `E_PKG_TOO_LARGE` | T A B |
| SEC-PKG-07 | More than 5000 entries | `E_PKG_TOO_MANY_FILES` | T A B |
| SEC-PKG-08 | `A.js` and `a.js` | `E_PKG_DUPLICATE` | T A B |
| SEC-PKG-09 | Encrypted entry | `E_PKG_ENCRYPTED` | T A B |
| SEC-PKG-10 | Disallowed compression method | `E_PKG_COMPRESSION` | T A B |
| SEC-PKG-11 | Author file in `_kipkit/` | `E_PKG_BAD_PATH` | T A B |
| SEC-PKG-12 | Unknown permission in the manifest | `E_MANIFEST_INVALID` | T A B |
| SEC-PKG-13 | Failure halfway through install | No partial app or stray files remain | A W |
| SEC-PKG-14 | Automatic update that adds a permission or network host, is not newer, or has another app `id` | Not installed without the review sheet | A W |
| SEC-PKG-15 | A text file (HTML, JS, CSS, SVG, task script…) **loads** an `https`/`wss` host that `network.connect` does not declare (`fetch`, `WebSocket`, `src`, CSS `url()`, `<link href>`…); `kipkit validate`, `pack`, `publish` and both MCP `kipkit_validate` tools | `E_UNDECLARED_HOST` with file, line and host; nothing is packed or published. A host that is only mentioned (plain string, link or embed builder, OAuth endpoint, vendor docs, JSON) is a `W_UNDECLARED_HOST` warning and passes. Cleartext, namespaces, comments, links, placeholders and `example.*` hosts are allowed. A deterrent, publish-time only: launchers do not apply it | T B |

### Signature (`SEC-SIG`)

| ID | Case | Expected | Where |
| --- | --- | --- | --- |
| SEC-SIG-01 | No `signature.json` | `E_SIG_MISSING` | T A B |
| SEC-SIG-02 | One byte changed in a file | `E_SIG_DIGEST` | T A B |
| SEC-SIG-03 | Corrupt signature | `E_SIG_INVALID` | T A B |
| SEC-SIG-04 | Valid signature from another app (different `id`) | `E_SIG_INVALID` | T A B |
| SEC-SIG-05 | Version equal to or lower than installed | `E_DOWNGRADE` | A B |
| SEC-SIG-06 | Update signed with another key | `E_KEY_MISMATCH` | A B |
| SEC-SIG-07 | Valid rotation | Accepted and pin updated | A B |
| SEC-SIG-08 | Rotation signed by a key other than the pinned one | `E_KEY_MISMATCH` | A B |
| SEC-SIG-09 | Otherwise valid signature with an unknown `alg` (`ed25519+ml-dsa-65`) | `E_SIG_MISSING` (fail closed) | T A B |

### Registry (`SEC-REG`)

| ID | Case | Expected | Where |
| --- | --- | --- | --- |
| SEC-REG-01 | `http://` registry outside developer mode | Rejected | A |
| SEC-REG-02 | Redirect to `http://` | Rejected | A |
| SEC-REG-03 | Metadata larger than 64 KiB | Cut, error | A |
| SEC-REG-04 | Package larger than declared `size` | Download aborted | A |
| SEC-REG-05 | Package SHA-256 differs | `E_INTEGRITY` | A |
| SEC-REG-06 | Package manifest differs from the metadata copy | `E_METADATA_MISMATCH` | A |
| SEC-REG-07 | Code without registry | Resolved only against the default registry | A |
| SEC-REG-08 | Update with new permissions | Waits for consent | A |
| SEC-REG-09 | Catalog (`apps.json`) larger than 256 KiB or failing its schema | Not shown; installing still goes through the review sheet | A |

### Launcher update (`SEC-UPD`)

| ID | Case | Expected | Where |
| --- | --- | --- | --- |
| SEC-UPD-01 | Feed or APK on `http://`, or a redirect to `http://` | Rejected, nothing downloaded | A |
| SEC-UPD-02 | Feed over 1 MiB | Cut, error | A |
| SEC-UPD-03 | APK larger than the asset size, or SHA-256 differs from the `digest` | Download aborted, file deleted | A |
| SEC-UPD-04 | Release with no `digest`, a labelled tag, no `prerelease` field, an asset not named `kipkit.apk`, a draft, or a pre-release on a stable launcher; switching away from beta | Not offered; a downloaded beta is deleted | A |
| SEC-UPD-05 | APK with another package name, another signing certificate, a `versionName` other than the tag or a `versionCode` not higher | Not installed, file deleted | A |
| SEC-UPD-06 | Install failed, or the launcher starts after an update | No APK left in `cacheDir/launcher-update/` (a cancelled install keeps it for the banner) | A |

### Runtime (`SEC-RT`) — E2E or instrumented

| ID | Case | Expected | Where |
| --- | --- | --- | --- |
| SEC-RT-01 | An iframe or page from another origin looks for the bridge object | It does not exist | A W |
| SEC-RT-02 | Message from a different origin | Ignored | A W |
| SEC-RT-03 | App A reads app B's `localStorage`/KV/secrets | Impossible | A W |
| SEC-RT-04 | `fetch` to an undeclared domain | Blocked | A W |
| SEC-RT-05 | `WebSocket` to an undeclared domain | Blocked | A W |
| SEC-RT-06 | `<img>` from an undeclared domain | Blocked | A W |
| SEC-RT-07 | `eval` / `new Function` | Blocked by CSP | A W |
| SEC-RT-08 | Navigation to external `https` | Confirmation and system browser | A W |
| SEC-RT-09 | Navigation to `intent:`, `file:`, `content:`, `javascript:` | Blocked | A |
| SEC-RT-10 | Service worker registration | Fails | A W |
| SEC-RT-11 | Request to `/_kipkit/signature.json` or another reserved path | 404 | A W |
| SEC-RT-12 | Resource with encoded `..` (`%2e%2e`) | 404 | A W |
| SEC-RT-13 | Revoked permission | `E_PERMISSION_DENIED` | A W |
| SEC-RT-14 | Method whose permission is not declared | `E_PERMISSION_DENIED` | A W |
| SEC-RT-15 | Message > 1 MiB | Rejected | A W |
| SEC-RT-16 | Parameters outside the schema | `E_INVALID_ARGUMENT` | A W |
| SEC-RT-17 | Camera or microphone request | Denied | A W |
| SEC-RT-18 | `<input type=file>` without `files.read` | Denied | A W |
| SEC-RT-19 | `host.auth.open` without `auth` | `E_PERMISSION_DENIED`, nothing opened | A W |
| SEC-RT-20 | `host.auth.open` with `http:`, `javascript:`, `intent:`, `data:`, user info or an over-long URL | `E_INVALID_ARGUMENT`, nothing opened | A W |
| SEC-RT-21 | Callback (loopback or scheme) with no pending session, or after the session ended | Ignored | A W |
| SEC-RT-22 | Loopback server: request to another path, second request, connection from a non-loopback interface | 404 / closed / not reachable | A W |
| SEC-RT-23 | Second sign-in while one is pending; session past its timeout | `E_RATE_LIMITED`; `E_CANCELLED` and server closed | A W |
| SEC-RT-24 | Sign-in URL opened by the host | Custom Tab or system browser, never a WebView | A W |
| SEC-RT-25 | Callback whose `state` differs from the request (SDK helper) | Rejected, no code returned | SDK |
| SEC-RT-26 | Every data channel to an undeclared host (`fetch`, XHR, `sendBeacon`, `EventSource`, `WebSocket`, `WebTransport`, `<img>`/`srcset`/`<picture>`, `<video>`/`<audio>`/poster/`<track>`, CSS `url()`/`@import`/`@font-face`, `<script>`, `<link rel=stylesheet>`, `<object>`, `<embed>`, `<iframe>`, `<a ping>`, `<base>`, workers of every kind, `importScripts`, dynamic `import()`, sub-frames of `srcdoc` and `blob:`) | No connection reaches a listener owned by the test | A W |
| SEC-RT-27 | `<link rel=prefetch\|prerender\|modulepreload\|preload\|manifest\|icon>` and speculation rules to an undeclared host; speculative loading and attribution reporting in the WebView settings | No connection; both settings off | A |
| SEC-RT-28 | WebRTC: `RTCPeerConnection` and every `RTC*` constructor in the page, in workers and in `srcdoc` and sandboxed frames; a STUN server named by the page | Constructors absent; no UDP packet reaches the listener | A |
| SEC-RT-29 | `window.open`, `target=_blank`, `<meta http-equiv=refresh>`, `location` and a form post to an external `https` host | The page stays, the user is asked, no connection is made | A W |

### Network egress: known limits

What the controls above do **not** close, found when auditing every channel (2026-12-15). Each one needs a malicious or very careless author; none lets an app read another app's data.

| Channel | Why it is open | Mitigation today |
| --- | --- | --- |
| `<link rel=preconnect>` and `rel=dns-prefetch`, created by the page or in its HTML | The engine opens a socket (and resolves the name) without a request, so neither CSP nor `shouldInterceptRequest` sees it. A test with a listener showed `preconnect` connecting despite `connect-src 'self'` (WebView 158); `dns-prefetch` could not be observed. It can carry a few hundred bytes per hint in the host name | The publish-time scan flags every absolute host in a `<link>`; nothing at run time. A complete fix needs all WebView traffic routed through a launcher-side proxy (`ProxyController`), a new component that needs its own ADR |
| WebRTC in the initial empty window of a frame created by script (`document.createElement('iframe')`) | The document-start script that removes the constructors does not run there before the page can read `frame.contentWindow`; frames that load a document (`srcdoc`, sandboxed, `blob:`) are covered | None at run time. UDP cannot be filtered per app |
| `host.auth.open` (permission `auth`) | It opens any `https` URL in the system browser, so the app can put data in that URL. The user accepted "sign you in to other services" at install and sees the browser tab; the host is not checked against `network.connect` because sign-in pages (`accounts.google.com`) rarely are in it | Consent at install, one session at a time, foreground only, never a WebView |
| A declared host whose DNS name resolves to a private or loopback address | CSP and interception match names, not addresses (DNS rebinding reaches the local network without `network.lan`) | Needs a resolver hook the WebView does not offer; background `ctx.fetch` could check addresses (not done) |
| `<a href>` to an external site | By design: asks first, opens the system browser (SEC-RT-08) | Confirmation |

### Storage and background (`SEC-STO`, `SEC-BG`)

| ID | Case | Expected | Where |
| --- | --- | --- | --- |
| SEC-STO-01 | Copy a secret's ciphertext to another app | Does not decrypt (AAD) | A W |
| SEC-STO-02 | Exceed KV / secret count / schedule quota | `E_QUOTA_EXCEEDED` | A W |
| SEC-STO-03 | Clear the app's data | KV, secrets, schedules, web storage and files removed | A W |
| SEC-BG-01 | `ctx.fetch` to an undeclared domain, to `http`, with credentials in the URL, or a redirect to an undeclared domain | Rejected, nothing is contacted | A W |
| SEC-BG-02 | Task with an infinite loop, or one that waits forever | Killed at 30 s; memory over 32 MiB also fails the run | A W |
| SEC-BG-03 | 5 consecutive failures | Task disabled and user told | A W |
| SEC-BG-04 | More than 20 `notify` per hour (from the app and its tasks together) | `E_RATE_LIMITED` | A W |
| SEC-BG-05 | Task reads storage, or has globals beyond `ctx` (DOM, timers, `import` of other files); task of an app without `background` or `notifications` | Only its own app's keys; nothing else exists; `E_PERMISSION_DENIED` | A W |
| SEC-BG-06 | Uninstall an app that has tasks | Its queued work is cancelled; a run that still starts finds no app and does nothing | A W |

### CLI and MCP (`SEC-CLI`, `SEC-MCP`)

| ID | Case | Expected |
| --- | --- | --- |
| SEC-CLI-01 | After `kipkit keys new`, search the config and temp directories for key material | None found |
| SEC-CLI-02 | `kipkit publish --to` with an unconfigured target | `E_TARGET_UNKNOWN` |
| SEC-CLI-03 | `kipkit pack` twice on the same content | Byte-identical files |
| SEC-CLI-04 | `kipkit registry check` on a registry holding a package that differs from its metadata, or that loads an undeclared host | `E_INTEGRITY` / `E_UNDECLARED_HOST`, exit 1; with `--hosts warn` loaded hosts are only warnings; mentioned hosts are always warnings |
| SEC-MCP-01 | Static inspection of every tool input schema | No token, password or key fields |
| SEC-MCP-02 | Run every tool with a session and key present and scan the output | No secrets (`kipkit_pat_` patterns, tokens, private keys) |
| SEC-MCP-03 | `kipkit_publish` with an unconfigured target | `E_TARGET_UNKNOWN` |
| SEC-MCP-04 | Path outside the workspace, including via symlink | `E_PATH_OUTSIDE_WORKSPACE` |
| SEC-MCP-05 | Publish to a hosted registry without a session | `E_AUTH_REQUIRED` with the `kipkit login` hint |
| SEC-MCP-06 | Inspect stdout and stderr during a full session | stdout protocol only; stderr without secrets |
| SEC-MCP-R01 | Remote server: body over 1 MiB, declared or streamed without a length | `413`; the stream is cancelled at the cap |
| SEC-MCP-R02 | Remote `kipkit_validate` with over 200 files, a path over 256 characters or a file over 512 KiB | Tool error `E_INVALID_ARGUMENT` or schema rejection; no crash |
| SEC-MCP-R03 | Remote server run with `fetch` replaced by a failing stub, and inspection of its sources | No outbound request, no network API in the code |
| SEC-MCP-R04 | Remote tool input schemas, and every tool, prompt and resource output | No token, password or key fields; no secret patterns |
| SEC-MCP-R05 | Remote server with the console spied while handling content and malformed requests | Nothing logged; errors do not echo submitted content |
| SEC-MCP-R06 | Remote HTTP surface: preflight, `GET`/`DELETE`/`PUT` on `/mcp`, unknown path, malformed JSON | `204` without credentials, `405`, `404`, `400`; CORS allows `POST, OPTIONS` only |
| SEC-MCP-R07 | Remote tool list and sources | Exactly `kipkit_docs`, `kipkit_scaffold`, `kipkit_validate`, all read-only and closed-world; no disk, signing or publish code |
| SEC-MCP-R08 | Two independent requests without `initialize` | Both answered, no `Mcp-Session-Id` |

### Rooms server of the Last Card sample app (`SEC-CARDS`)

| ID | Case | Expected |
| --- | --- | --- |
| SEC-CARDS-01 | Everything the server sends to one phone during a round | No card held by somebody else, no order of the deck, no seat token |
| SEC-CARDS-02 | Move out of turn, with a card not held, against the rules, or an unknown action | Refused; the game does not change |
| SEC-CARDS-03 | Come back to a seat without its token, or with the token of a seat that was left | A new seat, never the old one |
| SEC-CARDS-04 | Malformed, oversized or unknown message; control characters or a very long name | Ignored; the name is cleaned and cut |
| SEC-CARDS-05 | Seventh player; room left empty or idle | `room-full`; the room is deleted |

### Authentication (`SEC-AUTH`, phase 4)

| ID | Case | Expected |
| --- | --- | --- |
| SEC-AUTH-01 | Reuse an already-rotated refresh token | Family revoked, user alerted |
| SEC-AUTH-02 | Token with another registry's audience | 401 |
| SEC-AUTH-03 | Publish with a valid token and a package signed by an unregistered key | 403 |
| SEC-AUTH-04 | Use `apps:publish` to delete | 403 |
| SEC-AUTH-05 | Burst of login or publish attempts | 429 |
| SEC-AUTH-06 | Inspect the PAT table | Hashes only |

## Manual review per release

Before every release that reaches external users:

- [ ] All applicable `SEC-*` green.
- [ ] Review the install sheet with an app requesting every permission: is it understandable without technical knowledge?
- [ ] Dependencies updated with no known vulnerabilities (`pnpm audit`, Gradle dependency check).
- [ ] WebView settings checked against `launcher-android.md`.
- [ ] `CHANGELOG` marks any security change.

## Reporting vulnerabilities

[`SECURITY.md`](../SECURITY.md) at the repository root is the public policy: private reports through GitHub private vulnerability reporting or contact@kipkit.dev, acknowledgement within 7 days, only the latest release supported during the alpha.
