/** A capability an app can check with `host.has()`. docs/specs/sdk-api.md#capabilities */
export type Capability =
  | 'storage'
  | 'notify'
  | 'schedule'
  | 'schedule.exact'
  | 'background'
  | 'secrets'
  | 'files.open'
  | 'files.save'
  | 'clipboard.write';

export type HostErrorCode =
  | 'E_NOT_SUPPORTED'
  | 'E_PERMISSION_DENIED'
  | 'E_INVALID_ARGUMENT'
  | 'E_QUOTA_EXCEEDED'
  | 'E_RATE_LIMITED'
  | 'E_CANCELLED'
  | 'E_INTERNAL';

export type JsonValue =
  string | number | boolean | null | JsonValue[] | { [key: string]: JsonValue };

/** Rejection reason of every `host.*` promise. */
export class HostError extends Error {
  readonly code: HostErrorCode;

  constructor(code: HostErrorCode, message: string) {
    super(message);
    this.name = 'HostError';
    this.code = code;
  }
}

export interface AppInfo {
  id: string;
  version: string;
  name: string;
}

export interface Notification {
  title: string;
  body?: string;
  tag?: string;
}

export interface Schedule {
  /** `[a-z0-9-]{1,64}`; reusing an id replaces the previous schedule. */
  id: string;
  /** ISO 8601 local time or epoch milliseconds. */
  at: string | number;
  title: string;
  body?: string;
  repeat?: 'daily' | 'weekly';
}

export interface ScheduledItem {
  id: string;
  at: number;
  repeat?: string;
}

/** Key-value storage shared by the app and its background tasks. */
export interface HostStorage {
  get<T = unknown>(key: string): Promise<T | undefined>;
  set(key: string, value: JsonValue): Promise<void>;
  delete(key: string): Promise<void>;
  keys(prefix?: string): Promise<string[]>;
}

/** The `host` object. docs/specs/sdk-api.md#api */
export interface Host {
  readonly apiVersion: number;
  readonly runtime: 'android' | 'windows' | 'browser';
  readonly app: AppInfo;
  has(capability: Capability): boolean;
  readonly storage: HostStorage;
  notify(notification: Notification): Promise<void>;
  /** `exact` is false when the OS only allows an inexact window. */
  schedule(schedule: Schedule): Promise<{ exact: boolean }>;
  cancel(id: string): Promise<void>;
  scheduled(): Promise<ScheduledItem[]>;
}
