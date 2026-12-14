import { Ajv2020, type ErrorObject } from 'ajv/dist/2020.js';
import addFormatsModule from 'ajv-formats';
import manifestSchema from '../../../docs/schemas/manifest.schema.json' with { type: 'json' };
import registryAppSchema from '../../../docs/schemas/registry-app.schema.json' with { type: 'json' };
import registryCatalogSchema from '../../../docs/schemas/registry-catalog.schema.json' with { type: 'json' };
import type { Manifest } from './generated/manifest.ts';
import type { RegistryApp } from './generated/registry-app.ts';
import type { RegistryCatalog } from './generated/registry-catalog.ts';
import { fail, ok, type Result } from './result.ts';

// ajv-formats is CommonJS: its default export arrives as the module namespace under NodeNext
const addFormats = addFormatsModule as unknown as (ajv: Ajv2020) => Ajv2020;

const ajv = addFormats(new Ajv2020({ allErrors: true, strict: true }));
ajv.addSchema(manifestSchema);
const validateManifestSchema = ajv.compile<Manifest>(manifestSchema);
const validateRegistryAppSchema = ajv.compile<RegistryApp>(registryAppSchema);
const validateRegistryCatalogSchema = ajv.compile<RegistryCatalog>(registryCatalogSchema);

// docs/specs/package-format.md#semantic-rules-beyond-the-schema
const DEFAULT_ENTRY = 'index.html';
const MIN_TASK_MINUTES = 15;
const MINUTES_PER_UNIT = { m: 1, h: 60, d: 1440 } as const;

function describe(error: ErrorObject): string {
  const detail = error.keyword === 'enum' ? ` (${JSON.stringify(error.params)})` : '';
  return `${error.instancePath || '/'} ${error.message ?? 'is invalid'}${detail}`;
}

function taskMinutes(every: string): number {
  const unit = every.slice(-1) as keyof typeof MINUTES_PER_UNIT;
  return Number(every.slice(0, -1)) * MINUTES_PER_UNIT[unit];
}

function taskErrors(manifest: Manifest): string[] {
  const tasks = manifest.tasks ?? [];
  const errors: string[] = [];
  if (tasks.length > 0 && !(manifest.permissions ?? []).includes('background')) {
    errors.push('tasks require the "background" permission');
  }
  if (new Set(tasks.map((task) => task.id)).size !== tasks.length) {
    errors.push('Task ids must be unique');
  }
  for (const task of tasks) {
    if (taskMinutes(task.every) < MIN_TASK_MINUTES) {
      errors.push(`Task ${task.id} runs more often than every 15m`);
    }
    if (task.at !== undefined && !task.every.endsWith('d')) {
      errors.push(`Task ${task.id} sets "at" without "every" in days`);
    }
  }
  return errors;
}

/** Every schema and semantic error of a parsed manifest; empty when it is valid. */
export function listManifestErrors(value: unknown): string[] {
  if (!validateManifestSchema(value)) {
    return (validateManifestSchema.errors ?? []).map((error) => `manifest.json ${describe(error)}`);
  }
  return taskErrors(value);
}

/** Validates a parsed manifest against the schema and the semantic rules that need no package files. */
export function validateManifest(value: unknown): Result<Manifest> {
  const [firstError] = listManifestErrors(value);
  if (firstError !== undefined) return fail('E_MANIFEST_INVALID', firstError);
  return ok(value as Manifest);
}

/** Validates registry metadata (`/apps/{code}.json`) against its schema. */
export function validateRegistryApp(value: unknown): Result<RegistryApp, string> {
  if (validateRegistryAppSchema(value)) return { ok: true, value };
  const [firstError] = validateRegistryAppSchema.errors ?? [];
  return { ok: false, error: firstError ? describe(firstError) : 'is invalid' };
}

export function validateRegistryCatalog(value: unknown): Result<RegistryCatalog, string> {
  if (validateRegistryCatalogSchema(value)) return { ok: true, value };
  const [firstError] = validateRegistryCatalogSchema.errors ?? [];
  return { ok: false, error: firstError ? describe(firstError) : 'is invalid' };
}

/** Paths the manifest references, which must exist in the package. */
export function referencedPaths(manifest: Manifest): string[] {
  const scripts = (manifest.tasks ?? []).map((task) => task.script);
  return [manifest.entry ?? DEFAULT_ENTRY, manifest.icon, ...scripts];
}
