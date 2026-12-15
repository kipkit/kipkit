import type { Manifest } from './generated/manifest.ts';
import type { RegistryApp } from './generated/registry-app.ts';
import type { RegistryCatalog } from './generated/registry-catalog.ts';
import {
  validateManifestSchema,
  validateRegistryAppSchema,
  validateRegistryCatalogSchema,
} from './generated/validators.ts';
import { fail, ok, type Result } from './result.ts';

interface SchemaError {
  keyword: string;
  instancePath: string;
  message?: string;
  params: unknown;
}

type SchemaValidator<T> = ((value: unknown) => value is T) & { errors?: SchemaError[] | null };

const checkManifestSchema = validateManifestSchema as unknown as SchemaValidator<Manifest>;
const checkRegistryAppSchema = validateRegistryAppSchema as unknown as SchemaValidator<RegistryApp>;
const checkRegistryCatalogSchema =
  validateRegistryCatalogSchema as unknown as SchemaValidator<RegistryCatalog>;

// docs/specs/package-format.md#semantic-rules-beyond-the-schema
const DEFAULT_ENTRY = 'index.html';
const MIN_TASK_MINUTES = 15;
const MINUTES_PER_UNIT = { m: 1, h: 60, d: 1440 } as const;

function describe(error: SchemaError): string {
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
  if (!checkManifestSchema(value)) {
    return (checkManifestSchema.errors ?? []).map((error) => `manifest.json ${describe(error)}`);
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
  if (checkRegistryAppSchema(value)) return { ok: true, value };
  const [firstError] = checkRegistryAppSchema.errors ?? [];
  return { ok: false, error: firstError ? describe(firstError) : 'is invalid' };
}

export function validateRegistryCatalog(value: unknown): Result<RegistryCatalog, string> {
  if (checkRegistryCatalogSchema(value)) return { ok: true, value };
  const [firstError] = checkRegistryCatalogSchema.errors ?? [];
  return { ok: false, error: firstError ? describe(firstError) : 'is invalid' };
}

/** Paths the manifest references, which must exist in the package. */
export function referencedPaths(manifest: Manifest): string[] {
  const scripts = (manifest.tasks ?? []).map((task) => task.script);
  return [manifest.entry ?? DEFAULT_ENTRY, manifest.icon, ...scripts];
}
