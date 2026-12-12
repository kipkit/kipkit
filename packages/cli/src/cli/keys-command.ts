import { readFile, writeFile } from 'node:fs/promises';
import type { CoreContext } from '../core/context.ts';
import { CoreError } from '../core/errors.ts';
import { createAuthorKey, exportAuthorKey, importAuthorKey, listAuthorKeys } from '../core/keys.ts';
import type { Output } from './output.ts';
import { readPassphrase } from './passphrase.ts';

export interface KeysArguments {
  action: string | undefined;
  file: string | undefined;
  key: string | undefined;
}

async function exportKey(context: CoreContext, output: Output, args: KeysArguments): Promise<void> {
  if (args.file === undefined)
    throw new CoreError('E_INVALID_ARGUMENT', 'Usage: kipkit keys export <file>');
  const passphrase = await readPassphrase('Passphrase for the backup: ');
  await writeFile(args.file, await exportAuthorKey(context, passphrase, args.key), { mode: 0o600 });
  output.result({ file: args.file }, `Encrypted backup written to ${args.file}`);
}

async function importKey(context: CoreContext, output: Output, args: KeysArguments): Promise<void> {
  if (args.file === undefined)
    throw new CoreError('E_INVALID_ARGUMENT', 'Usage: kipkit keys import <file>');
  const content = await readFile(args.file, 'utf8');
  const passphrase = await readPassphrase('Backup passphrase: ');
  const info = await importAuthorKey(context, content, passphrase);
  output.result(info, `Imported key ${info.fingerprint}`);
}

/** `kipkit keys new|list|export|import`. docs/specs/signing.md#author-key */
export async function runKeys(
  context: CoreContext,
  output: Output,
  args: KeysArguments,
): Promise<void> {
  switch (args.action) {
    case 'new': {
      const info = await createAuthorKey(context);
      output.result(info, `Created author key ${info.fingerprint} (stored in the OS keychain)`);
      return;
    }
    case 'list': {
      const keys = await listAuthorKeys(context);
      const lines = keys.map(
        (key) => `${key.isDefault ? '*' : ' '} ${key.fingerprint}  ${key.createdAt}`,
      );
      output.result(
        keys,
        lines.length > 0 ? lines.join('\n') : 'No author keys. Run `kipkit keys new`.',
      );
      return;
    }
    case 'export':
      return exportKey(context, output, args);
    case 'import':
      return importKey(context, output, args);
    default:
      throw new CoreError(
        'E_INVALID_ARGUMENT',
        'Usage: kipkit keys new|list|export <file>|import <file>',
      );
  }
}
