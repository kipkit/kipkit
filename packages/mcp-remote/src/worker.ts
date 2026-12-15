import { WebStandardStreamableHTTPServerTransport } from '@modelcontextprotocol/sdk/server/webStandardStreamableHttp.js';
import { MAX_BODY_BYTES } from './limits.ts';
import { createServer } from './server.ts';

const MCP_PATH = '/mcp';

// Cross-origin use by browser based MCP clients; no cookies or credentials exist.
const CORS_HEADERS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'POST, OPTIONS',
  'Access-Control-Allow-Headers': 'Content-Type, Accept, Mcp-Protocol-Version',
  'Access-Control-Max-Age': '86400',
} as const;

const SECURITY_HEADERS = {
  'X-Content-Type-Options': 'nosniff',
  'Cache-Control': 'no-store',
} as const;

const HOME_PAGE = `<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>Kipkit MCP server</title></head>
<body style="font-family:system-ui,sans-serif;max-width:40rem;margin:3rem auto;padding:0 1rem;line-height:1.5">
<h1>Kipkit MCP server</h1>
<p>This is a free, remote <a href="https://modelcontextprotocol.io">MCP</a> server that teaches an AI how to build <a href="https://kipkit.dev">Kipkit</a> apps: reference docs, a starter app and a validator. It publishes and signs nothing and stores nothing.</p>
<p>Add this address as a custom connector (Claude, ChatGPT) or MCP server in your AI app:</p>
<p><code>https://mcp.kipkit.dev/mcp</code></p>
<p>Source: <a href="https://github.com/kipkit/kipkit">github.com/kipkit/kipkit</a></p>
</body></html>
`;

function withHeaders(response: Response, headers: Record<string, string>): Response {
  const result = new Response(response.body, response);
  for (const [name, value] of Object.entries(headers)) result.headers.set(name, value);
  return result;
}

function plain(status: number, text: string, headers: Record<string, string> = {}): Response {
  return new Response(text, {
    status,
    headers: { 'Content-Type': 'text/plain; charset=utf-8', ...SECURITY_HEADERS, ...headers },
  });
}

/** Reads at most MAX_BODY_BYTES, whatever Content-Length says (or omits). */
async function readBody(request: Request): Promise<string | undefined> {
  const declared = Number(request.headers.get('Content-Length') ?? 0);
  if (declared > MAX_BODY_BYTES || request.body === null)
    return declared > MAX_BODY_BYTES ? undefined : '';
  const reader = request.body.getReader();
  const chunks: Uint8Array[] = [];
  let total = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    total += value.length;
    if (total > MAX_BODY_BYTES) {
      await reader.cancel();
      return undefined;
    }
    chunks.push(value);
  }
  return new TextDecoder().decode(await new Blob(chunks as BlobPart[]).arrayBuffer());
}

async function handleMcp(request: Request): Promise<Response> {
  if (request.method === 'OPTIONS')
    return new Response(null, { status: 204, headers: CORS_HEADERS });
  if (request.method !== 'POST') {
    return plain(405, 'Method not allowed: this server is stateless, use POST', {
      ...CORS_HEADERS,
      Allow: 'POST, OPTIONS',
    });
  }
  const body = await readBody(request);
  if (body === undefined) return plain(413, 'Request body too large', CORS_HEADERS);
  const server = createServer();
  const transport = new WebStandardStreamableHTTPServerTransport({ enableJsonResponse: true });
  await server.connect(transport);
  const response = await transport.handleRequest(
    new Request(request.url, { method: 'POST', headers: request.headers, body }),
  );
  return withHeaders(response, { ...CORS_HEADERS, ...SECURITY_HEADERS });
}

export default {
  fetch(request: Request): Promise<Response> | Response {
    const { pathname } = new URL(request.url);
    if (pathname === MCP_PATH) return handleMcp(request);
    if (pathname === '/' && (request.method === 'GET' || request.method === 'HEAD')) {
      return new Response(request.method === 'HEAD' ? null : HOME_PAGE, {
        headers: { 'Content-Type': 'text/html; charset=utf-8', ...SECURITY_HEADERS },
      });
    }
    return plain(404, 'Not found');
  },
};
