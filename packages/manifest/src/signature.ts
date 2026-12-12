import {
  createHash,
  createPrivateKey,
  createPublicKey,
  sign,
  verify,
  type KeyObject,
} from 'node:crypto';
import { encodeBase32 } from './base32.ts';
import { isReservedPath } from './paths.ts';
import { fail, ok, type Result } from './result.ts';

// docs/specs/signing.md
export const SIGNATURE_PATH = '_kipkit/signature.json';
const PUBLIC_KEY_BYTES = 32;
const SIGNATURE_BYTES = 64;
const FINGERPRINT_CHARACTERS = 16;
const FINGERPRINT_GROUP = 4;

/** Content of `_kipkit/signature.json`, also copied into registry metadata. */
export interface PackageSignature {
  v: 1;
  alg: 'ed25519';
  publicKey: string;
  digest: string;
  sig: string;
}

export function sha256Hex(content: Uint8Array): string {
  return createHash('sha256').update(content).digest('hex');
}

function compareUtf8(left: string, right: string): number {
  return Buffer.compare(Buffer.from(left, 'utf8'), Buffer.from(right, 'utf8'));
}

/** Digest over every file outside `_kipkit/`. docs/specs/signing.md#digest-computation */
export function computeDigest(files: ReadonlyMap<string, Uint8Array>): string {
  const lines = [...files.keys()]
    .filter((path) => !isReservedPath(path))
    .sort(compareUtf8)
    .map((path) => `${path}\t${sha256Hex(files.get(path) ?? new Uint8Array())}\n`);
  return sha256Hex(Buffer.from(lines.join(''), 'utf8'));
}

export function signedMessage(id: string, version: string, digest: string): Buffer {
  return Buffer.from(`kipkit-signature-v1\n${id}\n${version}\n${digest}`, 'utf8');
}

function decodeBase64Url(value: string, expectedBytes: number): Buffer | undefined {
  const decoded = Buffer.from(value, 'base64url');
  const isCanonical = decoded.length === expectedBytes && decoded.toString('base64url') === value;
  return isCanonical ? decoded : undefined;
}

function publicKeyObject(publicKey: string): KeyObject | undefined {
  if (decodeBase64Url(publicKey, PUBLIC_KEY_BYTES) === undefined) return undefined;
  try {
    return createPublicKey({ key: { kty: 'OKP', crv: 'Ed25519', x: publicKey }, format: 'jwk' });
  } catch {
    return undefined;
  }
}

/** Human fingerprint of an author public key: `ABCD-EFGH-JKMN-PQRS`. */
export function fingerprint(publicKey: string): string {
  const hash = createHash('sha256').update(Buffer.from(publicKey, 'base64url')).digest();
  const characters = encodeBase32(hash).slice(0, FINGERPRINT_CHARACTERS);
  const groups = characters.match(new RegExp(`.{${String(FINGERPRINT_GROUP)}}`, 'g')) ?? [];
  return groups.join('-');
}

/** Parses `_kipkit/signature.json`; anything malformed counts as missing. */
export function parseSignature(content: Uint8Array | undefined): Result<PackageSignature> {
  const missing = fail('E_SIG_MISSING', 'Missing or malformed _kipkit/signature.json');
  if (content === undefined) return missing;
  let parsed: unknown;
  try {
    parsed = JSON.parse(new TextDecoder('utf-8', { fatal: true, ignoreBOM: true }).decode(content));
  } catch {
    return missing;
  }
  return isPackageSignature(parsed) ? ok(parsed) : missing;
}

function isPackageSignature(value: unknown): value is PackageSignature {
  if (typeof value !== 'object' || value === null) return false;
  const fields = value as Record<string, unknown>;
  return (
    fields['v'] === 1 &&
    fields['alg'] === 'ed25519' &&
    typeof fields['publicKey'] === 'string' &&
    /^[A-Za-z0-9_-]{43}$/.test(fields['publicKey']) &&
    typeof fields['digest'] === 'string' &&
    /^[0-9a-f]{64}$/.test(fields['digest']) &&
    typeof fields['sig'] === 'string' &&
    /^[A-Za-z0-9_-]{86}$/.test(fields['sig'])
  );
}

/** Verification steps 2 and 3 of docs/specs/signing.md#verification-launcher-and-backend. */
export function verifySignature(
  signature: PackageSignature,
  manifest: { id: string; version: string },
  digest: string,
): Result<PackageSignature> {
  if (signature.digest !== digest)
    return fail('E_SIG_DIGEST', 'Package content does not match the signed digest');
  const key = publicKeyObject(signature.publicKey);
  const sig = decodeBase64Url(signature.sig, SIGNATURE_BYTES);
  const message = signedMessage(manifest.id, manifest.version, digest);
  if (key === undefined || sig === undefined || !verify(null, message, key, sig)) {
    return fail('E_SIG_INVALID', 'Signature does not verify for this app and version');
  }
  return ok(signature);
}

/** Signs a package digest with an Ed25519 private key given as its 32-byte seed. */
export function createSignature(
  manifest: { id: string; version: string },
  digest: string,
  privateKeySeed: Uint8Array,
): PackageSignature {
  const privateKey = privateKeyFromSeed(privateKeySeed);
  const sig = sign(null, signedMessage(manifest.id, manifest.version, digest), privateKey);
  return {
    v: 1,
    alg: 'ed25519',
    publicKey: publicKeyOf(privateKey),
    digest,
    sig: sig.toString('base64url'),
  };
}

// RFC 8410 PKCS#8 prefix for an Ed25519 private key seed
const PKCS8_ED25519_PREFIX = Buffer.from('302e020100300506032b657004220420', 'hex');

function privateKeyFromSeed(seed: Uint8Array): KeyObject {
  return createPrivateKey({
    key: Buffer.concat([PKCS8_ED25519_PREFIX, seed]),
    format: 'der',
    type: 'pkcs8',
  });
}

function publicKeyOf(privateKey: KeyObject): string {
  const jwk = createPublicKey(privateKey).export({ format: 'jwk' });
  if (typeof jwk.x !== 'string') throw new Error('Ed25519 key without public component');
  return jwk.x;
}

/** Public key (base64url) for a 32-byte Ed25519 seed. */
export function publicKeyFromSeed(seed: Uint8Array): string {
  return publicKeyOf(privateKeyFromSeed(seed));
}
