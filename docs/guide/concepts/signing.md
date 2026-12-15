---
title: Signing and author keys
section: Concepts
order: 4
description: How Kipkit packages are signed, why only you can update your app, and how to back up or rotate your key.
---

# Signing and author keys

Every installable package is signed with an **Ed25519 key** that you own. The key, not an account or a registry, is your identity as an author.

## Why it matters

The first time a user installs your app, the launcher **pins** your key to the app's id ("trust on first use"). From then on:

- An update must be signed by the same key, or it is rejected with `E_KEY_MISMATCH`.
- An update must have a greater version, or it is rejected with `E_DOWNGRADE`.
- The signature covers every file plus the app id and version, so a signature cannot be moved to another app or an older version.

So even a hacked registry cannot push a fake update of your app: it does not have your private key.

## Your key

```sh
kipkit keys new                       # create the key
kipkit keys list                      # fingerprints only
kipkit keys export backup.json        # passphrase-encrypted backup
kipkit keys import backup.json        # restore on another machine
```

- The private key lives **only** in your operating system's secure store (Windows Credential Manager, macOS Keychain, Linux Secret Service). Never in a file, an environment variable or the repository.
- The fingerprint, like `ABCD-EFGH-JKMN-PQRS`, is what the review sheet shows as "Author key".
- **Back it up.** If you lose the key without a backup you cannot update your published apps; users would have to reinstall them after an "author changed" warning.
- Tools that act for you (an AI, the MCP server) never see the key. They can only ask the CLI to sign.

## Changing keys

Key rotation lets you move to a new key without losing users: you publish a version that carries a rotation statement signed by the **old** key and is itself signed by the new one. `kipkit keys rotate` is planned for a later phase; the launcher already understands rotations.

## Details

The signed message, the digest and the verification steps are in [`docs/specs/signing.md`](https://github.com/kipkit/kipkit/blob/main/docs/specs/signing.md).
