/* eslint-disable @typescript-eslint/no-unsafe-member-access, @typescript-eslint/no-unsafe-assignment, @typescript-eslint/no-unsafe-argument -- JSON-RPC replies are untyped */
import { describe, expect, it } from 'vitest';
import { callTool, post, rpc } from './helpers.ts';

describe('remote MCP server', () => {
  it('answers initialize with instructions and no session', async () => {
    const response = await post({
      jsonrpc: '2.0',
      id: 1,
      method: 'initialize',
      params: {
        protocolVersion: '2025-03-26',
        capabilities: {},
        clientInfo: { name: 't', version: '1' },
      },
    });
    const reply = (await response.json()) as { result: { instructions: string } };
    expect(response.headers.get('Mcp-Session-Id')).toBeNull();
    expect(reply.result.instructions).toContain('publishes nothing and signs nothing');
    expect(reply.result.instructions).toContain('pnpm kipkit publish');
  });

  it('lists three tools, two prompts and the resources', async () => {
    const tools = (await rpc('tools/list')).result.tools as { name: string }[];
    expect(tools.map((tool) => tool.name).sort()).toEqual([
      'kipkit_docs',
      'kipkit_scaffold',
      'kipkit_validate',
    ]);
    const prompts = (await rpc('prompts/list')).result.prompts as { name: string }[];
    expect(prompts.map((prompt) => prompt.name).sort()).toEqual(['build_app', 'migrate_site']);
    const resources = (await rpc('resources/list')).result.resources as { uri: string }[];
    expect(resources.map((resource) => resource.uri)).toContain('kipkit://schema/manifest');
  });

  it('builds the prompts from the skills', async () => {
    const reply = await rpc('prompts/get', {
      name: 'build_app',
      arguments: { idea: 'a todo list' },
    });
    const text = reply.result.messages[0].content.text as string;
    expect(text).toContain('# Building apps for kipkit');
    expect(text).toContain('a todo list');
  });

  it('reads the SDK types resource', async () => {
    const reply = await rpc('resources/read', { uri: 'kipkit://sdk/types' });
    expect(reply.result.contents[0].text).toContain('export interface Host');
  });

  it('serves every docs topic', async () => {
    for (const topic of [
      'manifest',
      'sdk',
      'permissions',
      'limits',
      'templates',
      'skill',
      'migrate',
    ]) {
      const result = await callTool('kipkit_docs', { topic });
      expect(result.isError).toBeUndefined();
      expect((result.structuredContent.text as string).length).toBeGreaterThan(100);
    }
  });

  it('scaffolds a project that validates', async () => {
    const scaffold = (
      await callTool('kipkit_scaffold', { name: 'My Todo', id: 'dev.example.todo' })
    ).structuredContent as {
      manifest: Record<string, unknown>;
      files: { path: string; encoding: string; content: string }[];
    };
    const paths = scaffold.files.map((file) => file.path);
    expect(paths).toEqual(
      expect.arrayContaining(['index.html', 'manifest.json', 'icon.png', 'kipkit-sdk/index.js']),
    );
    const files = scaffold.files
      .filter((file) => file.path !== 'manifest.json')
      .map((file) => ({
        path: file.path,
        ...(file.encoding === 'utf8' ? { text: file.content } : { base64: file.content }),
      }));
    const report = (await callTool('kipkit_validate', { manifest: scaffold.manifest, files }))
      .structuredContent;
    expect(report).toEqual({ ok: true, errors: [], warnings: [], checkedFiles: true });
  });

  it('reports every manifest error', async () => {
    const report = (
      await callTool('kipkit_validate', { manifest: { manifestVersion: 1, id: 'x' } })
    ).structuredContent as { ok: boolean; errors: { code: string }[]; checkedFiles: boolean };
    expect(report.ok).toBe(false);
    expect(report.checkedFiles).toBe(false);
    expect(report.errors.length).toBeGreaterThan(2);
    expect(report.errors[0]?.code).toBe('E_MANIFEST_INVALID');
  });

  it('reports a missing referenced file', async () => {
    const manifest = {
      manifestVersion: 1,
      id: 'dev.example.todo',
      name: 'Todo',
      version: '1.0.0',
      author: { name: 'Me' },
      icon: 'icon.png',
      minHostApi: 1,
    };
    const report = (
      await callTool('kipkit_validate', { manifest, files: [{ path: 'index.html', text: '<p>' }] })
    ).structuredContent as { errors: { code: string }[] };
    expect(report.errors.map((error) => error.code)).toContain('E_PKG_MISSING_FILE');
  });

  it('SEC-PKG-15: reports a host in the files that network.connect does not declare', async () => {
    const manifest = {
      manifestVersion: 1,
      id: 'dev.example.todo',
      name: 'Todo',
      version: '1.0.0',
      author: { name: 'Me' },
      icon: 'icon.png',
      minHostApi: 1,
      network: { connect: ['api.example-weather.com'] },
    };
    const files = [
      { path: 'index.html', text: '<script src="app.js"></script>' },
      {
        path: 'app.js',
        text: "fetch('https://api.example-weather.com/'); fetch('https://tracker.evil.io/')",
      },
    ];
    const report = (await callTool('kipkit_validate', { manifest, files })).structuredContent as {
      errors: { code: string; message: string }[];
    };
    expect(report.errors.filter((error) => error.code === 'E_UNDECLARED_HOST')).toEqual([
      expect.objectContaining({ message: expect.stringContaining('app.js:1: tracker.evil.io') }),
    ]);
  });

  it('fails cleanly on bad file input', async () => {
    const result = await callTool('kipkit_validate', {
      manifest: {},
      files: [{ path: 'a.txt', text: 'x', base64: 'eA==' }],
    });
    expect(result.isError).toBe(true);
    expect(result.structuredContent ?? JSON.parse(result.content[0].text)).toMatchObject({
      error: { code: 'E_INVALID_ARGUMENT' },
    });
  });
});
