// Release builds of the Android launcher (docs/specs/launcher-android.md#launcher-updates).
//
//   pnpm android-release key                       create the release key (once per project)
//   pnpm android-release build <x.y.z>             signed release APK; versionCode = x*10000 + y*100 + z
//   pnpm android-release publish <x.y.z> [--beta]  GitHub release with the APK as kipkit.apk; --beta marks it
//                                                  pre-release, so only launchers on the beta channel take it
//   pnpm android-release promote <x.y.z>           turns a beta release into the stable one (no rebuild)
//
// Releases go to the repository in launcher-android/gradle.properties (`kipkit.updateRepo`); publish and
// promote need `gh` signed in. kipkit.dev links to `releases/latest/download/kipkit.apk`, the newest stable.
//
// The key file lives in the kipkit config folder, outside the repository; its password lives
// only in the OS keychain and reaches Gradle as an environment variable of the build process.

import { spawnSync } from 'node:child_process';
import { randomBytes, createHash } from 'node:crypto';
import {
  copyFileSync,
  existsSync,
  mkdirSync,
  mkdtempSync,
  readFileSync,
  rmSync,
  writeFileSync,
} from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { defaultConfigDir } from '../packages/cli/src/core/config.ts';
import { osSecretStore } from '../packages/cli/src/core/secret-store.ts';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const android = join(root, 'launcher-android');
const versionFile = join(android, 'app', 'version.properties');
const keystore = join(defaultConfigDir(), 'android-release.p12');
const PASSWORD_ACCOUNT = 'android-release-keystore';
// Plain x.y.z, each part 0..99 so versionCode stays ordered; the channel is the GitHub pre-release flag.
const VERSION = /^(0|[1-9]\d?)\.(0|[1-9]\d?)\.(0|[1-9]\d?)$/;
// The one asset the launcher accepts (docs/specs/launcher-android.md#launcher-updates).
const ASSET_NAME = 'kipkit.apk';

function fail(message: string): never {
  process.stderr.write(`${message}\n`);
  process.exit(1);
}

function say(message: string): void {
  process.stdout.write(`${message}\n`);
}

const isWindows = process.platform === 'win32';

/** Quotes an argument for the Windows shell (needed there to run .bat and .cmd files); elsewhere no shell is used. */
function q(value: string): string {
  return isWindows ? `"${value}"` : value;
}

function attempt(
  command: string,
  args: string[],
  env: NodeJS.ProcessEnv = process.env,
  cwd = root,
): boolean {
  return spawnSync(command, args, { cwd, env, stdio: 'inherit', shell: isWindows }).status === 0;
}

function run(
  command: string,
  args: string[],
  env: NodeJS.ProcessEnv = process.env,
  cwd = root,
): void {
  if (!attempt(command, args, env, cwd)) fail(`${command} failed`);
}

function password(): string {
  const value = osSecretStore().get(PASSWORD_ACCOUNT);
  if (!value || !existsSync(keystore))
    fail('No release key. Run `pnpm android-release key` first.');
  return value;
}

function createKey(): void {
  if (existsSync(keystore))
    fail(`A release key already exists at ${keystore}. Never replace it: updates need it.`);
  mkdirSync(dirname(keystore), { recursive: true });
  const secret = randomBytes(32).toString('base64url');
  // keytool reads the password from the environment, so it never appears in a command line.
  const env = { ...process.env, KIPKIT_KEY_PASSWORD: secret };
  const javaHome = process.env['JAVA_HOME'];
  const keytool = javaHome ? q(join(javaHome, 'bin', 'keytool')) : 'keytool';
  run(
    keytool,
    [
      '-genkeypair',
      '-keystore',
      q(keystore),
      '-storetype',
      'PKCS12',
      '-alias',
      'kipkit',
      '-keyalg',
      'RSA',
      '-keysize',
      '4096',
      '-validity',
      '36500',
      '-dname',
      q('CN=Kipkit'),
      '-storepass:env',
      'KIPKIT_KEY_PASSWORD',
      '-keypass:env',
      'KIPKIT_KEY_PASSWORD',
    ],
    env,
  );
  try {
    osSecretStore().set(PASSWORD_ACCOUNT, secret);
  } catch (error) {
    rmSync(keystore, { force: true });
    throw error;
  }
  say(`Release key created: ${keystore}`);
  say(
    'Back it up now (the file, and the password from the OS keychain entry "kipkit"). Without it, Kipkit cannot be updated.',
  );
}

