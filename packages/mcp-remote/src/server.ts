import { McpServer } from '@modelcontextprotocol/sdk/server/mcp.js';
import { z } from 'zod';
import { content } from './generated/content.ts';
import { INSTRUCTIONS } from './instructions.ts';
import {
  docsInput,
  readDocs,
  scaffold,
  scaffoldInput,
  ToolError,
  validate,
  validateInput,
} from './tools.ts';

const NAME = 'kipkit';
const VERSION = '0.1.0';

interface ToolResult {
  content: { type: 'text'; text: string }[];
  structuredContent?: Record<string, unknown>;
  isError?: boolean;
  [key: string]: unknown;
}

function respond(work: () => Record<string, unknown>): ToolResult {
  try {
    const data = work();
    return { content: [{ type: 'text', text: JSON.stringify(data) }], structuredContent: data };
  } catch (error) {
    const failure =
      error instanceof ToolError || (error instanceof Error && 'code' in error)
        ? { code: (error as ToolError).code, message: error.message }
        : { code: 'E_INTERNAL', message: 'Internal error' };
    return { content: [{ type: 'text', text: JSON.stringify({ error: failure }) }], isError: true };
  }
}

const NO_VALIDATOR = {
  getValidator: () => {
    throw new Error('Not used: this server never asks the client for input');
  },
};

function resourceText(uri: string, mimeType: string, text: string) {
  return { contents: [{ uri, mimeType, text }] };
}

function registerResources(server: McpServer): void {
  const resources = [
    [
      'sdk-types',
      'kipkit://sdk/types',
      'SDK types (host.d.ts equivalent)',
      'text/plain',
      content.sdkTypes,
    ],
    [
      'manifest-schema',
      'kipkit://schema/manifest',
      'Manifest JSON Schema',
      'application/schema+json',
      content.manifestSchema,
    ],
    [
      'spec-sdk-api',
      'kipkit://spec/sdk-api',
      'SDK API spec',
      'text/markdown',
      content.specs.sdkApi,
    ],
    [
      'spec-package-format',
      'kipkit://spec/package-format',
      'Package format and manifest spec',
      'text/markdown',
      content.specs.packageFormat,
    ],
    [
      'spec-permissions',
      'kipkit://spec/permissions',
      'Permissions spec',
      'text/markdown',
      content.specs.permissions,
    ],
  ] as const;
  for (const [name, uri, title, mimeType, text] of resources) {
    server.registerResource(name, uri, { title, mimeType }, () =>
      resourceText(uri, mimeType, text),
    );
  }
}

const REMOTE_NOTE =
  'You are connected to the REMOTE Kipkit server: it has kipkit_docs, kipkit_scaffold and kipkit_validate only. Where the playbook below mentions kipkit_status, kipkit_pack, kipkit_publish or kipkit new, give the user the equivalent `pnpm kipkit` command to run on their own machine (signing and publishing never happen here).';

function registerPrompts(server: McpServer): void {
  server.registerPrompt(
    'build_app',
    {
      title: 'Build a Kipkit app',
      description: content.skills.appBuilder.description,
      argsSchema: { idea: z.string().max(2000).optional().describe('What the app should do') },
    },
    ({ idea }) => ({
      messages: [
        {
          role: 'user',
          content: {
            type: 'text',
            text: `${REMOTE_NOTE}\n\n${content.skills.appBuilder.body}\n\nThe app to build: ${idea ?? '(ask the user what they want)'}`,
          },
        },
      ],
    }),
  );
  server.registerPrompt(
    'migrate_site',
    {
      title: 'Migrate a website to Kipkit',
      description: content.skills.migrate.description,
      argsSchema: {
        site: z.string().max(2000).optional().describe('The site or project to migrate'),
      },
    },
    ({ site }) => ({
      messages: [
        {
          role: 'user',
          content: {
            type: 'text',
            text: `${REMOTE_NOTE}\n\n${content.skills.migrate.body}\n\nThe site to migrate: ${site ?? '(ask the user which one)'}`,
          },
        },
      ],
    }),
  );
}

/** One server per request: the remote server keeps no state between calls. */
export function createServer(): McpServer {
  const server = new McpServer(
    { name: NAME, version: VERSION },
    { instructions: INSTRUCTIONS, jsonSchemaValidator: NO_VALIDATOR },
  );
  const readOnly = { readOnlyHint: true, openWorldHint: false } as const;
  server.registerTool(
    'kipkit_docs',
    {
      description:
        'Reference for building Kipkit apps: manifest, sdk, permissions, limits, templates, skill (full app-builder playbook), migrate.',
      inputSchema: docsInput,
      annotations: readOnly,
    },
    (args) => respond(() => readDocs(args)),
  );
  server.registerTool(
    'kipkit_scaffold',
    {
      description:
        'Returns the files of a new vanilla Kipkit app (manifest, page, script, icon, SDK) as text/base64. Nothing is written anywhere: save them yourself.',
      inputSchema: scaffoldInput,
      annotations: readOnly,
    },
    (args) => respond(() => scaffold(args)),
  );
  server.registerTool(
    'kipkit_validate',
    {
      description:
        'Validates a manifest, and with `files` also paths, icon and referenced files, against the Kipkit rules. Returns { ok, errors[] }.',
      inputSchema: validateInput,
      annotations: readOnly,
    },
    (args) => respond(() => validate(args)),
  );
  registerResources(server);
  registerPrompts(server);
  return server;
}
