import { checkAuthOptions } from './auth.js';
import {
  HostError,
                  
               
                  
            
                     
                 
                 
} from './types.js';

// docs/specs/sdk-api.md#bridge-protocol
const PROTOCOL_VERSION = 1;

/** Object the launcher injects with `addWebMessageListener` (`__kipkit`). */
                                
                                     
                                                         
 

/** Data the launcher injects as `__kipkitInit` before the page runs. */
                             
                     
                                 
               
                             
 

            
                                        
                                                                           

const ERROR_CODES = new Set        ([
  'E_NOT_SUPPORTED',
  'E_PERMISSION_DENIED',
  'E_INVALID_ARGUMENT',
  'E_QUOTA_EXCEEDED',
  'E_RATE_LIMITED',
  'E_CANCELLED',
  'E_INTERNAL',
]);

function isRecord(value         )                                   {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

/** Parses a host message; anything that is not a well-formed reply is ignored. */
export function parseReply(data         )                    {
  if (typeof data !== 'string') return undefined;
  let message         ;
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
    e: { code: error['code']                 , message: String(error['message']) },
  };
}

/** Parses a host event (`{ v: 1, ev: "resume" }`); anything else is ignored. */
export function parseEvent(data         )                        {
  if (typeof data !== 'string') return undefined;
  try {
    const message          = JSON.parse(data);
    if (!isRecord(message) || message['v'] !== PROTOCOL_VERSION || 'id' in message)
      return undefined;
    const event = message['ev'];
    return event === 'resume' || event === 'pause' ? event : undefined;
  } catch {
    return undefined;
  }
}

/** Keeps the subscribers of each lifecycle event; a throwing callback does not stop the others. */
export function createEventHub()   
                                                             
                                   
  {
  const listeners = new Map                            ();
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
  channel               ,
  newId              ,
  onEvent                            ,
) {
  const pending = new Map 
           
                                                                             
   ();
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
  return (method        , params            )                   =>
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
  channel               ,
  init            ,
  newId              ,
)       {
  const events = createEventHub();
  const call = createCaller(channel, newId, events.emit);
  const send = async (method        , params           )                => {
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
      get: async    (key        ) => (await call('storage.get', { key }))                 ,
      set: (key, value) => send('storage.set', { key, value }),
      delete: (key) => send('storage.delete', { key }),
      keys: async (prefix) =>
        (await call('storage.keys', prefix === undefined ? {} : { prefix }))            ,
    },
    auth: {
      open: async (options) => {
        checkAuthOptions(options);
        return (await call('auth.open', { ...options }))              ;
      },
    },
    notify: (notification) => send('notify', { ...notification }),
    schedule: async (schedule) => (await call('schedule', { ...schedule }))                      ,
    cancel: (id) => send('cancel', { id }),
    scheduled: async () => (await call('scheduled'))                                          ,
  };
}
