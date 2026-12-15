import type { Manifest } from './generated/manifest.ts';
import type { PackageError, PackageWarning } from './result.ts';
import { findUrlMentions, type UrlMention } from './source-urls.ts';

// docs/specs/package-format.md#publish-time-host-check
const HTTPS_PORT = 443;
const MAX_REPORTED_HOSTS = 20;
const PATTERN = /^(\*\.)?((?:[a-z0-9-]+\.)+[a-z]{2,63})(?::([0-9]{1,5}))?$/;
const LAN_SUFFIXES = ['.local', '.lan', '.home.arpa', '.ts.net'];

// Names that identify a format or document and are never fetched by the app, plus hosts that cannot receive data.
const NON_NETWORK_HOSTS = new Set([
  'www.w3.org',
  'w3.org',
  'purl.org',
  'schema.org',
  'json-schema.org',
  'schemas.xmlsoap.org',
  'schemas.openxmlformats.org',
  'schemas.microsoft.com',
  'www.sitemaps.org',
  'ns.adobe.com',
  'www.inkscape.org',
  'sodipodi.sourceforge.net',
  'creativecommons.org',
  'reactjs.org',
  'react.dev',
  'fb.me',
  'vuejs.org',
  'angular.dev',
  'svelte.dev',
]);
const PLACEHOLDER_SUFFIXES = ['example.com', 'example.net', 'example.org'];
const PLACEHOLDER_TLDS = ['example', 'invalid', 'test'];

interface DeclaredHost {
  host: string;
  isWildcard: boolean;
  port: number;
}

function parseDeclared(patterns: readonly string[]): DeclaredHost[] {
  return patterns.flatMap((pattern) => {
    const match = PATTERN.exec(pattern);
    if (match === null) return [];
    return [
      {
        host: match[2] ?? '',
        isWildcard: match[1] !== undefined,
        port: Number(match[3] ?? HTTPS_PORT),
      },
    ];
  });
}

function isPlaceholder(host: string): boolean {
  return (
    PLACEHOLDER_SUFFIXES.some((suffix) => host === suffix || host.endsWith(`.${suffix}`)) ||
    PLACEHOLDER_TLDS.some((tld) => host.endsWith(`.${tld}`))
  );
}

function isAllowed(
  { host, port }: UrlMention,
  declared: DeclaredHost[],
  allowsLan: boolean,
): boolean {
  if (NON_NETWORK_HOSTS.has(host) || isPlaceholder(host)) return true;
  const effectivePort = port ?? HTTPS_PORT;
  if (
    allowsLan &&
    effectivePort === HTTPS_PORT &&
    LAN_SUFFIXES.some((suffix) => host.endsWith(suffix))
  ) {
    return true;
  }
  return declared.some(
    (entry) =>
      entry.port === effectivePort &&
      (entry.isWildcard ? host.endsWith(`.${entry.host}`) : host === entry.host),
  );
}

function lineOf(text: string, index: number): number {
  let line = 1;
  for (let at = text.indexOf('\n'); at >= 0 && at < index; at = text.indexOf('\n', at + 1))
    line += 1;
  return line;
}

export interface HostFindings {
  /** `E_UNDECLARED_HOST`: an undeclared host in a position the WebView loads. Blocks validate, pack and publish. */
  errors: PackageError[];
  /** `W_UNDECLARED_HOST`: any other mention of an undeclared host. Never blocks. */
  warnings: PackageWarning[];
}

function capped<T extends { code: string }>(items: T[], make: (rest: number) => T): T[] {
  if (items.length <= MAX_REPORTED_HOSTS) return items;
  return [...items.slice(0, MAX_REPORTED_HOSTS), make(items.length - MAX_REPORTED_HOSTS)];
}

/**
 * Undeclared hosts that text files (HTML, CSS, JS, JSON, SVG…) mention. The runtime is the real barrier; this catches the
 * mistake before publishing. A host in a load position (request call, resource attribute, CSS `url()`) is an error; any other
 * mention (a plain string, a link builder, vendor code, an OAuth endpoint opened in the system browser) is a warning. One
 * finding per file and host, with the first line; a host that is loaded somewhere in a file is only reported as an error.
 */
export function checkUndeclaredHosts(
  files: ReadonlyMap<string, Uint8Array>,
  manifest: Pick<Manifest, 'network'>,
): HostFindings {
  const declared = parseDeclared(manifest.network?.connect ?? []);
  const allowsLan = manifest.network?.lan === true;
  const decoder = new TextDecoder();
  const errors: PackageError[] = [];
  const warnings: PackageWarning[] = [];
  for (const [path, content] of [...files].sort(([a], [b]) => (a < b ? -1 : 1))) {
    if (path === 'manifest.json' || path.startsWith('_kipkit/')) continue;
    const text = decoder.decode(content);
    const loaded = new Map<string, number>();
    const mentioned = new Map<string, number>();
    for (const mention of findUrlMentions(path, text)) {
      if (isAllowed(mention, declared, allowsLan)) continue;
      const seen = mention.isLoad ? loaded : mentioned;
      if (!seen.has(mention.host)) seen.set(mention.host, mention.index);
    }
    for (const [host, index] of loaded) {
      errors.push({
        code: 'E_UNDECLARED_HOST',
        message: `${path}:${String(lineOf(text, index))}: ${host} is loaded but not in network.connect; declare it or remove it`,
      });
    }
    for (const [host, index] of [...mentioned].filter(([host]) => !loaded.has(host))) {
      warnings.push({
        code: 'W_UNDECLARED_HOST',
        message: `${path}:${String(lineOf(text, index))}: ${host} is mentioned but not in network.connect; the app cannot reach it unless declared`,
      });
    }
  }
  return {
    errors: capped(errors, (rest) => ({
      code: 'E_UNDECLARED_HOST',
      message: `…and ${String(rest)} more undeclared hosts`,
    })),
    warnings: capped(warnings, (rest) => ({
      code: 'W_UNDECLARED_HOST',
      message: `…and ${String(rest)} more mentioned hosts`,
    })),
  };
}

/** The blocking part of {@link checkUndeclaredHosts}. */
export function listUndeclaredHosts(
  files: ReadonlyMap<string, Uint8Array>,
  manifest: Pick<Manifest, 'network'>,
): PackageError[] {
  return checkUndeclaredHosts(files, manifest).errors;
}
