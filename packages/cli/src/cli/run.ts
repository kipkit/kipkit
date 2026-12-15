import { parseArgs } from 'node:util';
import { defaultContext, type CoreContext } from '../core/context.ts';
import { CoreError } from '../core/errors.ts';
import { runKeys } from './keys-command.ts';
import { asCoreError, createOutput, EXIT_OK, type Output } from './output.ts';
import { runNew, runPack, runValidate } from './package-commands.ts';
import {
  runDoctorCommand,
  runPublish,
  runRegistry,
  runServe,
  runTargets,
} from './registry-commands.ts';

const USAGE = `Usage: kipkit <command> [options]

Commands:
  new <dir> [--template vanilla] [--id] [--name]  Create an app folder with the SDK
  keys new|list|export <file>|import <file>   Manage the author key (OS keychain)
  validate <dir|file.kip>                    Check an app folder or package
  pack <dir> [-o out.kip] [--key <fp>]       Validate, sign and pack
  registry init <folder> --name <name>        Create an empty static registry
  registry check <folder> [--hosts warn]      Re-validate every package of a registry
  targets add <name> <folder> [--url <https>] Allow publishing to a registry folder
  targets list | remove <name>
  publish <dir|file.kip> --to <target>       Pack if needed and publish
    [--unlisted | --listed]                   Hide from or show in the registry catalog
  serve <folder> | --target <name> [--port]   Serve a registry on 127.0.0.1 (default 8787)
  doctor                                      Check the environment
  mcp                                         Start the MCP server over stdio

Options:
  --json   One JSON object on stdout`;

const OPTIONS = {
  json: { type: 'boolean' },
  out: { type: 'string', short: 'o' },
  key: { type: 'string' },
  name: { type: 'string' },
  to: { type: 'string' },
  url: { type: 'string' },
  port: { type: 'string' },
  target: { type: 'string' },
  template: { type: 'string' },
  id: { type: 'string' },
  listed: { type: 'boolean' },
  hosts: { type: 'string' },
  unlisted: { type: 'boolean' },
  help: { type: 'boolean', short: 'h' },
} as const;

function parse(argv: string[]) {
  try {
    return parseArgs({ args: argv, options: OPTIONS, allowPositionals: true, strict: true });
  } catch (error) {
    throw new CoreError(
      'E_INVALID_ARGUMENT',
      error instanceof Error ? error.message : 'Invalid arguments',
    );
  }
}

async function dispatch(context: CoreContext, output: Output, argv: string[]): Promise<void> {
  const { values, positionals } = parse(argv);
  const [command, first, second] = positionals;
  const registryArgs = {
    positionals: positionals.slice(1),
    name: values.name,
    to: values.to,
    url: values.url,
    port: values.port,
    target: values.target,
    key: values.key,
    listed: values.unlisted ? false : values.listed ? true : undefined,
    hosts: values.hosts,
  };
  switch (values.help ? 'help' : command) {
    case 'new':
      return runNew(output, {
        directory: first,
        template: values.template,
        id: values.id,
        name: values.name,
      });
    case 'registry':
      return runRegistry(output, registryArgs);
    case 'targets':
      return runTargets(context, output, registryArgs);
    case 'publish':
      return runPublish(context, output, registryArgs);
    case 'serve':
      return runServe(context, output, registryArgs);
    case 'mcp':
      // In the monorepo the MCP server lives next to the CLI; it depends on the CLI core, not the reverse.
      await import(new URL('../../../mcp-server/src/main.ts', import.meta.url).href);
      return;
    case 'doctor':
      return runDoctorCommand(context, output);
    case 'keys':
      return runKeys(context, output, { action: first, file: second, key: values.key });
    case 'validate':
      return runValidate(output, first);
    case 'pack':
      return runPack(context, output, { directory: first, out: values.out, key: values.key });
    case 'help':
    case undefined:
      process.stdout.write(`${USAGE}\n`);
      return;
    default:
      throw new CoreError('E_INVALID_ARGUMENT', `Unknown command: ${String(command)}`, {
        hint: 'Run `kipkit --help`',
      });
  }
}

/** Runs one CLI invocation and returns its exit code. */
export async function run(
  argv: string[],
  context: CoreContext = defaultContext(),
): Promise<number> {
  const output = createOutput(argv.includes('--json'));
  try {
    await dispatch(context, output, argv);
    return EXIT_OK;
  } catch (error) {
    return output.failure(asCoreError(error));
  }
}
