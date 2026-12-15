/* eslint-disable @typescript-eslint/no-explicit-any -- JSON-RPC replies are untyped */
import worker from '../src/worker.ts';

export const URL_MCP = 'https://mcp.kipkit.dev/mcp';

const HEADERS = {
  'Content-Type': 'application/json',
  Accept: 'application/json, text/event-stream',
};

export function post(body: unknown, init: RequestInit = {}): Promise<Response> {
  return Promise.resolve(
    worker.fetch(
      new Request(URL_MCP, {
        method: 'POST',
        headers: HEADERS,
        body: typeof body === 'string' ? body : JSON.stringify(body),
        ...init,
      }),
    ),
  );
}

let nextId = 1;

/** One JSON-RPC call, answered in a fresh request like every call of this server. */
export async function rpc(method: string, params: unknown = {}): Promise<Record<string, any>> {
  const response = await post({ jsonrpc: '2.0', id: nextId++, method, params });
  expectOk(response);
  return (await response.json()) as Record<string, any>;
}

function expectOk(response: Response): void {
  if (!response.ok) throw new Error(`HTTP ${String(response.status)}`);
}

export async function callTool(name: string, args: unknown): Promise<Record<string, any>> {
  const reply = await rpc('tools/call', { name, arguments: args });
  return reply.result as Record<string, any>;
}
