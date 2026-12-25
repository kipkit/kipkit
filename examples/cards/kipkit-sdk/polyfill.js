import { createEventHub } from './bridge.js';
import { HostError,                                                           } from './types.js';

// docs/specs/sdk-api.md#key-value-storage
const MAX_KEY_BYTES = 256;
const MAX_VALUE_BYTES = 256 * 1024;
const MAX_TOTAL_BYTES = 10 * 1024 * 1024;

/** The parts of a browser `window` the polyfill uses. */
                                     
                        
                                 
             
                  
                             
                                                                            
    
                  
                                                 
                                                                   
                                                                            
    
 

const byteLength = (text        )         => new TextEncoder().encode(text).length;

function prefixedKeys(storage         , prefix        )           {
  const keys           = [];
  for (let index = 0; index < storage.length; index++) {
    const key = storage.key(index);
    if (key?.startsWith(prefix)) keys.push(key);
  }
  return keys;
}

function usedBytes(storage         , prefix        )         {
  return prefixedKeys(storage, prefix).reduce(
    (sum, key) => sum + byteLength(storage.getItem(key) ?? ''),
    0,
  );
}

function checkEntry(key        , serialized        )       {
  if (key.length === 0 || byteLength(key) > MAX_KEY_BYTES) {
    throw new HostError('E_INVALID_ARGUMENT', 'Keys must have 1 to 256 bytes');
  }
  if (byteLength(serialized) > MAX_VALUE_BYTES) {
    throw new HostError('E_QUOTA_EXCEEDED', 'Values are limited to 256 KiB');
  }
}

/** `host.storage` on `localStorage`, every key prefixed with the app id. */
export function createLocalStorage(storage         , appId        )              {
  const prefix = `kipkit:${appId}:`;
  return {
    get:    (key        ) => {
      const stored = storage.getItem(prefix + key);
      return Promise.resolve(stored === null ? undefined : (JSON.parse(stored)     ));
    },
    set: async (key        , value           ) => {
      const serialized = JSON.stringify(value);
      checkEntry(key, serialized);
      const previous = byteLength(storage.getItem(prefix + key) ?? '');
      if (usedBytes(storage, prefix) - previous + byteLength(serialized) > MAX_TOTAL_BYTES) {
        throw new HostError('E_QUOTA_EXCEEDED', 'Storage is limited to 10 MiB per app');
      }
      storage.setItem(prefix + key, serialized);
      await Promise.resolve();
    },
    delete: (key        ) => {
      storage.removeItem(prefix + key);
      return Promise.resolve();
    },
    keys: (filter = '') =>
      Promise.resolve(
        prefixedKeys(storage, prefix + filter).map((key) => key.slice(prefix.length)),
      ),
  };
}

const notSupported = ()                 =>
  Promise.reject(new HostError('E_NOT_SUPPORTED', 'Not available in the browser'));

/** `host` with web APIs: storage and notifications only. docs/specs/sdk-api.md#capabilities */
export function createBrowserHost(environment                    )       {
  const app          = {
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
