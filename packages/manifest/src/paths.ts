import { fail, ok, type Result } from './result.ts';

// docs/specs/package-format.md#zip-container-rules
const MAX_PATH_BYTES = 255;
// eslint-disable-next-line no-control-regex -- control bytes are exactly what the rule forbids
const FORBIDDEN_CHARACTERS = /[\\:\u0000-\u001f\u007f]/;
const RESERVED_DIRECTORY = '_kipkit/';
const RESERVED_FILES = new Set(['_kipkit/signature.json', '_kipkit/rotation.json']);

/** Checks one package path (without the trailing `/` of directory entries) against the path rules. */
export function checkPath(path: string): Result<string> {
  if (path.length === 0 || Buffer.byteLength(path, 'utf8') > MAX_PATH_BYTES) {
    return fail('E_PKG_BAD_PATH', 'Path is empty or longer than 255 bytes');
  }
  if (path.startsWith('/') || FORBIDDEN_CHARACTERS.test(path)) {
    return fail('E_PKG_BAD_PATH', `Path is absolute or has a forbidden character: ${path}`);
  }
  const segments = path.split('/');
  if (segments.some((segment) => segment === '' || segment === '.' || segment === '..')) {
    return fail('E_PKG_BAD_PATH', `Path has an empty, "." or ".." segment: ${path}`);
  }
  return ok(path);
}

/** Only `_kipkit/signature.json` and `_kipkit/rotation.json` may live in the reserved directory. */
export function checkReservedPath(path: string, isDirectory: boolean): Result<string> {
  const lowercase = path.toLowerCase();
  const isReserved = lowercase === '_kipkit' || lowercase.startsWith(RESERVED_DIRECTORY);
  if (!isReserved || (isDirectory ? path === '_kipkit' : RESERVED_FILES.has(path))) {
    return ok(path);
  }
  return fail('E_PKG_BAD_PATH', `Authors cannot add files to _kipkit/: ${path}`);
}

/** Key under which two paths count as duplicates: NFC, then case-folded. */
export function duplicateKey(path: string): string {
  return path.normalize('NFC').toLowerCase();
}

export function isReservedPath(path: string): boolean {
  return path.startsWith(RESERVED_DIRECTORY);
}
