import { content } from './generated/content.ts';

export const DOC_TOPICS = [
  'manifest',
  'sdk',
  'permissions',
  'limits',
  'templates',
  'skill',
  'migrate',
] as const;

export type DocTopic = (typeof DOC_TOPICS)[number];

function templatesText(): string {
  const files = Object.keys(content.scaffold.template).map((file) => `- ${file}`);
  const sdkFiles = Object.keys(content.scaffold.sdk).map((file) => `- kipkit-sdk/${file}`);
  return [
    '# Templates',
    '',
    'Template `vanilla`: plain HTML, CSS and JavaScript with no build step. `kipkit_scaffold` returns:',
    '',
    ...files,
    '- manifest.json',
    ...sdkFiles,
    '',
    'The SDK folder is the browser-ready build of `@kipkit/sdk`; with a bundler use `import { host } from "@kipkit/sdk"` instead.',
  ].join('\n');
}

/** Reference text per topic, all taken from the repository at build time. */
export function docsFor(topic: DocTopic): string {
  switch (topic) {
    case 'manifest':
      return `${content.specs.packageFormat}\n\n# Manifest JSON Schema\n\n${content.manifestSchema}`;
    case 'sdk':
      return `${content.specs.sdkApi}\n\n# SDK types (TypeScript)\n\n${content.sdkTypes}`;
    case 'permissions':
      return content.specs.permissions;
    case 'limits':
      return content.limits;
    case 'templates':
      return templatesText();
    case 'skill':
      return content.skills.appBuilder.body;
    case 'migrate':
      return content.skills.migrate.body;
  }
}
