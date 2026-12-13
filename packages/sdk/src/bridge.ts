import { checkAuthOptions } from './auth.ts';
import {
  HostError,
  type AuthResult,
  type AppInfo,
  type Capability,
  type Host,
  type HostErrorCode,
  type HostEvent,
  type JsonValue,
} from './types.ts';

// docs/specs/sdk-api.md#bridge-protocol
const PROTOCOL_VERSION = 1;

/** Object the launcher injects with `addWebMessageListener` (`__kipkit`). */
export interface BridgeChannel {
  postMessage(message: string): void;
  onmessage: ((event: { data: unknown }) => void) | null;
}

/** Data the launcher injects as `__kipkitInit` before the page runs. */
export interface BridgeInit {
  apiVersion: number;
  runtime: 'android' | 'windows';
  app: AppInfo;
  capabilities: Capability[];
}

type Reply =
  | { id: string; ok: true; r: unknown }
  | { id: string; ok: false; e: { code: HostErrorCode; message: string } };

const ERROR_CODES = new Set<string>([
  'E_NOT_SUPPORTED',
  'E_PERMISSION_DENIED',
  'E_INVALID_ARGUMENT',
  'E_QUOTA_EXCEEDED',
  'E_RATE_LIMITED',
  'E_CANCELLED',
  'E_INTERNAL',
]);

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

/** Parses a host message; anything that is not a well-formed reply is ignored. */
export function parseReply(data: unknown): Reply | undefined {
  if (typeof data !== 'string') return undefined;
  let message: unknown;
  try {
    message = JSON.parse(data);
  } catch {
    return undefined;
  }
  if (!isRecord(message) || message['v'] !== PROTOCOL_VERSION || typeof message['id'] !== 'string')
    return undefined;
  if (message['ok'] === true) return { id: message['id'], ok: true, r: message['r'] };
  const error = message['e'];
  const isError =
    message['ok'] === false &&
    isRecord(error) &&
    ERROR_CODES.has(String(error['code'])) &&
    typeof error['message'] === 'string';
  if (!isError) return undefined;
  return {
    id: message['id'],
    ok: false,
    e: { code: error['code'] as HostErrorCode, message: String(error['message']) },
  };
}

/** Parses a host event (`{ v: 1, ev: "resume" }`); anything else is ignored. */
export function parseEvent(data: unknown): HostEvent | undefined {
  if (typeof data !== 'string') return undefined;
  try {
    const message: unknown = JSON.parse(data);
    if (!isRecord(message) || message['v'] !== PROTOCOL_VERSION || 'id' in message)
      return undefined;
    const event = message['ev'];
    return event === 'resume' || event === 'pause' ? event : undefined;
  } catch {
    return undefined;
  }
}

/** Keeps the subscribers of each lifecycle event; a throwing callback does not stop the others. */
export function createEventHub(): {
  on: (event: HostEvent, callback: () => void) => () => void;
  emit: (event: HostEvent) => void;
} {
  const listeners = new Map<HostEvent, Set<() => void>>();
  return {
    on: (event, callback) => {
      const set = listeners.get(event) ?? new Set();
      listeners.set(event, set);
      const entry = () => {
        callback();
      };
      set.add(entry);
      return () => set.delete(entry);
    },
    emit: (event) => {
      for (const callback of [...(listeners.get(event) ?? [])]) {
        try {
          callback();
        } catch (error) {
          queueMicrotask(() => {
            throw error;
          });
        }
      }
    },
  };
}

function createCaller(
  channel: BridgeChannel,
  newId: () => string,
  onEvent: (event: HostEvent) => void,
) {
  const pending = new Map<
    string,
    { resolve: (value: unknown) => void; reject: (error: HostError) => void }
  >();
  channel.onmessage = (event) => {
    const hostEvent = parseEvent(event.data);
    if (hostEvent) {
      onEvent(hostEvent);
      return;
    }
    const reply = parseReply(event.data);
    const waiter = reply ? pending.get(reply.id) : undefined;
    if (!reply || !waiter) return;
    pending.delete(reply.id);
    if (reply.ok) waiter.resolve(reply.r);
    else waiter.reject(new HostError(reply.e.code, reply.e.message));
  };
  return (method: string, params?: JsonValue): Promise<unknown> =>
    new Promise((resolve, reject) => {
      const id = newId();
      pending.set(id, { resolve, reject });
      channel.postMessage(
        JSON.stringify({
          v: PROTOCOL_VERSION,
          id,
          m: method,
          ...(params === undefined ? {} : { p: params }),
        }),
      );
    });
}

/** `host` backed by the launcher's native bridge. */
export function createBridgeHost(
  channel: BridgeChannel,
  init: BridgeInit,
  newId: () => string,
): Host {
  const events = createEventHub();
  const call = createCaller(channel, newId, events.emit);
  const send = async (method: string, params: JsonValue): Promise<void> => {
    await call(method, params);
  };
  const capabilities = new Set(init.capabilities);
  return {
    apiVersion: init.apiVersion,
    runtime: init.runtime,
    app: init.app,
    has: (capability) => capabilities.has(capability),
    on: events.on,
    storage: {
      get: async <T>(key: string) => (await call('storage.get', { key })) as T | undefined,
      set: (key, value) => send('storage.set', { key, value }),
      delete: (key) => send('storage.delete', { key }),
      keys: async (prefix) =>
        (await call('storage.keys', prefix === undefined ? {} : { prefix })) as string[],
    },
    auth: {
      open: async (options) => {
        checkAuthOptions(options);
        return (await call('auth.open', { ...options })) as AuthResult;
      },
    },
    notify: (notification) => send('notify', { ...notification }),
    schedule: async (schedule) => (await call('schedule', { ...schedule })) as { exact: boolean },
    cancel: (id) => send('cancel', { id }),
    scheduled: async () => (await call('scheduled')) as Awaited<ReturnType<Host['scheduled']>>,
  };
}
