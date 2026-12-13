import { createEventHub } from './bridge.ts';
import { HostError, type AppInfo, type Host, type HostStorage, type JsonValue } from './types.ts';

// docs/specs/sdk-api.md#key-value-storage
const MAX_KEY_BYTES = 256;
const MAX_VALUE_BYTES = 256 * 1024;
const MAX_TOTAL_BYTES = 10 * 1024 * 1024;

/** The parts of a browser `window` the polyfill uses. */
export interface BrowserEnvironment {
  localStorage: Storage;
  location: { hostname: string };
  document: {
    title: string;
    visibilityState?: string;
    addEventListener?(type: 'visibilitychange', listener: () => void): void;
  };
  Notification?: {
    permission: 'default' | 'granted' | 'denied';
    requestPermission(): Promise<'default' | 'granted' | 'denied'>;
    new (title: string, options?: { body?: string; tag?: string }): unknown;
  };
}

const byteLength = (text: string): number => new TextEncoder().encode(text).length;

function prefixedKeys(storage: Storage, prefix: string): string[] {
  const keys: string[] = [];
  for (let index = 0; index < storage.length; index++) {
    const key = storage.key(index);
    if (key?.startsWith(prefix)) keys.push(key);
  }
  return keys;
}

function usedBytes(storage: Storage, prefix: string): number {
  return prefixedKeys(storage, prefix).reduce(
    (sum, key) => sum + byteLength(storage.getItem(key) ?? ''),
    0,
  );
}

function checkEntry(key: string, serialized: string): void {
  if (key.length === 0 || byteLength(key) > MAX_KEY_BYTES) {
    throw new HostError('E_INVALID_ARGUMENT', 'Keys must have 1 to 256 bytes');
  }
  if (byteLength(serialized) > MAX_VALUE_BYTES) {
    throw new HostError('E_QUOTA_EXCEEDED', 'Values are limited to 256 KiB');
  }
}

/** `host.storage` on `localStorage`, every key prefixed with the app id. */
export function createLocalStorage(storage: Storage, appId: string): HostStorage {
  const prefix = `kipkit:${appId}:`;
  return {
    get: <T>(key: string) => {
      const stored = storage.getItem(prefix + key);
      return Promise.resolve(stored === null ? undefined : (JSON.parse(stored) as T));
    },
    set: async (key: string, value: JsonValue) => {
      const serialized = JSON.stringify(value);
      checkEntry(key, serialized);
      const previous = byteLength(storage.getItem(prefix + key) ?? '');
      if (usedBytes(storage, prefix) - previous + byteLength(serialized) > MAX_TOTAL_BYTES) {
        throw new HostError('E_QUOTA_EXCEEDED', 'Storage is limited to 10 MiB per app');
      }
      storage.setItem(prefix + key, serialized);
      await Promise.resolve();
    },
    delete: (key: string) => {
      storage.removeItem(prefix + key);
      return Promise.resolve();
    },
    keys: (filter = '') =>
      Promise.resolve(
        prefixedKeys(storage, prefix + filter).map((key) => key.slice(prefix.length)),
      ),
  };
}

const notSupported = (): Promise<never> =>
  Promise.reject(new HostError('E_NOT_SUPPORTED', 'Not available in the browser'));

/** `host` with web APIs: storage and notifications only. docs/specs/sdk-api.md#capabilities */
export function createBrowserHost(environment: BrowserEnvironment): Host {
  const app: AppInfo = {
    id: environment.location.hostname || 'local',
    version: '0.0.0',
    name: environment.document.title,
  };
  const NotificationApi = environment.Notification;
  const events = createEventHub();
  const { document } = environment;
  document.addEventListener?.('visibilitychange', () => {
    events.emit(document.visibilityState === 'hidden' ? 'pause' : 'resume');
  });
  return {
    apiVersion: 1,
    runtime: 'browser',
    app,
    has: (capability) =>
      capability === 'storage' ||
      (capability === 'notify' && NotificationApi?.permission === 'granted'),
    on: events.on,
    storage: createLocalStorage(environment.localStorage, app.id),
    notify: async ({ title, body, tag }) => {
      if (NotificationApi === undefined)
        throw new HostError('E_NOT_SUPPORTED', 'No Notification API');
      const permission =
        NotificationApi.permission === 'default'
          ? await NotificationApi.requestPermission()
          : NotificationApi.permission;
      if (permission !== 'granted')
        throw new HostError('E_PERMISSION_DENIED', 'Notifications not allowed');
      new NotificationApi(title, {
        ...(body === undefined ? {} : { body }),
        ...(tag === undefined ? {} : { tag }),
      });
    },
    auth: { open: notSupported },
    schedule: notSupported,
    cancel: notSupported,
    scheduled: notSupported,
  };
}
