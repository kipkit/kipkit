import { fileURLToPath } from 'node:url';
import { McpServer } from '@modelcontextprotocol/sdk/server/mcp.js';
import { CoreError, type CoreContext } from '@kipkit/cli/core';
import { z } from 'zod';
import { pack, publishApp, status, validate, type ToolEnvironment } from './tools.ts';

type ToolResult = {
  content: { type: 'text'; text: string }[];
  structuredContent?: Record<string, unknown>;
  isError?: boolean;
};

async function respond(work: () => Promise<Record<string, unknown>>): Promise<ToolResult> {
  try {
    const data = await work();
    return { content: [{ type: 'text', text: JSON.stringify(data) }], structuredContent: data };
  } catch (error) {
    const failure =
      error instanceof CoreError
        ? { code: error.code, message: error.message, ...(error.hint ? { hint: error.hint } : {}) }
        : { code: 'E_INTERNAL', message: 'Internal error' };
    return { content: [{ type: 'text', text: JSON.stringify({ error: failure }) }], isError: true };
  }
}

async function clientRoots(server: McpServer, fallback: string): Promise<string[]> {
  if (server.server.getClientCapabilities()?.roots === undefined) return [fallback];
  const { roots } = await server.server.listRoots();
  const paths = roots
    .filter((root) => root.uri.startsWith('file:'))
    .map((root) => fileURLToPath(root.uri));
  return paths.length > 0 ? paths : [fallback];
}

/** The four MVP tools. docs/specs/mcp-server.md#tools */
export function createKipkitMcpServer(context: CoreContext, workingDirectory: string): McpServer {
  const server = new McpServer({ name: 'kipkit', version: '0.0.0' });
  const environment: ToolEnvironment = {
    context,
    roots: () => clientRoots(server, workingDirectory),
  };
  server.registerTool(
    'kipkit_status',
    {
      description:
        'Author key fingerprint, configured publish targets and whether adb is available.',
      annotations: { readOnlyHint: true },
    },
    () => respond(() => status(environment)),
  );
  server.registerTool(
    'kipkit_validate',
    {
      description: 'Validate an app folder (every error) or a .kip file.',
      inputSchema: { path: z.string().describe('App folder or .kip file inside the workspace') },
      annotations: { readOnlyHint: true },
    },
    (args) => respond(() => validate(environment, args)),
  );
  server.registerTool(
    'kipkit_pack',
    {
      description:
        'Validate, sign with the author key from the OS keychain and pack a built app folder.',
      inputSchema: { dir: z.string(), out: z.string().optional() },
    },
    (args) => respond(() => pack(environment, args)),
  );
  server.registerTool(
    'kipkit_publish',
    {
      description:
        'Publish an app folder or .kip to a target the user configured (see kipkit_status). Ask the user first.',
      inputSchema: {
        path: z.string(),
        target: z.string().describe('A configured target name'),
        listed: z
          .boolean()
          .optional()
          .describe(
            'false hides the app from the registry catalog; omit to keep the current choice',
          ),
      },
      annotations: { openWorldHint: true, destructiveHint: false },
    },
    (args) => respond(() => publishApp(environment, args)),
  );
  return server;
}
