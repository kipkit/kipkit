import QRCode from 'qrcode';
import type { CoreContext } from '../core/context.ts';
import { runDoctor } from '../core/doctor.ts';
import { CoreError } from '../core/errors.ts';
import { publish } from '../core/publish.ts';
import { displayCode, initRegistry } from '../core/registry.ts';
import { checkRegistry } from '../core/registry-check.ts';
import { DEFAULT_PORT, serveRegistry } from '../core/serve.ts';
import { addTarget, listTargets, removeTarget, resolveTarget } from '../core/targets.ts';
import type { Output } from './output.ts';

export interface RegistryArguments {
  positionals: (string | undefined)[];
  name: string | undefined;
  to: string | undefined;
  url: string | undefined;
  port: string | undefined;
  target: string | undefined;
  key: string | undefined;
  listed: boolean | undefined;
  hosts?: string | undefined;
}

function terminalQr(text: string): Promise<string> {
  return QRCode.toString(text, { type: 'terminal', small: true });
}

async function runRegistryCheck(
  output: Output,
  folder: string,
  hosts: string | undefined,
): Promise<void> {
  if (hosts !== undefined && hosts !== 'error' && hosts !== 'warn') {
    throw new CoreError('E_INVALID_ARGUMENT', '--hosts must be "error" or "warn"');
  }
  const { apps, packages, problems, warnings } = await checkRegistry(folder, {
    ...(hosts === undefined ? {} : { hosts }),
  });
  for (const warning of warnings) process.stderr.write(`Warning: ${warning.message}\n`);
  const [first] = problems;
  if (first !== undefined) {
    throw new CoreError(first.code, first.message, { details: problems });
  }
  output.result(
    { apps, packages, warnings },
    `Registry OK: ${String(apps)} apps, ${String(packages)} packages${warnings.length > 0 ? `, ${String(warnings.length)} warnings` : ''}`,
  );
}

export async function runRegistry(output: Output, args: RegistryArguments): Promise<void> {
  const [action, folder] = args.positionals;
  if (action === 'check' && folder !== undefined) {
    return runRegistryCheck(output, folder, args.hosts);
  }
  if (action !== 'init' || folder === undefined || args.name === undefined) {
    throw new CoreError(
      'E_INVALID_ARGUMENT',
      'Usage: kipkit registry init <folder> --name <name> | kipkit registry check <folder>',
    );
  }
  const description = await initRegistry(folder, args.name);
  output.result({ folder, ...description }, `Registry "${args.name}" created in ${folder}`);
}

export async function runTargets(
  context: CoreContext,
  output: Output,
  args: RegistryArguments,
): Promise<void> {
  const [action, name, path] = args.positionals;
  if (action === 'add' && name !== undefined && path !== undefined) {
    const target = await addTarget(context, {
      name,
      path,
      ...(args.url ? { baseUrl: args.url } : {}),
    });
    output.result(target, `Target ${name} → ${target.path}`);
    return;
  }
  if (action === 'remove' && name !== undefined) {
    await removeTarget(context, name);
    output.result({ name }, `Removed target ${name}`);
    return;
  }
  if (action === 'list') {
    const targets = await listTargets(context);
    const lines = targets.map((target) =>
      `${target.name}  ${target.path}  ${target.baseUrl ?? ''}`.trimEnd(),
    );
    output.result(targets, lines.length > 0 ? lines.join('\n') : 'No targets.');
    return;
  }
  throw new CoreError(
    'E_INVALID_ARGUMENT',
    'Usage: kipkit targets add <name> <folder> [--url <https-base>]|list|remove <name>',
  );
}

export async function runPublish(
  context: CoreContext,
  output: Output,
  args: RegistryArguments,
): Promise<void> {
  const [source] = args.positionals;
  if (source === undefined || args.to === undefined) {
    throw new CoreError('E_INVALID_ARGUMENT', 'Usage: kipkit publish <dir|file.kip> --to <target>');
  }
  const result = await publish(context, {
    source,
    targetName: args.to,
    ...(args.key ? { key: args.key } : {}),
    ...(args.listed === undefined ? {} : { listed: args.listed }),
  });
  const lines = [
    `Published ${result.id} ${result.version} to ${result.target}`,
    `  code ${displayCode(result.code)}`,
    result.listed
      ? '  listed in the registry catalog'
      : '  unlisted: installs only by code, link or QR',
  ];
  if (result.link) lines.push(`  link ${result.link}`, await terminalQr(result.link));
  output.result(result, lines.join('\n'));
}

export async function runServe(
  context: CoreContext,
  output: Output,
  args: RegistryArguments,
): Promise<void> {
  const folder = args.target
    ? (await resolveTarget(context, args.target)).path
    : args.positionals[0];
  if (folder === undefined)
    throw new CoreError('E_INVALID_ARGUMENT', 'Usage: kipkit serve <folder> | --target <name>');
  const port = args.port === undefined ? DEFAULT_PORT : Number(args.port);
  if (!Number.isInteger(port) || port < 1 || port > 65535)
    throw new CoreError('E_INVALID_ARGUMENT', 'Invalid --port');
  const { url } = await serveRegistry(folder, port);
  const phoneHints = [
    `USB:      adb reverse tcp:${String(port)} tcp:${String(port)}   (launcher developer mode, ${url})`,
    `Anywhere: tailscale serve --bg ${String(port)}              (https://<pc>.<tailnet>.ts.net)`,
  ];
  output.result(
    { url, folder },
    [`Serving ${folder} on ${url}`, ...phoneHints, await terminalQr(url)].join('\n'),
  );
  process.stderr.write('Press Ctrl+C to stop.\n');
}

export async function runDoctorCommand(context: CoreContext, output: Output): Promise<void> {
  const checks = await runDoctor(context);
  const lines = checks.map((check) => `${check.isOk ? '✓' : '✗'} ${check.name}: ${check.detail}`);
  output.result(checks, lines.join('\n'));
}
