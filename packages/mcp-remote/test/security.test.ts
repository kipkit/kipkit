/* eslint-disable @typescript-eslint/no-unsafe-member-access, @typescript-eslint/no-unsafe-assignment -- JSON-RPC replies are untyped */
import { readdirSync, readFileSync } from 'node:fs';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { MAX_BODY_BYTES, MAX_FILES } from '../src/limits.ts';
import worker from '../src/worker.ts';
import { callTool, post, rpc, URL_MCP } from './helpers.ts';

afterEach(() => {
  vi.restoreAllMocks();
});

const SECRET_PATTERNS = [
  /kipkit_pat_/,
  /-----BEGIN [A-Z ]*PRIVATE KEY-----/,
  /\bBearer\s+[\w.-]{20,}/,
];
const SENTINEL = 'sentinel-user-content-91c7';

describe('SEC-MCP-R01 request body cap', () => {
  it('rejects a declared body over the cap', async () => {
    const response = await post('x', {
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json, text/event-stream',
        'Content-Length': String(MAX_BODY_BYTES + 1),
      },
    });
    expect(response.status).toBe(413);
  });

  it('rejects a streamed body over the cap without a length', async () => {
    const chunk = new Uint8Array(64 * 1024);
    let sent = 0;
    const body = new ReadableStream<Uint8Array>({
      pull(controller) {
        if (sent > MAX_BODY_BYTES * 2) {
          controller.close();
          return;
        }
        sent += chunk.length;
        controller.enqueue(chunk);
      },
    });
    const response = await worker.fetch(
      new Request(URL_MCP, {
        method: 'POST',
        body,
        duplex: 'half',
        headers: { 'Content-Type': 'application/json' },
      } as RequestInit),
    );
    expect(response.status).toBe(413);
    expect(sent).toBeLessThan(MAX_BODY_BYTES * 2);
  });
});

describe('SEC-MCP-R02 file limits', () => {
  it('rejects too many files', async () => {
    const files = Array.from({ length: MAX_FILES + 1 }, (_, index) => ({
      path: `f${String(index)}.txt`,
      text: 'x',
    }));
    const reply = await rpc('tools/call', {
      name: 'kipkit_validate',
      arguments: { manifest: {}, files },
    });
    expect(reply.result.isError).toBe(true);
  });

  it('rejects a path or a file over the size limits', async () => {
    const longPath = await callTool('kipkit_validate', {
      manifest: {},
      files: [{ path: 'a'.repeat(300), text: 'x' }],
    });
    expect(longPath.isError).toBe(true);
    const bigFile = await callTool('kipkit_validate', {
      manifest: {},
      files: [{ path: 'a.txt', text: 'x'.repeat(600 * 1024) }],
    });
    expect(bigFile.isError).toBe(true);
  });

  it('turns invalid paths into errors instead of failing', async () => {
    const manifest = {
      manifestVersion: 1,
      id: 'dev.example.a',
      name: 'A',
      version: '1.0.0',
      author: { name: 'Me' },
      icon: 'icon.png',
      minHostApi: 1,
    };
    const report = (
      await callTool('kipkit_validate', { manifest, files: [{ path: '../evil.js', text: 'x' }] })
    ).structuredContent;
    expect(report.ok).toBe(false);
  });
});

