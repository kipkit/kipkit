import { CoreError, type CoreErrorCode } from '../core/errors.ts';

// docs/specs/cli.md#exit-codes
export const EXIT_OK = 0;
const EXIT_VALIDATION = 1;
const EXIT_USAGE = 2;
const EXIT_INTERNAL = 5;

function exitCodeFor(code: CoreErrorCode): number {
  const isValidation = [
    'E_MANIFEST_INVALID',
    'E_UNDECLARED_HOST',
    'E_INTEGRITY',
    'E_METADATA_MISMATCH',
    'E_KEY_MISMATCH',
    'E_DOWNGRADE',
  ].includes(code);
  if (isValidation || code.startsWith('E_PKG_') || code.startsWith('E_SIG_')) {
    return EXIT_VALIDATION;
  }
  return code === 'E_INTERNAL' ? EXIT_INTERNAL : EXIT_USAGE;
}

/** Where a command writes: results to stdout, diagnostics to stderr. */
export interface Output {
  isJson: boolean;
  result(data: unknown, human: string): void;
  failure(error: CoreError): number;
}

export function createOutput(isJson: boolean): Output {
  return {
    isJson,
    result(data, human) {
      process.stdout.write(isJson ? `${JSON.stringify({ ok: true, data })}\n` : `${human}\n`);
    },
    failure(error) {
      const { code, message, hint, details } = error;
      if (isJson) {
        const body = {
          code,
          message,
          ...(hint ? { hint } : {}),
          ...(details.length ? { details } : {}),
        };
        process.stdout.write(`${JSON.stringify({ ok: false, error: body })}\n`);
      } else {
        const lines =
          details.length > 1 ? details.map((detail) => `  ${detail.code}: ${detail.message}`) : [];
        process.stderr.write(
          [`${code}: ${message}`, ...lines, ...(hint ? [`Hint: ${hint}`] : [])].join('\n') + '\n',
        );
      }
      return exitCodeFor(code);
    },
  };
}

export function asCoreError(error: unknown): CoreError {
  if (error instanceof CoreError) return error;
  const message = error instanceof Error ? error.message : String(error);
  return new CoreError('E_INTERNAL', message);
}
