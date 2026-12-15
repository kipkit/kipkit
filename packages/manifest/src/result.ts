/** Error codes a package can be rejected with. See docs/specs/package-format.md and docs/specs/signing.md. */
export type PackageErrorCode =
  | 'E_PKG_COMPRESSION'
  | 'E_PKG_TOO_LARGE'
  | 'E_PKG_ZIP_BOMB'
  | 'E_PKG_TOO_MANY_FILES'
  | 'E_PKG_BAD_PATH'
  | 'E_PKG_DUPLICATE'
  | 'E_PKG_BAD_ENTRY'
  | 'E_PKG_ENCRYPTED'
  | 'E_PKG_CORRUPT'
  | 'E_PKG_MISSING_FILE'
  | 'E_PKG_BAD_ICON'
  | 'E_MANIFEST_INVALID'
  | 'E_UNDECLARED_HOST'
  | 'E_INTEGRITY'
  | 'E_METADATA_MISMATCH'
  | 'E_SIG_MISSING'
  | 'E_SIG_DIGEST'
  | 'E_SIG_INVALID';

/** A rejection with its spec error code and a short human message. */
export interface PackageError {
  code: PackageErrorCode;
  message: string;
}

/** A finding that never blocks: shown to the author, kept out of `Result`. */
export interface PackageWarning {
  code: 'W_UNDECLARED_HOST';
  message: string;
}

export type Result<T, E = PackageError> = { ok: true; value: T } | { ok: false; error: E };

export function ok<T>(value: T): { ok: true; value: T } {
  return { ok: true, value };
}

export function fail(code: PackageErrorCode, message: string): { ok: false; error: PackageError } {
  return { ok: false, error: { code, message } };
}
