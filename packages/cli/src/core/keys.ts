import { randomBytes, scryptSync } from 'node:crypto';
import { xchacha20poly1305 } from '@noble/ciphers/chacha.js';
import { fingerprint, publicKeyFromSeed } from '@kipkit/manifest';
import { loadConfig, saveConfig, type AuthorKeyInfo } from './config.ts';
import type { CoreContext } from './context.ts';
import { CoreError } from './errors.ts';

// docs/specs/signing.md#author-key
const SEED_BYTES = 32;
const SALT_BYTES = 16;
const NONCE_BYTES = 24;
const MIN_PASSPHRASE_LENGTH = 8;
const SCRYPT = { N: 2 ** 17, r: 8, p: 1, maxmem: 256 * 1024 * 1024 } as const;
const KEY_BYTES = 32;

/** `kipkit keys export` file. docs/specs/signing.md#author-key-backup-file */
interface KeyBackup {
  v: 1;
  kind: 'kipkit-author-key';
  publicKey: string;
  kdf: { name: 'scrypt'; N: number; r: number; p: number; salt: string };
  cipher: { name: 'xchacha20-poly1305'; nonce: string };
  ciphertext: string;
}

export interface AuthorKeyListing extends AuthorKeyInfo {
  isDefault: boolean;
}

function account(publicKey: string): string {
  return `author-key:${publicKey}`;
}

async function rememberKey(context: CoreContext, seed: Uint8Array): Promise<AuthorKeyInfo> {
  const publicKey = publicKeyFromSeed(seed);
  context.secrets.set(account(publicKey), Buffer.from(seed).toString('base64url'));
  const config = await loadConfig(context.configDir);
  const info = {
    publicKey,
    fingerprint: fingerprint(publicKey),
    createdAt: new Date().toISOString(),
  };
  const others = config.authorKeys.filter((key) => key.publicKey !== publicKey);
  await saveConfig(context.configDir, {
    ...config,
    authorKeys: [...others, info],
    defaultKey: config.defaultKey ?? publicKey,
  });
  return info;
}

/** Generates an Ed25519 author key and stores the private half in the keychain only. */
export async function createAuthorKey(context: CoreContext): Promise<AuthorKeyInfo> {
  return rememberKey(context, randomBytes(SEED_BYTES));
}

export async function listAuthorKeys(context: CoreContext): Promise<AuthorKeyListing[]> {
  const config = await loadConfig(context.configDir);
  return config.authorKeys.map((key) => ({
    ...key,
    isDefault: key.publicKey === config.defaultKey,
  }));
}

async function findKey(context: CoreContext, selector?: string): Promise<AuthorKeyInfo> {
  const config = await loadConfig(context.configDir);
  const wanted = selector ?? config.defaultKey;
  const key = config.authorKeys.find((candidate) =>
    [candidate.publicKey, candidate.fingerprint].includes(wanted ?? ''),
  );
  if (key === undefined) {
    throw new CoreError('E_NO_AUTHOR_KEY', 'No author key found', {
      hint: 'Run `kipkit keys new` first',
    });
  }
  return key;
}

/** Loads the signing seed of the default key, or of the key with that fingerprint or public key. */
export async function loadSigningKey(
  context: CoreContext,
  selector?: string,
): Promise<{ info: AuthorKeyInfo; seed: Uint8Array }> {
  const info = await findKey(context, selector);
  const stored = context.secrets.get(account(info.publicKey));
  if (stored === undefined) {
    throw new CoreError('E_NO_AUTHOR_KEY', `Key ${info.fingerprint} is not in the keychain`, {
      hint: 'Import a backup with `kipkit keys import`',
    });
  }
  return { info, seed: Buffer.from(stored, 'base64url') };
}

function deriveKey(passphrase: string, salt: Uint8Array): Uint8Array {
  if (passphrase.length < MIN_PASSPHRASE_LENGTH) {
    throw new CoreError('E_INVALID_ARGUMENT', 'The passphrase must have at least 8 characters');
  }
  return scryptSync(passphrase.normalize('NFC'), salt, KEY_BYTES, SCRYPT);
}

/** Encrypts the key with a passphrase (scrypt + XChaCha20-Poly1305) for backup. */
export async function exportAuthorKey(
  context: CoreContext,
  passphrase: string,
  selector?: string,
): Promise<string> {
  const { info, seed } = await loadSigningKey(context, selector);
  const salt = randomBytes(SALT_BYTES);
  const nonce = randomBytes(NONCE_BYTES);
  const cipher = xchacha20poly1305(deriveKey(passphrase, salt), nonce, Buffer.from(info.publicKey));
  const backup: KeyBackup = {
    v: 1,
    kind: 'kipkit-author-key',
    publicKey: info.publicKey,
    kdf: {
      name: 'scrypt',
      N: SCRYPT.N,
      r: SCRYPT.r,
      p: SCRYPT.p,
      salt: salt.toString('base64url'),
    },
    cipher: { name: 'xchacha20-poly1305', nonce: nonce.toString('base64url') },
    ciphertext: Buffer.from(cipher.encrypt(seed)).toString('base64url'),
  };
  return `${JSON.stringify(backup, null, 2)}\n`;
}

function parseBackup(content: string): KeyBackup {
  const backup = JSON.parse(content) as Partial<KeyBackup>;
  const isBackup =
    backup.v === 1 &&
    backup.kind === 'kipkit-author-key' &&
    backup.kdf?.name === 'scrypt' &&
    backup.cipher?.name === 'xchacha20-poly1305' &&
    typeof backup.ciphertext === 'string';
  if (!isBackup) throw new CoreError('E_INVALID_ARGUMENT', 'Not a kipkit author key backup');
  return backup as KeyBackup;
}

function decryptBackup(backup: KeyBackup, passphrase: string): Uint8Array {
  const { N, r, p } = backup.kdf;
  if (N !== SCRYPT.N || r !== SCRYPT.r || p !== SCRYPT.p) {
    throw new CoreError('E_INVALID_ARGUMENT', 'Unsupported key derivation parameters');
  }
  const key = deriveKey(passphrase, Buffer.from(backup.kdf.salt, 'base64url'));
  const nonce = Buffer.from(backup.cipher.nonce, 'base64url');
  try {
    const cipher = xchacha20poly1305(key, nonce, Buffer.from(backup.publicKey));
    return cipher.decrypt(Buffer.from(backup.ciphertext, 'base64url'));
  } catch {
    throw new CoreError('E_INVALID_ARGUMENT', 'Wrong passphrase or damaged backup');
  }
}

/** Restores a backup into the keychain. */
export async function importAuthorKey(
  context: CoreContext,
  content: string,
  passphrase: string,
): Promise<AuthorKeyInfo> {
  const backup = parseBackup(content);
  const seed = decryptBackup(backup, passphrase);
  if (publicKeyFromSeed(seed) !== backup.publicKey) {
    throw new CoreError('E_INVALID_ARGUMENT', 'Backup public key does not match its private key');
  }
  return rememberKey(context, seed);
}
