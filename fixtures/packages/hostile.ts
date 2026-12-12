import {
  computeDigest,
  createSignature,
  encodeZip,
  fileEntry,
  packFiles,
  SIGNATURE_PATH,
  type RawZipEntry,
} from '@kipkit/manifest';
import { readIdentity, signFiles, type Files } from './signing.ts';

// Hostile ZIPs cannot live as folders, so they are built byte by byte (docs/03-testing.md).
interface HostileInput {
  base: Files;
  seed: Uint8Array;
}

type HostileBuilder = (input: HostileInput) => Uint8Array;

const MIB = 1024 * 1024;
const SYMLINK_ATTRIBUTES = (0o120777 << 16) >>> 0;
const FLAG_ENCRYPTED = 0x0001;
const METHOD_BZIP2 = 12;
const ENTRY_LIMIT = 5000;

function signedEntries({ base, seed }: HostileInput): RawZipEntry[] {
  const signed = signFiles(base, seed);
  const paths = [...signed.keys()].sort();
  return paths.map((path) => fileEntry(path, signed.get(path) ?? new Uint8Array()));
}

function withExtraEntries(...extra: RawZipEntry[]): HostileBuilder {
  return (input) => encodeZip([...signedEntries(input), ...extra]);
}

function textEntry(path: string, text = 'hostile'): RawZipEntry {
  return fileEntry(path, Buffer.from(text));
}

function replaceSignature(
  files: Files,
  change: (signature: Record<string, string>) => void,
): Files {
  const signature = JSON.parse(
    Buffer.from(files.get(SIGNATURE_PATH) ?? '').toString('utf8'),
  ) as Record<string, string>;
  change(signature);
  return new Map([...files, [SIGNATURE_PATH, Buffer.from(JSON.stringify(signature))]]);
}

function flipFirstCharacter(value: string): string {
  return (value.startsWith('A') ? 'B' : 'A') + value.slice(1);
}

export const hostileBuilders: Record<string, HostileBuilder> = {
  'zip-slip': withExtraEntries(textEntry('../evil.js')),
  'absolute-path': withExtraEntries(textEntry('/etc/x')),
  'backslash-path': withExtraEntries(textEntry('assets\\evil.js')),
  'colon-path': withExtraEntries(textEntry('C:evil.js')),
  symlink: withExtraEntries({
    ...textEntry('assets/link', '../../etc/passwd'),
    externalAttributes: SYMLINK_ATTRIBUTES,
  }),
  'zip-bomb': withExtraEntries(fileEntry('assets/zeros.bin', Buffer.alloc(2 * MIB))),
  'lying-size-header': withExtraEntries({
    ...fileEntry('assets/big.bin', Buffer.alloc(101 * MIB)),
    uncompressedSize: 1024,
  }),
  'too-many-files': (input) => {
    const extra = Array.from({ length: ENTRY_LIMIT }, (_, index) =>
      textEntry(`assets/f${String(index)}.txt`, 'x'),
    );
    return encodeZip([...signedEntries(input), ...extra]);
  },
  'duplicate-case': withExtraEntries(textEntry('INDEX.html')),
  'encrypted-entry': withExtraEntries({
    ...textEntry('secret.txt'),
    flags: fileEntry('a', new Uint8Array()).flags | FLAG_ENCRYPTED,
  }),
  'bad-compression': withExtraEntries({ ...textEntry('assets/a.txt'), method: METHOD_BZIP2 }),
  'file-in-kipkit-dir': withExtraEntries(textEntry('_kipkit/evil.js')),
  'crc-mismatch': withExtraEntries({ ...textEntry('assets/a.txt'), crc32: 0 }),
  truncated: (input) => {
    const bytes = encodeZip(signedEntries(input));
    return bytes.subarray(0, bytes.length - 10);
  },
  'missing-manifest': ({ base, seed }) => {
    const signed = signFiles(base, seed);
    signed.delete('manifest.json');
    return packFiles(signed);
  },
  unsigned: ({ base }) => packFiles(base),
  'tampered-file': ({ base, seed }) => {
    const signed = signFiles(base, seed);
    const index = Buffer.from(signed.get('index.html') ?? '');
    index[0] = (index[0] ?? 0) ^ 1;
    return packFiles(new Map([...signed, ['index.html', index]]));
  },
  'corrupt-signature': ({ base, seed }) =>
    packFiles(
      replaceSignature(signFiles(base, seed), (signature) => {
        signature['sig'] = flipFirstCharacter(signature['sig'] ?? '');
      }),
    ),
  'unknown-signature-alg': ({ base, seed }) =>
    packFiles(
      replaceSignature(signFiles(base, seed), (signature) => {
        signature['alg'] = 'ed25519+ml-dsa-65';
      }),
    ),
  'signature-other-app': ({ base, seed }) => {
    const { version } = readIdentity(base);
    const otherApp = createSignature(
      { id: 'dev.kipkit.fixtures.other', version },
      computeDigest(base),
      seed,
    );
    return packFiles(new Map([...base, [SIGNATURE_PATH, Buffer.from(JSON.stringify(otherApp))]]));
  },
};