function readVersion(): { name: string; code: number } {
  const text = readFileSync(versionFile, 'utf8');
  const name = /^versionName=(.+)$/m.exec(text)?.[1]?.trim();
  const code = Number(/^versionCode=(\d+)$/m.exec(text)?.[1]);
  if (!name || !Number.isInteger(code)) fail(`Unreadable ${versionFile}`);
  return { name, code };
}

/** The repository whose releases update the launcher, from gradle.properties. */
function releaseRepo(): string {
  const text = readFileSync(join(android, 'gradle.properties'), 'utf8');
  const repo = /^kipkit\.updateRepo=(.*)$/m.exec(text)?.[1]?.trim();
  if (!repo) fail('kipkit.updateRepo is empty in launcher-android/gradle.properties');
  return repo;
}

function versionCode(version: string): number {
  const [major = 0, minor = 0, patch = 0] = version.split('.').map(Number);
  return major * 10000 + minor * 100 + patch;
}

function apkPath(version: string): string {
  return join(android, 'app', 'build', 'outputs', 'apk', 'release', `kipkit-${version}.apk`);
}

function build(version: string): void {
  if (!VERSION.test(version))
    fail(`"${version}" is not a release version: x.y.z with parts up to 99, e.g. 0.2.0`);
  const secret = password();
  const current = readVersion();
  const code = versionCode(version);
  if (code <= current.code)
    fail(`${version} is not newer than ${current.name}; pick a higher version.`);
  const previous = readFileSync(versionFile, 'utf8');
  writeFileSync(
    versionFile,
    previous
      .replace(/^versionName=.*$/m, `versionName=${version}`)
      .replace(/^versionCode=.*$/m, `versionCode=${String(code)}`),
  );
  const env = {
    ...process.env,
    KIPKIT_RELEASE_KEYSTORE: keystore,
    KIPKIT_RELEASE_KEYSTORE_PASSWORD: secret,
  };
  const gradle = q(join(android, isWindows ? 'gradlew.bat' : 'gradlew'));
  const args = ['assembleRelease', '--no-parallel'];
  if (!attempt(gradle, args, env, android)) {
    writeFileSync(versionFile, previous);
    fail('Gradle failed; the version was left unchanged.');
  }
  const signed = join(android, 'app', 'build', 'outputs', 'apk', 'release', 'app-release.apk');
  if (!existsSync(signed)) fail('Gradle produced no signed APK (is the release key set up?)');
  copyFileSync(signed, apkPath(version));
  // R8 mapping: needed to read crash traces of this build. Kept next to the APK, never uploaded.
  const mapping = join(android, 'app', 'build', 'outputs', 'mapping', 'release', 'mapping.txt');
  if (existsSync(mapping))
    copyFileSync(mapping, apkPath(version).replace(/\.apk$/, '-mapping.txt'));
  const sha256 = createHash('sha256')
    .update(readFileSync(apkPath(version)))
    .digest('hex');
  say(`Built ${apkPath(version)} (versionCode ${String(code)})`);
  say(`SHA-256 ${sha256}`);
  say(`Updates from https://github.com/${releaseRepo()}/releases`);
}

function publish(version: string, beta: boolean): void {
  const repo = releaseRepo();
  if (!existsSync(apkPath(version))) fail(`Build it first: pnpm android-release build ${version}`);
  // Every release carries the APK under the same name, so the website's "latest" link never changes.
  const folder = mkdtempSync(join(tmpdir(), 'kipkit-release-'));
  const asset = join(folder, ASSET_NAME);
  copyFileSync(apkPath(version), asset);
  try {
    run('gh', [
      'release',
      'create',
      `v${version}`,
      q(asset),
      '--repo',
      repo,
      '--title',
      q(`Kipkit ${version}`),
      '--notes',
      q('See CHANGELOG.md'),
      ...(beta ? ['--prerelease'] : ['--latest']),
    ]);
  } finally {
    rmSync(folder, { recursive: true, force: true });
  }
  say(beta ? 'Published as beta.' : 'Published as the stable release.');
}

function promote(version: string): void {
  run('gh', [
    'release',
    'edit',
    `v${version}`,
    '--repo',
    releaseRepo(),
    '--prerelease=false',
    '--latest',
  ]);
  say(`${version} is now the stable release.`);
}

const [command, version, ...rest] = process.argv.slice(2);

if (command === 'key') createKey();
else if (command === 'build' && version) build(version);
else if (command === 'publish' && version) publish(version, rest.includes('--beta'));
else if (command === 'promote' && version) promote(version);
else
  fail(
    'Usage: pnpm android-release key | build <x.y.z> | publish <x.y.z> [--beta] | promote <x.y.z>',
  );
