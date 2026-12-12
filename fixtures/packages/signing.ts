import { computeDigest, createSignature, SIGNATURE_PATH } from '@kipkit/manifest';

export type Files = Map<string, Uint8Array>;

const UNREADABLE_IDENTITY = { id: 'dev.kipkit.fixtures.unreadable', version: '0.0.0' };

/** Identity to sign with; fixtures with a broken manifest get a placeholder one. */
export function readIdentity(files: Files): { id: string; version: string } {
  try {
    const manifest = JSON.parse(Buffer.from(files.get('manifest.json') ?? '').toString('utf8')) as {
      id: string;
      version: string;
    };
    return { id: manifest.id, version: manifest.version };
  } catch {
    return UNREADABLE_IDENTITY;
  }
}

/** Adds `_kipkit/signature.json` signed by `seed`, as `kipkit pack` does. */
export function signFiles(files: Files, seed: Uint8Array): Files {
  const signature = createSignature(readIdentity(files), computeDigest(files), seed);
  return new Map([...files, [SIGNATURE_PATH, Buffer.from(JSON.stringify(signature))]]);
}
