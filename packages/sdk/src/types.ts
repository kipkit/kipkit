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
  | 'clipboard.write'
  | 'auth';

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
  /** Epoch ms of the next time it fires. */
  at: number;
  repeat?: string;
  title: string;
  body?: string;
}

/** Key-value storage shared by the app and its background tasks. */
export interface HostStorage {
  get<T = unknown>(key: string): Promise<T | undefined>;
  set(key: string, value: JsonValue): Promise<void>;
  delete(key: string): Promise<void>;
  keys(prefix?: string): Promise<string[]>;
}

export type AuthRedirect = 'loopback' | 'scheme' | 'https';

export interface AuthOpenOptions {
  /** `https` only, at most 8 KiB; every `{redirect_uri}` is replaced with the real redirect URI. */
  url: string;
  /** Defaults to `loopback`; `https` is reserved and rejected with `E_NOT_SUPPORTED`. */
  redirect?: AuthRedirect;
  /** 30 to 600, default 300. */
  timeoutSeconds?: number;
}

export interface AuthResult {
  /** The full URL the system browser landed on. */
  callbackUrl: string;
  redirectUri: string;
}

/** Sign-in through the system browser. docs/specs/sdk-api.md#sign-in */
export interface HostAuth {
  open(options: AuthOpenOptions): Promise<AuthResult>;
}

/** Lifecycle events: the app came to the front (`resume`) or left it (`pause`). */
export type HostEvent = 'resume' | 'pause';

/** The `host` object. docs/specs/sdk-api.md#api */
export interface Host {
  readonly apiVersion: number;
  readonly runtime: 'android' | 'windows' | 'browser';
  readonly app: AppInfo;
  has(capability: Capability): boolean;
  /** Subscribes to a lifecycle event; returns the unsubscribe function. */
  on(event: HostEvent, callback: () => void): () => void;
  readonly storage: HostStorage;
  readonly auth: HostAuth;
  notify(notification: Notification): Promise<void>;
  /** `exact` is false when the OS only allows an inexact window. */
  schedule(schedule: Schedule): Promise<{ exact: boolean }>;
  cancel(id: string): Promise<void>;
  scheduled(): Promise<ScheduledItem[]>;
}

/** The `ctx` a background task receives. docs/specs/sdk-api.md#background-tasks */
export interface TaskContext {
  readonly taskId: string;
  /** Epoch ms when this run started. */
  readonly now: number;
  /** Epoch ms of the previous run, `undefined` on the first. */
  readonly lastRun?: number;
  /** Same store as `host.storage` (not IndexedDB or OPFS). */
  readonly storage: HostStorage;
  /** Same limits as `host.notify`, shared with the app: 20 per hour. No permission prompt: needs `notifications` granted. */
  notify(notification: Notification): Promise<void>;
  /** HTTPS to the hosts of `network.connect` only; redirects are checked again; response up to 5 MiB. */
  fetch(url: string, init?: TaskFetchInit): Promise<TaskResponse>;
}

export interface TaskFetchInit {
  method?: 'GET' | 'HEAD' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  headers?: Record<string, string>;
  /** At most 256 KiB; not for `GET` or `HEAD`. */
  body?: string;
}

export interface TaskResponse {
  readonly ok: boolean;
  readonly status: number;
  /** Lower-case header names. */
  readonly headers: Readonly<Record<string, string>>;
  text(): Promise<string>;
  json<T = unknown>(): Promise<T>;
}

/** The default export of a task script. */
export type TaskFunction = (ctx: TaskContext) => void | Promise<void>;
