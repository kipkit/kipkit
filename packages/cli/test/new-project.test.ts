import { readFile } from 'node:fs/promises';
import { createServer, type Server } from 'node:http';
import { mkdtemp } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { extname, join } from 'node:path';
import { chromium } from 'playwright';
import { afterEach, describe, expect, it } from 'vitest';
import { createProject } from '../src/core/new-project.ts';
import { validateTarget } from '../src/core/validate.ts';

const CONTENT_TYPES: Record<string, string> = {
  '.html': 'text/html',
  '.js': 'text/javascript',
  '.css': 'text/css',
  '.png': 'image/png',
};

let server: Server | undefined;

afterEach(() => {
  server?.close();
  server = undefined;
});

async function newApp(): Promise<string> {
  const directory = join(await mkdtemp(join(tmpdir(), 'kipkit-new-test-')), 'my-app');
  await createProject({ directory, name: 'My App' });
  return directory;
}

async function serveFolder(directory: string): Promise<string> {
  server = createServer((request, response) => {
    const path = new URL(request.url ?? '/', 'http://localhost').pathname;
    const file = join(directory, path === '/' ? 'index.html' : path.slice(1));
    readFile(file)
      .then((content) =>
        response
          .writeHead(200, { 'Content-Type': CONTENT_TYPES[extname(file)] ?? 'text/plain' })
          .end(content),
      )
      .catch(() => response.writeHead(404).end());
  });
  await new Promise<void>((resolve) => server?.listen(0, '127.0.0.1', resolve));
  const address = server.address();
  return `http://127.0.0.1:${String(typeof address === 'object' && address ? address.port : 0)}/`;
}

describe('kipkit new', () => {
  it('creates a folder that validates as an app', async () => {
    const report = await validateTarget(await newApp());
    expect(report.errors).toEqual([]);
    expect(report.manifest?.id).toBe('dev.local.my-app');
  });

  it('runs in a browser with the SDK polyfill and keeps storage across reloads', async () => {
    const url = await serveFolder(await newApp());
    const browser = await chromium.launch();
    try {
      const page = await browser.newPage();
      const errors: string[] = [];
      page.on('pageerror', (error) => errors.push(error.message));
      await page.goto(url);
      await expect.poll(() => page.textContent('#count')).toBe('1');
      await page.reload();
      await expect.poll(() => page.textContent('#count')).toBe('2');
      expect(errors).toEqual([]);
    } finally {
      await browser.close();
    }
  }, 30_000);

  it('ships the sign-in helper as a plain ES module that loads in a browser', async () => {
    const url = await serveFolder(await newApp());
    const browser = await chromium.launch();
    try {
      const page = await browser.newPage();
      await page.goto(url);
      const exported = await page.evaluate(
        `import('./kipkit-sdk/oauth.js').then((module) => [typeof module.signIn, typeof module.OAuthError])`,
      );
      expect(exported).toEqual(['function', 'function']);
    } finally {
      await browser.close();
    }
  }, 30_000);
});
