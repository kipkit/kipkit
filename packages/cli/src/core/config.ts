import { mkdir, readFile, rename, writeFile } from 'node:fs/promises';
import { homedir } from 'node:os';
import { join } from 'node:path';

/** Public author key metadata. The private half lives only in the OS keychain. */
export interface AuthorKeyInfo {
  publicKey: string;
  fingerprint: string;
  createdAt: string;
}

export interface FolderTarget {
  type: 'folder';
  path: string;
  /** Public base URL the phone uses for this registry, e.g. `https://pc.tailnet.ts.net`. */
  baseUrl?: string;
}

/** `config.json`: never holds secrets. docs/specs/cli.md#publish-targets */
export interface KipkitConfig {
  authorKeys: AuthorKeyInfo[];
  defaultKey?: string;
  targets: Record<string, FolderTarget>;
  defaultRegistry?: string;
}

const CONFIG_FILE = 'config.json';

/** OS-specific config directory; `KIPKIT_CONFIG_DIR` overrides it. */
export function defaultConfigDir(): string {
  const override = process.env['KIPKIT_CONFIG_DIR'];
  if (override) return override;
  if (process.platform === 'win32') return join(process.env['APPDATA'] ?? homedir(), 'kipkit');
  if (process.platform === 'darwin')
    return join(homedir(), 'Library', 'Application Support', 'kipkit');
  return join(process.env['XDG_CONFIG_HOME'] ?? join(homedir(), '.config'), 'kipkit');
}

function emptyConfig(): KipkitConfig {
  return { authorKeys: [], targets: {} };
}

export async function loadConfig(configDir: string): Promise<KipkitConfig> {
  let text: string;
  try {
    text = await readFile(join(configDir, CONFIG_FILE), 'utf8');
  } catch {
    return emptyConfig();
  }
  const parsed = JSON.parse(text) as Partial<KipkitConfig>;
  return { ...emptyConfig(), ...parsed };
}

export async function saveConfig(configDir: string, config: KipkitConfig): Promise<void> {
  await mkdir(configDir, { recursive: true });
  const temporary = join(configDir, `${CONFIG_FILE}.tmp`);
  await writeFile(temporary, `${JSON.stringify(config, null, 2)}\n`);
  await rename(temporary, join(configDir, CONFIG_FILE));
}
