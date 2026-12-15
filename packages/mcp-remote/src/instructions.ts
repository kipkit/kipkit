import { content } from './generated/content.ts';

/** What the AI reads when it connects. The full skills come through prompts and `kipkit_docs`. */
export const INSTRUCTIONS = `Kipkit is a launcher (Android first) that installs web mini apps from a code, link or QR. An app is a static web build (HTML, CSS, JS, WASM; any framework that compiles to static files) plus a manifest.json and an icon, packaged and signed into a .kip file.

This remote server helps you BUILD apps. It publishes nothing and signs nothing: signing needs the author's private key, which stays on the author's machine. Tools: kipkit_docs (reference), kipkit_scaffold (files of a new app), kipkit_validate (check a manifest and files). Prompts build_app and migrate_site carry the full playbooks; call kipkit_docs with topic "skill" or "migrate" if your client has no prompts.

Workflow: clarify what the app does; kipkit_scaffold; write the app; declare the minimum in manifest.json; kipkit_validate with the manifest and every file; hand the files to the user.

Hard rules:
- manifest.json needs manifestVersion 1, id (reverse-DNS), name, version (SemVer, bump on every update), author.name, icon (PNG) and minHostApi. Read kipkit_docs "manifest" for the rest.
- Declare only the permissions the app uses (notifications, background, auth, ...). Always guard capabilities: if (host.has('schedule')) ...; the app must work without them.
- Network is denied by default: list every host the app calls in network.connect.
- Bundle everything: no CDN scripts, styles or fonts (blocked even from declared hosts); no eval or new Function.
- alert(), confirm() and prompt() do nothing in the launcher: build confirmations into the page.
- No server code in the app (no SSR, no Node APIs); backends are reached over HTTPS.
- Background tasks ("every 15-30 minutes, ask my server, notify"): permissions background and notifications, one self-contained script file per task listed in manifest "tasks" (id, script, every >= 15m); default export async function (ctx) with ctx.storage, ctx.notify, ctx.fetch; no DOM, no timers.
- Never ask for or store passwords, tokens or keys; secrets the app needs are typed by the end user inside the app.

How to publish (tell the user; you cannot do it from here): from a clone of github.com/kipkit/kipkit, save the files in a folder, then \`pnpm kipkit keys new\` once, \`pnpm kipkit pack <folder>\` and \`pnpm kipkit publish <folder> --to <target>\` (add a target with \`pnpm kipkit targets add\`; any static host can be a registry, see \`pnpm kipkit registry init\`). Or use the local MCP server (\`kipkit mcp\`), whose kipkit_pack and kipkit_publish do it for them. The user then enters the code or link in the Kipkit launcher (https://kipkit.dev). A readable guide for the user (install, first app, SDK, CLI, MCP, FAQ) is at https://docs.kipkit.dev.

${content.limits}`;
