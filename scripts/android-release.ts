// Release builds of the Android launcher (docs/specs/launcher-android.md#launcher-updates).
//
//   pnpm android-release key                      create the release key (once per project)
//   pnpm android-release build <version>          signed release APK; raises versionCode
//   pnpm android-release publish <version> --repo <owner/name>
//                                                 GitHub release with the APK (needs `gh` signed in)
//
// The key file lives in the kipkit config folder, outside the repository; its password lives
// only in the OS keychain and reaches Gradle as an environment variable of the build process.

import { spawnSync } from 'node:child_process';
import { randomBytes, createHash } from 'node:crypto';
import { copyFileSync, existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { defaultConfigDir } from '../packages/cli/src/core/config.ts';
import { osSecretStore } from '../packages/cli/src/core/secret-store.ts';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const android = join(root, 'launcher-android');
const versionFile = join(android, 'app', 'version.properties');
const keystore = join(defaultConfigDir(), 'android-release.p12');
const PASSWORD_ACCOUNT = 'android-release-keystore';
// Same rule as the launcher's channelOf: stable, or alpha/beta/nightly with a number.
const VERSION = /^\d+\.\d+\.\d+(-(alpha|beta|nightly)\.\d+)?$/;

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

function apkPath(version: string): string {
  return join(android, 'app', 'build', 'outputs', 'apk', 'release', `kipkit-${version}.apk`);
}

function build(version: string, repo: string | undefined): void {
  if (!VERSION.test(version))
    fail(
      `"${version}" is not a release version (1.2.0, 1.2.0-beta.1, 1.2.0-alpha.3, 1.2.0-nightly.20261214)`,
    );
  const secret = password();
  const current = readVersion();
  if (current.name === version)
    fail(`${version} is already the current version; pick the next one.`);
  const code = current.code + 1;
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
  const args = [
    'assembleRelease',
    '--no-parallel',
    ...(repo ? [`-Pkipkit.updateRepo=${repo}`] : []),
  ];
  if (!attempt(gradle, args, env, android)) {
    writeFileSync(versionFile, previous);
    fail('Gradle failed; the version was left unchanged.');
  }
  const signed = join(android, 'app', 'build', 'outputs', 'apk', 'release', 'app-release.apk');
  if (!existsSync(signed)) fail('Gradle produced no signed APK (is the release key set up?)');
  copyFileSync(signed, apkPath(version));
  const sha256 = createHash('sha256')
    .update(readFileSync(apkPath(version)))
    .digest('hex');
  say(`Built ${apkPath(version)} (versionCode ${String(code)})`);
  say(`SHA-256 ${sha256}`);
  if (!repo) say('No --repo: this build does not update itself.');
}

function publish(version: string, repo: string | undefined): void {
  if (!repo) fail('publish needs --repo <owner/name>');
  if (!existsSync(apkPath(version)))
    fail(`Build it first: pnpm android-release build ${version} --repo ${repo}`);
  const prerelease = version.includes('-') ? ['--prerelease'] : [];
  run('gh', [
    'release',
    'create',
    `v${version}`,
    q(apkPath(version)),
    '--repo',
    repo,
    '--title',
    q(`Kipkit ${version}`),
    '--notes',
    q('See CHANGELOG.md'),
    ...prerelease,
  ]);
}

const [command, version, ...rest] = process.argv.slice(2);
const repoFlag = rest.indexOf('--repo');
const repo = repoFlag === -1 ? undefined : rest[repoFlag + 1];

if (command === 'key') createKey();
else if (command === 'build' && version) build(version, repo);
else if (command === 'publish' && version) publish(version, repo);
else
  fail(
    'Usage: pnpm android-release key | build <version> [--repo owner/name] | publish <version> --repo owner/name',
  );
