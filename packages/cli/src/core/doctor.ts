import { execFile } from 'node:child_process';
import { existsSync } from 'node:fs';
import { join } from 'node:path';
import { promisify } from 'node:util';
import type { CoreContext } from './context.ts';
import { listAuthorKeys, loadSigningKey } from './keys.ts';
import { isRegistry } from './registry.ts';
import { listTargets } from './targets.ts';

const run = promisify(execFile);
const MIN_NODE_MAJOR = 24;

export interface DoctorCheck {
  name: string;
  isOk: boolean;
  detail: string;
}

async function commandVersion(command: string, args: string[]): Promise<string | undefined> {
  try {
    const { stdout } = await run(command, args, { timeout: 5000, windowsHide: true });
    return stdout.split('\n')[0]?.trim();
  } catch {
    return undefined;
  }
}

function sdkAdbPath(): string | undefined {
  const sdk =
    process.env['ANDROID_HOME'] ??
    process.env['ANDROID_SDK_ROOT'] ??
    (process.env['LOCALAPPDATA'] ? join(process.env['LOCALAPPDATA'], 'Android', 'Sdk') : undefined);
  const adb = sdk
    ? join(sdk, 'platform-tools', process.platform === 'win32' ? 'adb.exe' : 'adb')
    : undefined;
  return adb && existsSync(adb) ? adb : undefined;
}

async function checkAdb(): Promise<DoctorCheck> {
  const onPath = await commandVersion('adb', ['version']);
  if (onPath) return { name: 'adb', isOk: true, detail: onPath };
  const inSdk = sdkAdbPath();
  const detail = inSdk
    ? `Found at ${inSdk} but not on PATH`
    : 'Not found (needed for USB: adb reverse)';
  return { name: 'adb', isOk: false, detail };
}

async function checkKey(context: CoreContext): Promise<DoctorCheck> {
  if ((await listAuthorKeys(context)).length === 0) {
    return { name: 'author key', isOk: false, detail: 'None. Run `kipkit keys new`' };
  }
  try {
    const { info } = await loadSigningKey(context);
    return { name: 'author key', isOk: true, detail: `${info.fingerprint} (in the OS keychain)` };
  } catch (error) {
    return {
      name: 'author key',
      isOk: false,
      detail: error instanceof Error ? error.message : 'Unreadable',
    };
  }
}

async function checkTargets(context: CoreContext): Promise<DoctorCheck[]> {
  const targets = await listTargets(context);
  if (targets.length === 0)
    return [{ name: 'targets', isOk: false, detail: 'None. Run `kipkit targets add`' }];
  return Promise.all(
    targets.map(async (target) => ({
      name: `target ${target.name}`,
      isOk: await isRegistry(target.path),
      detail: target.path,
    })),
  );
}

/** Environment checks for the publish → phone loop. */
export async function runDoctor(context: CoreContext): Promise<DoctorCheck[]> {
  const nodeMajor = Number(process.versions.node.split('.')[0]);
  const tailscale = await commandVersion('tailscale', ['version']);
  return [
    { name: 'node', isOk: nodeMajor >= MIN_NODE_MAJOR, detail: process.version },
    await checkKey(context),
    ...(await checkTargets(context)),
    await checkAdb(),
    {
      name: 'tailscale',
      isOk: tailscale !== undefined,
      detail: tailscale ?? 'Not found (optional: HTTPS access from anywhere with tailscale serve)',
    },
  ];
}
