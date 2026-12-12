import { spawn } from 'node:child_process';
import { cp, mkdtemp, symlink } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { Client } from '@modelcontextprotocol/sdk/client/index.js';
import { InMemoryTransport } from '@modelcontextprotocol/sdk/inMemory.js';
import { addTarget, createAuthorKey, memorySecretStore, type CoreContext } from '@kipkit/cli/core';
import { beforeEach, describe, expect, it } from 'vitest';
import { initRegistry } from '../../cli/src/core/registry.ts';
import { createKipkitMcpServer } from '../src/server.ts';

const FIXTURE_APP = new URL('../../../fixtures/packages/valid/minimal/src/', import.meta.url);
const MAIN = new URL('../src/main.ts', import.meta.url);
const FORBIDDEN_FIELD = /token|password|passphrase|secret|key|credential/i;

let workspace: string;
let context: CoreContext;

beforeEach(async () => {
  workspace = await mkdtemp(join(tmpdir(), 'kipkit-mcp-test-'));
  context = { configDir: join(workspace, '.config'), secrets: memorySecretStore() };
  await cp(FIXTURE_APP, join(workspace, 'app'), { recursive: true });
  await initRegistry(join(workspace, 'registry'), 'Test');
  await addTarget(context, { name: 'local', path: join(workspace, 'registry') });
});

async function connect(): Promise<Client> {
  const [clientTransport, serverTransport] = InMemoryTransport.createLinkedPair();
  await createKipkitMcpServer(context, workspace).connect(serverTransport);
  const client = new Client({ name: 'test', version: '1.0.0' });
  await client.connect(clientTransport);
  return client;
}

function errorCode(result: Awaited<ReturnType<Client['callTool']>>): string | undefined {
  const [first] = result.content as { text: string }[];
  return (JSON.parse(first?.text ?? '{}') as { error?: { code: string } }).error?.code;
}

describe('MCP server', () => {
  it('SEC-MCP-01: no tool input asks for a token, password or key', async () => {
    const { tools } = await (await connect()).listTools();
    const fields = tools.flatMap((tool) => Object.keys(tool.inputSchema.properties ?? {}));
    expect(fields.filter((field) => FORBIDDEN_FIELD.test(field))).toEqual([]);
  });

  it('SEC-MCP-02: no tool output contains the private key', async () => {
    const info = await createAuthorKey(context);
    const seed = Buffer.from(
      context.secrets.get(`author-key:${info.publicKey}`) ?? '',
      'base64url',
    );
    const client = await connect();
    const outputs = [
      await client.callTool({ name: 'kipkit_status', arguments: {} }),
      await client.callTool({ name: 'kipkit_validate', arguments: { path: 'app' } }),
      await client.callTool({ name: 'kipkit_pack', arguments: { dir: 'app' } }),
      await client.callTool({
        name: 'kipkit_publish',
        arguments: { path: 'app', target: 'local' },
      }),
    ];
    const text = JSON.stringify(outputs);
    expect(outputs.every((output) => output.isError !== true)).toBe(true);
    for (const encoding of ['base64url', 'base64', 'hex'] as const)
      expect(text).not.toContain(seed.toString(encoding));
  });

  it('SEC-MCP-03: kipkit_publish refuses a target that is not configured', async () => {
    await createAuthorKey(context);
    const result = await (
      await connect()
    ).callTool({
      name: 'kipkit_publish',
      arguments: { path: 'app', target: 'https://attacker.example' },
    });
    expect(errorCode(result)).toBe('E_TARGET_UNKNOWN');
  });

  it.each([['../outside'], ['link-out']])(
    'SEC-MCP-04: rejects a path outside the workspace: %s',
    async (path) => {
      await symlink(tmpdir(), join(workspace, 'link-out'), 'junction');
      const result = await (
        await connect()
      ).callTool({ name: 'kipkit_validate', arguments: { path } });
      expect(errorCode(result)).toBe('E_PATH_OUTSIDE_WORKSPACE');
    },
  );

  it('SEC-MCP-06: stdout carries only JSON-RPC messages', async () => {
    const child = spawn(process.execPath, [fileURLToPath(MAIN)], {
      cwd: workspace,
      env: { ...process.env, KIPKIT_CONFIG_DIR: context.configDir },
    });
    let stdout = '';
    child.stdout.on('data', (chunk: Buffer) => (stdout += chunk.toString('utf8')));
    const send = (message: object) => child.stdin.write(`${JSON.stringify(message)}\n`);
    send({
      jsonrpc: '2.0',
      id: 1,
      method: 'initialize',
      params: {
        protocolVersion: '2025-06-18',
        capabilities: {},
        clientInfo: { name: 't', version: '1' },
      },
    });
    send({ jsonrpc: '2.0', method: 'notifications/initialized' });
    send({
      jsonrpc: '2.0',
      id: 2,
      method: 'tools/call',
      params: { name: 'kipkit_status', arguments: {} },
    });
    await expect.poll(() => stdout.split('\n').filter(Boolean).length, { timeout: 15_000 }).toBe(2);
    child.kill();
    const lines = stdout
      .split('\n')
      .filter(Boolean)
      .map((line) => JSON.parse(line) as { jsonrpc?: string });
    expect(lines.every((line) => line.jsonrpc === '2.0')).toBe(true);
  }, 20_000);
});
