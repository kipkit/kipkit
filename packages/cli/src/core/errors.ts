import type { PackageError, PackageErrorCode } from '@kipkit/manifest';

/** Error codes the CLI core adds to the package ones. docs/specs/cli.md#exit-codes */
export type CoreErrorCode =
  | PackageErrorCode
  | 'E_INVALID_ARGUMENT'
  | 'E_NO_AUTHOR_KEY'
  | 'E_TARGET_UNKNOWN'
  | 'E_PATH_OUTSIDE_WORKSPACE'
  | 'E_KEY_MISMATCH'
  | 'E_DOWNGRADE'
  | 'E_INTERNAL';

/** A failure of a core operation. Messages never contain secrets or file contents. */
export class CoreError extends Error {
  readonly code: CoreErrorCode;
  readonly hint: string | undefined;
  readonly details: readonly PackageError[];

  constructor(
    code: CoreErrorCode,
    message: string,
    options: { hint?: string; details?: PackageError[] } = {},
  ) {
    super(message);
    this.code = code;
    this.hint = options.hint;
    this.details = options.details ?? [];
  }
}
