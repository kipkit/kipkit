import { createHash } from 'node:crypto';
import { readFile, realpath, stat } from 'node:fs/promises';
import { createServer, type IncomingMessage, type Server, type ServerResponse } from 'node:http';
import { extname, join, sep } from 'node:path';
import { CoreError } from './errors.ts';
import { isRegistry, writeCatalog } from './registry.ts';

export const DEFAULT_PORT = 8787;
const LOOPBACK = '127.0.0.1';
const CONTENT_TYPES: Record<string, string> = {
  '.json': 'application/json; charset=utf-8',
  '.html': 'text/html; charset=utf-8',
  '.png': 'image/png',
  '.kip': 'application/zip',
};
const INSTALL_PAGE = /^\/i\/([0-9A-Z]{6})\/?$/;

function cacheControl(urlPath: string): string {
  return urlPath.startsWith('/packages/') ? 'public, max-age=31536000, immutable' : 'no-cache';
}

function toFilePath(urlPath: string): string | undefined {
  const page = INSTALL_PAGE.exec(urlPath);
  if (page) return `i/${page[1] ?? ''}/index.html`;
  const segments = urlPath.slice(1).split('/');
  const isSafe = segments.every(
    (segment) => /^[A-Za-z0-9._-]+$/.test(segment) && !/^\.+$/.test(segment),
  );
  return isSafe ? segments.join('/') : undefined;
}

async function resolveFile(root: string, urlPath: string): Promise<string | undefined> {
  const relative = toFilePath(urlPath);
  if (relative === undefined) return undefined;
  const real = await realpath(join(root, relative)).catch(() => undefined);
  if (real === undefined || !real.startsWith(root + sep)) return undefined;
  return (await stat(real)).isFile() ? real : undefined;
}

function respond(response: ServerResponse, status: number, body = ''): void {
  response.writeHead(status, { 'Content-Type': 'text/plain; charset=utf-8' }).end(body);
}

async function handle(
  root: string,
  request: IncomingMessage,
  response: ServerResponse,
): Promise<void> {
  if (request.method !== 'GET' && request.method !== 'HEAD') {
    respond(response, 405);
    return;
  }
  const urlPath = decodeURI(new URL(request.url ?? '/', 'http://localhost').pathname);
  const file = await resolveFile(root, urlPath);
  if (file === undefined) {
    respond(response, 404, 'Not found');
    return;
  }
  const content = await readFile(file);
  const etag = `"${createHash('sha256').update(content).digest('base64url').slice(0, 27)}"`;
  if (request.headers['if-none-match'] === etag) {
    respond(response, 304);
    return;
  }
  response.writeHead(200, {
    'Content-Type': CONTENT_TYPES[extname(file)] ?? 'application/octet-stream',
    'Content-Length': content.length,
    'Cache-Control': cacheControl(urlPath),
    'X-Content-Type-Options': 'nosniff',
    ETag: etag,
  });
  response.end(request.method === 'HEAD' ? undefined : content);
}

/**
 * Serves a static registry on 127.0.0.1 only. The phone reaches it through
 * `adb reverse` or `tailscale serve` (docs/adr/0008-regular-android-app-and-pc-as-registry.md).
 */
export async function serveRegistry(
  folder: string,
  port = DEFAULT_PORT,
): Promise<{ server: Server; url: string }> {
  if (!(await isRegistry(folder)))
    throw new CoreError('E_INVALID_ARGUMENT', `${folder} is not a registry`);
  const root = await realpath(folder);
  // Older registries have no catalog yet (docs/specs/registry-protocol.md#appsjson-catalog)
  await writeCatalog(root);
  const server = createServer((request, response) => {
    handle(root, request, response).catch(() => {
      respond(response, 400, 'Bad request');
    });
  });
  await new Promise<void>((resolve, reject) => {
    server.once('error', reject);
    server.listen(port, LOOPBACK, resolve);
  });
  const address = server.address();
  const boundPort = typeof address === 'object' && address !== null ? address.port : port;
  return { server, url: `http://${LOOPBACK}:${String(boundPort)}` };
}
