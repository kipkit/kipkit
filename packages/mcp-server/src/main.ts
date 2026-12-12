#!/usr/bin/env node
import { StdioServerTransport } from '@modelcontextprotocol/sdk/server/stdio.js';
import { defaultContext } from '@kipkit/cli/core';
import { createKipkitMcpServer } from './server.ts';

const server = createKipkitMcpServer(defaultContext(), process.cwd());
await server.connect(new StdioServerTransport());
