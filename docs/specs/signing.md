# Package signing and author keys

**Status:** Draft · **Version:** 1.2 · **Last updated:** 2026-12-12
**Depends on:** [`package-format.md`](package-format.md) · **ADR:** [`0004`](../adr/0004-author-signature-independent-of-account.md)

## Principle

An author's identity is their **Ed25519 key**, not their account or registry. So neither a compromised registry nor a malicious server can publish a fake update of an installed app: the launcher only accepts versions signed with the key pinned at first install.

Every installable package MUST be signed. `kipkit pack` always signs.

## Author key

- Generated with `kipkit keys new` (Ed25519).
- The private key lives **only** in the OS secure store (macOS Keychain, Windows Credential Manager, Linux Secret Service). NEVER in a text file, persistent environment variable or repository.
- Backup: `kipkit keys export` produces a passphrase-encrypted file (scrypt + XChaCha20-Poly1305). If the key is lost without a backup, published apps cannot be updated; users must reinstall after an "author changed" warning.
- Keychain entry: service `kipkit`, account `author-key:{publicKey}`, value the 32-byte Ed25519 seed as base64url.
- Public identifier: `publicKey` as unpadded base64url (43 chars).
- Human fingerprint: first 16 Base32 chars of SHA-256 of the public key, in groups of 4 (`ABCD-EFGH-JKMN-PQRS`). This is what the review sheet shows.

### Author key backup file

```json
{
  "v": 1, "kind": "kipkit-author-key", "publicKey": "…43 chars…",
  "kdf": { "name": "scrypt", "N": 131072, "r": 8, "p": 1, "salt": "…16 bytes base64url…" },
  "cipher": { "name": "xchacha20-poly1305", "nonce": "…24 bytes base64url…" },
  "ciphertext": "…seed + tag, base64url…"
}
```

The key is scrypt of the NFC passphrase (minimum 8 characters); the AAD is the `publicKey` string, so a ciphertext cannot be relabelled. Import checks that the decrypted seed derives `publicKey`.

## Digest computation

1. Take every file in the package except those under `_kipkit/`.
2. For each one, a line: `path` + `\t` + lowercase hex SHA-256 of the content + `\n`.
3. Sort lines by path (UTF-8 bytes).
4. `digest` = SHA-256 of the concatenation, lowercase hex.

## Signed message

```
kipkit-signature-v1\n{id}\n{version}\n{digest}
```

Including `id` and `version` prevents reusing a valid signature for another app or another version (substitution and downgrade attacks).

## `_kipkit/signature.json`

```json
{ "v": 1, "alg": "ed25519", "publicKey": "…43 chars…", "digest": "…64 hex…", "sig": "…86 chars base64url…" }
```

The same object is copied into the registry metadata (`signature`).

## Verification (launcher and backend)

1. `signature.json` exists and is valid (`E_SIG_MISSING`).
2. Recompute `digest` and compare (`E_SIG_DIGEST`).
3. Verify the Ed25519 signature over the message with `publicKey` (`E_SIG_INVALID`).
4. **TOFU:** if the app is not installed, pin `id → publicKey`. If it is, `publicKey` MUST match the pin or come with a valid rotation (`E_KEY_MISMATCH`).
5. `version` MUST be greater than the installed one (`E_DOWNGRADE`).

The registry metadata signature is informational: the one inside the package is authoritative.

## Key rotation

To change keys without losing users, the author publishes a version including `_kipkit/rotation.json`:

```json
{ "v": 1, "from": "…old key…", "to": "…new key…", "sig": "…signature by the OLD key…" }
```

Message signed by the old key: `kipkit-rotation-v1\n{id}\n{to}`. The package itself is signed with the new key. The launcher accepts the change if the rotation is valid and `from` equals the pinned key, then updates the pin.

## Post-quantum migration (reserved, not implemented)

Ed25519 is not quantum-resistant, but a signature is only at risk once a large quantum computer exists: there is no "record now, break later" attack on signatures. The migration is therefore planned, not urgent.

- Validators MUST reject any `v`/`alg` they do not implement. Such a file fails step 1 of Verification (`E_SIG_MISSING`: missing or not understood); the version bump MAY add a dedicated code so the launcher can say "update the launcher". Today only `"v": 1, "alg": "ed25519"` is accepted, so old launchers fail closed on new packages instead of skipping the check.
- **Reserved:** `"alg": "ed25519+ml-dsa-65"`, a hybrid signature over the same signed message. `publicKey` and `sig` become objects with one value per algorithm, and the package is valid only if **both** verify. The fingerprint is computed over the concatenation of both public keys.
- Moving an installed app to a hybrid key uses the existing rotation (`kipkit-rotation-v1`), signed by the pinned Ed25519 key.
- Before implementing: an ADR, a bump of `v`, new contract fixtures (valid hybrid, one half invalid, unknown `alg`) and the `registry-app` schema updated.

## Future (hosted mode)

The backend MAY attest the account ↔ key link (an account registers its public keys) to show "Verified author" with the account name. It is an extra trust layer; key TOFU stays mandatory.
