import js from '@eslint/js';
import { defineConfig } from 'eslint/config';
import tseslint from 'typescript-eslint';

export default defineConfig(
  {
    ignores: [
      '**/dist/',
      '**/node_modules/',
      'launcher-android/',
      'coverage/',
      '**/.wrangler/',
      'fixtures/packages/**/src/',
      'packages/cli/templates/',
      'examples/',
      'packages/docs-site/assets/',
      'packages/manifest/src/generated/validators.ts',
    ],
  },
  js.configs.recommended,
  tseslint.configs.strictTypeChecked,
  {
    languageOptions: {
      parserOptions: { projectService: { allowDefaultProject: ['eslint.config.js'] } },
    },
    rules: {
      'no-console': ['error', { allow: ['error', 'warn'] }],
    },
  },
);
