import { writeFile } from 'node:fs/promises';
import type { CoreContext } from '../core/context.ts';
import { CoreError } from '../core/errors.ts';
import { createProject } from '../core/new-project.ts';
import { defaultPackageName, packDirectory } from '../core/pack.ts';
import { validateTarget } from '../core/validate.ts';
import type { Output } from './output.ts';

/** Warnings go to stderr so stdout stays the result (JSON or the human line). */
export function printWarnings(warnings: readonly { message: string }[]): void {
  for (const warning of warnings) process.stderr.write(`Warning: ${warning.message}\n`);
}

function countNote(count: number): string {
  return count === 0 ? '' : ` (${String(count)} warning${count === 1 ? '' : 's'})`;
}

/** `kipkit validate <dir|file.kip>`: lists every error of a folder. */
export async function runValidate(output: Output, path: string | undefined): Promise<void> {
  if (path === undefined)
    throw new CoreError('E_INVALID_ARGUMENT', 'Usage: kipkit validate <dir|file.kip>');
  const report = await validateTarget(path);
  printWarnings(report.warnings);
  if (!report.isValid) {
    const [first] = report.errors;
    throw new CoreError(first?.code ?? 'E_MANIFEST_INVALID', first?.message ?? 'Invalid', {
      details: report.errors,
    });
  }
  const { id, version } = report.manifest ?? { id: '?', version: '?' };
  output.result(
    { kind: report.kind, id, version, warnings: report.warnings },
    `Valid: ${id} ${version}${countNote(report.warnings.length)}`,
  );
}

/** `kipkit pack <dir> [-o out.kip]`. */
export async function runPack(
  context: CoreContext,
  output: Output,
  args: { directory: string | undefined; out: string | undefined; key: string | undefined },
): Promise<void> {
  if (args.directory === undefined)
    throw new CoreError('E_INVALID_ARGUMENT', 'Usage: kipkit pack <dir> [-o out.kip]');
  const packed = await packDirectory(
    context,
    args.directory,
    args.key === undefined ? {} : { key: args.key },
  );
  const file = args.out ?? defaultPackageName(packed.manifest);
  await writeFile(file, packed.bytes);
  const data = {
    file,
    id: packed.manifest.id,
    version: packed.manifest.version,
    size: packed.size,
    sha256: packed.sha256,
    fingerprint: packed.fingerprint,
    warnings: packed.warnings,
  };
  printWarnings(packed.warnings);
  const human = [
    `Packed ${data.id} ${data.version} → ${file}`,
    `  size ${String(data.size)} bytes`,
    `  sha256 ${data.sha256}`,
    `  key ${data.fingerprint}`,
  ].join('\n');
  output.result(data, human);
}

/** `kipkit new <dir> [--template vanilla] [--id] [--name]`. */
export async function runNew(
  output: Output,
  args: {
    directory: string | undefined;
    template: string | undefined;
    id: string | undefined;
    name: string | undefined;
  },
): Promise<void> {
  if (args.directory === undefined)
    throw new CoreError('E_INVALID_ARGUMENT', 'Usage: kipkit new <dir>');
  const manifest = await createProject({
    directory: args.directory,
    ...(args.template ? { template: args.template } : {}),
    ...(args.id ? { id: args.id } : {}),
    ...(args.name ? { name: args.name } : {}),
  });
  const next = `Next: edit ${args.directory}, then \`kipkit publish ${args.directory} --to <target>\``;
  output.result(
    { directory: args.directory, id: manifest.id, name: manifest.name },
    `Created ${manifest.id} in ${args.directory}\n${next}`,
  );
}