describe('SEC-MCP-R03 no outbound requests', () => {
  it('never calls fetch, and the source has no network API', async () => {
    const spy = vi.spyOn(globalThis, 'fetch').mockRejectedValue(new Error('outbound request'));
    await rpc('tools/list');
    await callTool('kipkit_docs', { topic: 'sdk' });
    await callTool('kipkit_scaffold', {});
    await callTool('kipkit_validate', {
      manifest: { icon: 'https://evil.example/icon.png', entry: 'https://evil.example/' },
    });
    expect(spy).not.toHaveBeenCalled();
    const sources = readdirSync(new URL('../src/', import.meta.url), { withFileTypes: true })
      .filter((entry) => entry.isFile())
      .map((entry) => readFileSync(new URL(`../src/${entry.name}`, import.meta.url), 'utf8'));
    for (const source of sources)
      expect(source).not.toMatch(
        /\bfetch\((?!request: Request)|connect\(\)|WebSocket|XMLHttpRequest|node:(net|http|https|dns)/,
      );
  });
});

describe('SEC-MCP-R04 no secrets in or out', () => {
  it('has no token, password or key input on any tool', async () => {
    const tools = (await rpc('tools/list')).result.tools as {
      inputSchema: { properties?: Record<string, unknown> };
    }[];
    for (const tool of tools) {
      for (const name of Object.keys(tool.inputSchema.properties ?? {}))
        expect(name).not.toMatch(/token|secret|password|passphrase|key|credential/i);
    }
  });

  it('returns no secret patterns from any tool, prompt or resource', async () => {
    const outputs = [
      JSON.stringify(await callTool('kipkit_scaffold', {})),
      JSON.stringify(await rpc('prompts/get', { name: 'build_app' })),
      JSON.stringify(await rpc('prompts/get', { name: 'migrate_site' })),
      JSON.stringify(await rpc('resources/read', { uri: 'kipkit://sdk/types' })),
      JSON.stringify(
        await rpc('initialize', {
          protocolVersion: '2025-03-26',
          capabilities: {},
          clientInfo: { name: 't', version: '1' },
        }),
      ),
    ];
    for (const output of outputs)
      for (const pattern of SECRET_PATTERNS) expect(output).not.toMatch(pattern);
  });
});

describe('SEC-MCP-R05 no logging of request content', () => {
  it('writes nothing to the console while handling content', async () => {
    const spies = (['log', 'info', 'warn', 'error', 'debug'] as const).map((method) =>
      vi.spyOn(console, method),
    );
    await callTool('kipkit_validate', {
      manifest: { name: SENTINEL },
      files: [{ path: 'a.txt', text: SENTINEL, base64: 'eA==' }],
    });
    await callTool('kipkit_validate', { manifest: { name: SENTINEL } });
    await post(`{"broken ${SENTINEL}`);
    for (const spy of spies) expect(spy).not.toHaveBeenCalled();
  });

  it('does not echo submitted file content in errors', async () => {
    const result = await callTool('kipkit_validate', {
      manifest: {},
      files: [{ path: 'a.txt', text: SENTINEL, base64: 'eA==' }],
    });
    expect(JSON.stringify(result)).not.toContain(SENTINEL);
  });
});

describe('SEC-MCP-R06 HTTP surface', () => {
  it('answers the CORS preflight for MCP clients only', async () => {
    const response = await worker.fetch(new Request(URL_MCP, { method: 'OPTIONS' }));
    expect(response.status).toBe(204);
    expect(response.headers.get('Access-Control-Allow-Methods')).toBe('POST, OPTIONS');
    expect(response.headers.get('Access-Control-Allow-Credentials')).toBeNull();
  });

  it('refuses GET and DELETE on /mcp and unknown paths', async () => {
    for (const method of ['GET', 'DELETE', 'PUT']) {
      const response = await worker.fetch(new Request(URL_MCP, { method }));
      expect(response.status).toBe(405);
    }
    expect((await worker.fetch(new Request('https://mcp.kipkit.dev/other'))).status).toBe(404);
    expect((await worker.fetch(new Request('https://mcp.kipkit.dev/'))).status).toBe(200);
  });

  it('survives malformed JSON', async () => {
    const response = await post('{not json');
    expect(response.status).toBe(400);
  });
});

describe('SEC-MCP-R07 no publishing, signing or disk', () => {
  it('exposes only the three build helpers', async () => {
    const tools = (await rpc('tools/list')).result.tools as {
      name: string;
      annotations: { readOnlyHint: boolean; openWorldHint: boolean };
    }[];
    expect(tools.map((tool) => tool.name).sort()).toEqual([
      'kipkit_docs',
      'kipkit_scaffold',
      'kipkit_validate',
    ]);
    for (const tool of tools)
      expect(tool.annotations).toMatchObject({ readOnlyHint: true, openWorldHint: false });
    const sources = readdirSync(new URL('../src/', import.meta.url))
      .filter((file) => file.endsWith('.ts'))
      .map((file) => readFileSync(new URL(`../src/${file}`, import.meta.url), 'utf8'));
    for (const source of sources)
      expect(source).not.toMatch(/node:fs|createSignature|packFiles|loadSigningKey|\bpublish\(/);
  });
});

describe('SEC-MCP-R08 stateless', () => {
  it('keeps nothing between requests and issues no session id', async () => {
    const first = await post({ jsonrpc: '2.0', id: 1, method: 'tools/list' });
    const second = await post({ jsonrpc: '2.0', id: 2, method: 'tools/list' });
    expect(first.headers.get('Mcp-Session-Id')).toBeNull();
    expect(second.status).toBe(200);
    expect(await second.json()).toMatchObject({ id: 2 });
  });
});
