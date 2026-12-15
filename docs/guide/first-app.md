---
title: Your first app
section: Start
order: 3
description: Create, validate, pack, serve, install on your phone and publish a Kipkit app in about five minutes.
---

# Your first app

This takes about five minutes. You need Node.js 24 or newer, [pnpm](https://pnpm.io), and the Kipkit launcher on an Android phone ([install it](install.md)).

> **About the commands.** Today the CLI runs from a clone of the [repository](https://github.com/kipkit/kipkit): `pnpm kipkit <command>`. This guide writes `kipkit <command>` for short. Every command is in the [CLI reference](reference/cli.md).

## 1. Get the CLI

```sh
git clone https://github.com/kipkit/kipkit.git
cd kipkit
corepack enable pnpm
pnpm install
pnpm kipkit doctor     # checks Node, your author key, targets, adb and tailscale
```

## 2. Create your author key (once)

```sh
pnpm kipkit keys new
```

The private key goes to your operating system's keychain and never to a file. Every package you publish is signed with it, and the launcher only accepts updates signed by the same key. Back it up with `kipkit keys export backup.json` (you choose a passphrase). More in [Signing and author keys](concepts/signing.md).

## 3. Create the app

```sh
pnpm kipkit new my-app --name "My App" --id dev.me.my-app
```

You get a folder with `manifest.json`, `index.html`, an icon and a copy of the SDK in `kipkit-sdk/`. It is plain HTML, CSS and JavaScript with no build step.

## 4. Edit it

Open `my-app/index.html` and change it. To use the SDK:

```js
import { host } from './kipkit-sdk/index.js';

if (host.has('notify')) {
  await host.notify({ title: 'Hello', body: 'My first Kipkit app' });
}
```

Declare only what the app needs in `manifest.json`: here the `notifications` permission, which `kipkit new` already adds. Anything not declared does not exist for the app. See [Apps and the manifest](concepts/apps-and-manifest.md).

## 5. Validate and pack

```sh
pnpm kipkit validate my-app
pnpm kipkit pack my-app          # optional: writes dev.me.my-app-0.1.0.kip, signed with your key
```

`validate` lists every problem in the folder with its error code. `publish` packs for you, so `pack` is only needed when you want the `.kip` file itself.

## 6. Make a registry on your PC and publish to it

A registry is a folder of static files. Create one and tell the CLI it is an allowed place to publish:

```sh
pnpm kipkit registry init my-registry --name "My registry"
pnpm kipkit targets add local my-registry
pnpm kipkit publish my-app --to local
```

`publish` prints the app's **code** (for example `K7Q-2XM`). It is stable across versions.

## 7. Serve it and install on your phone

```sh
pnpm kipkit serve --target local
```

This serves the registry on `127.0.0.1:8787` and prints a QR. To reach your PC from the phone:

- **USB:** run `adb reverse tcp:8787 tcp:8787`, turn on **Developer mode** in the launcher's Settings (it allows `http://127.0.0.1`), then open `http://127.0.0.1:8787/i/K7Q2XM` on the phone.
- **Anywhere, over HTTPS:** `tailscale serve --bg 8787` gives you `https://<pc>.<tailnet>.ts.net`; then a code works as `K7Q2XM@<pc>.<tailnet>.ts.net`.

Check the app page, tap Install, and your app is in the grid. Change something, raise `version` in `manifest.json`, publish again, and the launcher offers the update.

## 8. Publish for other people

Anyone can host a registry for free, because it is only static files. Point a target at a folder you deploy to a static host, and give it its public address:

```sh
pnpm kipkit registry init public-registry --name "My apps"
pnpm kipkit targets add public public-registry --url https://my-name.github.io/my-registry
pnpm kipkit publish my-app --to public
```

Now `publish` also prints a link and a QR that anyone can open. Push the folder to GitHub Pages (or any host) after each publish. [Registries](concepts/registries.md) explains the free options.

## Next

- Learn what each [permission](concepts/permissions.md) does and how the [network allowlist](concepts/network.md) works.
- Read the [SDK overview](develop/sdk.md).
- Copy one of the [sample apps](reference/examples.md).
- Or let your AI do steps 3 to 6: [Build apps with AI](develop/with-ai.md).
